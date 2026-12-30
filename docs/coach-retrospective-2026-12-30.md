# interview-coach 对照骨架的回顾：偏离、遵守与可回流实践（2026-12-30）

> 调研对象：用本 Archetype 生成后由 AI 继续开发的业务项目 `interview-coach`（git 提交 `3b4a4be`…`8256f65`，2026-12-28～12-30，工作树干净）。基线：本仓库当前 `archetype-resources`。**本文只调研，没有修改模板，也没有修改 coach。**
>
> 路径缩写：`C/` = `D:\重要文件\职业\简历与证件照\interview-coach\`；`T/` = `src/main/resources/archetype-resources/`。所有行号以 2026-12-30 的工作树为准。四路由独立子代理并行精读，关键条目由主代理抽检复核（标 ✔）。

## 0. 结论

1. **机器闸门守住了，人工约定走样了一半。** `ArchitectureTest` 17 条规则、`DocumentationTest` 7 个 `@Test`、各模块 Enforcer、JaCoCo/PITest 阈值在 coach 里一行未改；新增 3 个业务上下文、5 张表、7 个 Mapper 没有碰过架构测试。走样的是闸门管不到的地方：文档同步、本机路径、长方法、包语义。
2. **唯一一处测试弱化：`SchemaOwnershipTest` 从 H2+SQLite 双方言降为 SQLite 单方言**（`C/infrastructure/src/test/java/com/example/interviewcoach/infrastructure/SchemaOwnershipTest.java:73-75`，模板 `T/.../SchemaOwnershipTest.java:30-32` 为 `@ValueSource({"h2","sqlite"})`）。coach 的 `docs/architecture.md:157` 坦承“H2 不再作为运行时或测试数据库”。**用户裁定（2026-12-30）：这是优化项而非弱化，骨架应学习 coach 改为单数据库。** 回流时需要连带改 README / architecture / change-playbooks / code-map / sample-interactions 中的“H2 与 SQLite”声明。
3. **最值得回流的是“规则演进的过程”而非某条规则。** coach 的 git 历史呈现稳定节奏：问题 → `docs:` 锁定设计 → `feat:` 实现 → 同提交同步 code-map（如 `dabedf5`→`95024b1`→`17f4fa9`）。逼出新规则的问题全是业务无关的：嵌套 `node_modules` 淹没文档闸门、注释语言混乱、账本与 assistant 行对不上、摘要失败被静默吞、兜底路径不发终态事件。前三个骨架应当直接吸收。
4. **骨架的两处空白被 coach 用“塞进 integration”绕过了。** 进程内缓存（Caffeine）和只读 `@Value` 配置适配器没有合法的包角色，于是都放进 `infrastructure.integration.chat`，因为那是唯一允许 SDK 与 `@Value` 的包（`C/.../integration/chat/ContextCompactionSettingsAdapter.java:19-24` 零 SDK）。同理 `app.ai` 是技术能力包而非业务上下文，`ArchitectureTest` 把任何 `app.*` 子包都当上下文，所以通过了。这是骨架需要补角色的信号，不是 coach 违规。

| 维度 | 结论 | 证据 |
|---|---|---|
| 架构规则 | 17 条零改动、无业务名单 | ✔ `git log` 仅注释中文化 2 提交 |
| 文档闸门 | 7 个测试相同；仅 `node_modules` 过滤 `startsWith`→`contains` | `C/.../DocumentationTest.java`（`0caa701`） |
| Enforcer / 阈值 | 零改动（kernel 1.00、domain/app 0.90、infra 0.85、adapter 0.90、PIT 90） | ✔ `C/*/pom.xml` |
| 表归属 / 外键 | 5 张新表 + 5 张 FTS5 影子表全部登记；外键全同上下文 | `C/.../db/table-owners.properties:3-17`、`schema.sql:14-135` |
| SDK 隔离 | langchain4j/jackson/caffeine 仅在 integration，allowlist 登记 | ✔ `C/.../integration-sdk-allowlist.txt:4-6` |
| 持久化 | 7 个 XML mapper 对 7 个 Mapper；注解 SQL 0；`java.sql` 仅 TypeHandler | `C/infrastructure/src/main/resources/mapper/` |
| 事务位置 | `app.workflow` 下 `@Transactional` 0 命中 ✔；事务全在 `*AppService` | `FactSyncWorkflow.java:34-36` 显式“事务外” |
| 仓库卫生 | `.openidea/`、`*.db*`、`node_modules/` 均未入库 ✔；密钥走环境变量 | `C/.gitignore:12,26,95-98` |
| AGENTS 入口 | 前 86 行与模板逐字一致；19 个引用路径全部存在 | `C/AGENTS.md:1-106` |
| CI / JDK | 矩阵 `['17','25']`→`['25']`，`java.version` 17→25 ✔ | `C/.github/workflows/ci.yml:12`、`C/pom.xml:31` |
| 文档同步 | README 自相矛盾；设计文档落后于代码 | `C/README.md:10` vs `:88` ✔ |

## 1. 偏离（coach 自身的问题，按重要性）

### 1.1 单数据库（用户裁定为优化项，待回流）

- `SchemaOwnershipTest` 单方言化（见结论 2）。提交历史：该文件只在 `3b4a4be`（首次迁移）与 `b0ab9fd`（注释中文化）出现，再生成提交 `3cef3c4` 未同步它，说明是**再生成时漏带 + 后来手工删参**的叠加，而非一次性决策。
- 连带：`C/docs/architecture.md:149` “在 SQLite 上加载”替代了模板的“H2 与 SQLite”；`C/docs/business/business-code-map.md:99` “当前不再测试 H2”。

### 1.2 本机路径与环境进入已提交文件（硬规矩 6）

- `C/start/src/test/java/com/example/interviewcoach/ReActSmokeTest.java:49`：硬编码 `D:\重要文件\职业\简历与证件照\简历工作台\projects`。
- `C/docs/business/05-project-structure.md:5`：仓库绝对路径；`C/docs/business/07-decisions-summary.md:96`：`C:\Program Files\Java\jdk-25.0.5.1`；`:29`：用户级环境变量名。
- `C/start/src/main/resources/application.yaml:47`：`dir: ${INTERVIEW_COACH_FACT_DIR:../简历工作台/projects}` 默认值指向仓库外目录；`07:31`、`08-mvp-roadmap.md:62`、`03-database-design.md:42` 同样引用 `../简历工作台/`。
- `C/pom.xml:15`：根 artifactId 为 `interview-coach-new`（再生成时的输入残留），与目录名、README 不一致。

### 1.3 文档未随代码同步（违反 `C/AGENTS.md:24` 的 MUST）

- `C/README.md:10` “尚未实现：HTTP controller…没有 SSE 接口” 与 `:88` “已提供 HTTP/SSE 入站接口” 并存；`C/docs/business/11-context-compaction.md:244` 仍写“当前没有 HTTP/SSE controller”（`8f4474c` 已实现）。
- 模板的 `docs/business/sample-interactions.md` 在 `3cef3c4` 被删除，`C/docs/change-playbooks.md:51,94` 的 P3/P6 改为只指向 `business-code-map.md`，“三种交互模板”的文档位消失。
- `business-code-map.md` 膨胀到 71 KB 单文件，靠 `07-decisions-summary.md` 做“压缩入口”（`C/AGENTS.md:100`）补救。

### 1.4 方言与版本策略被业务项目“改写成唯一做法”

- `C/docs/coding-guide.md:187,211`、`C/docs/change-playbooks.md:84-86` 把 SQLite 专属配置（`@AutoConfigureTestDatabase(replace=NONE)`、`type-handlers-package`、`test-reset.sql`）从“方言增补”改写成 P5 的唯一做法；`C/docs/architecture.md:97,148,158` 把 JDK 域收窄为 25、CI 只验证 25。
- 这些改动本身合理（项目确实只用 SQLite/25），但按模板意图，`docs/` 顶层是“不为换业务而改”的工程文档，方言差异应作为增补而非替换。

### 1.5 包语义漂移（部分是骨架空白）

- **按能力切包而非按业务上下文**：`app.ai`（14 个文件）全是端口 + DTO，没有对应 `domain.ai`；`app.workflow.chat` 实为 ReAct 引擎核心（`ChatWorkflow.java:112-240` `runTurn` ≈127 行；`ContextCompactionWorkflow.java:72` `compactIfNeeded` ≈95 行）。模板范式是 `app.order`/`app.inventory` + 薄编排 `app.workflow.checkout`。
- **integration 语义漂移**：`CaffeineChatStreamStore`/`CaffeineChatStopFlagStore` 是进程内缓存（后者 `:13` 自述“仅单实例内存实现，重启即丢失”），`ContextCompactionSettingsAdapter` 只读 `@Value`，三者都在 `infrastructure.integration.chat`（提交 `5c3a795`）。原因见结论 4。
- 端口/实现包位错位：`ToolCallParser` 端口在 `app.conversation`，实现与测试却在 `infrastructure.conversation`（`JacksonToolCallParserTest`），而其它 SDK 实现都在 `integration.*`。
- `adapter.chat.StreamEventPump`/`ChatController` 直接依赖 `ChatStreamStore` 端口与 `ChatWorkflow`：合规（ArchitectureTest 允许 adapter→app），但把流缓存端口暴露给了 HTTP 层。

### 1.6 长方法与注释约定

- `runTurn` ≈127 行、`compactIfNeeded` ≈95 行、`OpenCodeGoChatAdapter.toChatMessages` ≈47 行、`ConversationAppService.transcript` ≈46 行；有步骤注释但 `ChatWorkflow.java:98` 与 `:123` 都编号「2.」✔（方法级与 runTurn 级编号混在一起）。

## 2. 遵守得好的地方

1. **新增业务不改架构测试**：fact / prompt / conversation 三个上下文、`llm_call`/`turn_failure`/`conversation_summary` 等表全部被包角色规则自动覆盖（`588d2b4`、`e0c15d2`、`17f4fa9`、`c28dd77` 每次都让“表集合 == 归属清单”继续成立）。硬规矩 3 的设计目标在真实项目里兑现了。
2. **数据库约束兜底 + 测试**：`schema.sql:52` `message_id INTEGER UNIQUE` + `:75` 复合外键 `(message_id, turn_no) REFERENCES message(id, turn_no)` 表达 llm_call 与 assistant 行 1:1，`ConversationSchemaIntegrationTest.java:134,189` 验证。跨上下文列用应用层 ID 并注释标明：`schema.sql:46` `-- prompt.id, cross-context: no foreign key`。
3. **FTS5 影子表归属**：`table-owners.properties:12-17` 把虚拟表与五张 `fact_fts_*` 影子表一并声明给 fact 上下文，`SchemaOwnershipTest.java:100-101` 过滤 `sqlite_` 前缀内部表。
4. **事务位置**：`app.workflow` 零 `@Transactional`；`ConversationAppService` 23 处、`PromptAppService` 6 处等全在 AppService public 方法，查询标 `readOnly`。
5. **SDK 隔离**：`dev.langchain4j` 只出现在 `integration/ai/OpenCodeGoChatAdapter.java:11-32`（它是底层 OpenAI 流式客户端，不是残留）；caffeine 只在 `integration/chat`；jackson 只在 `JacksonToolCallParser.java:10-12`。`tools.jackson` 被允许是因为 langchain4j 1.x 自带 Jackson 3。
6. **AGENTS 入口与 SHOULD 语义**：`C/AGENTS.md:1-86` 与模板逐字一致；新增 3 篇业务文档都登记了读/更时机（`:104-106`）；不可机检的注释语言写成 SHOULD（`C/docs/coding-guide.md:51`），符合硬规矩 4。
7. **注释约定落实**：全中文；步骤注释密集（`FactText` 5 步、`CaffeineChatStreamStore` 6 步）；`shortcut:` 标记 4 处 ✔（`ChatWorkflow.java:102,288`、`ContextCompactionWorkflow.java:177,236`）；关键字段有说明（`CaffeineChatStreamStore.java:29-33,151-171`）。
8. **密钥与参数化**：`api-key: ${OPENCODE_GO_API_KEY:}`、`address: ${SERVER_ADDRESS:127.0.0.1}`；所有 `${groupId}`/`${package}` 正确替换，无 `org.smm.archetype` 残留。

## 3. 可回流骨架的实践（业务无关，按优先级）

### 3.1 建议直接吸收（低风险、改模板即可）

| # | 实践 | coach 证据 | 模板落点 |
|---|---|---|---|
| 1 | 文档闸门按**路径段**跳过 `node_modules`/`target`/`.git`（coach 用 `contains`，会误跳过任何含该字串的路径） | `0caa701`；`T/.../DocumentationTest.java:370` 仍为 `startsWith` | `DocumentationTest` |
| 2 | `.gitignore` 增加 `node_modules/`、`data/*.db`、`data/*.db-*`、`**/data/*.db*` | `C/.gitignore:12,95-98` | `T/.gitignore` |
| 3 | 外部依赖测试门控：`@Tag("real-model")` + surefire `excludedGroups` + profile 清掉排除；`RealModelRequired` 缺环境变量时快速失败 | `C/pom.xml:40-41,130,137-141`；`RealModelRequired.java:15-20` | 根 `pom.xml` + `start` 测试样板，标签泛化为 `needs-external` |
| 4 | ~~`SchemaOwnershipTest` 方言参数化~~ **已被用户裁定取代：SQLite 单库、删除方言参数**（见 §5） | `T/.../SchemaOwnershipTest.java:30-32` 原为 `{h2, sqlite}` | 已实施 |
| 5 | 归属清单支持虚拟表/影子表：注释写明“引擎生成的影子表须一并声明归属” | `C/.../table-owners.properties:12-17` | `table-owners.properties` 注释 + `coding-guide` P5 |
| 6 | 模板 pom / allowlist 注释中文化，与生成项目 `AGENTS.md` 语言一致 | `cf65e08` | 各模块 `pom.xml` |

### 3.2 需要先做设计决策

| # | 议题 | coach 的绕法 | 决策点 |
|---|---|---|---|
| 7 | 进程内缓存、只读配置适配器的包角色 | 全放 `infrastructure.integration.*`（唯一允许 SDK/`@Value` 的包） | 新增 `infrastructure.config` / `infrastructure.cache` 角色，或在 `coding-guide` 写明“无 SDK 的配置适配器放 `infrastructure.<context>`”并放宽该包的 `@Value` |
| 8 | “技术能力包”（如 `app.ai`）算不算业务上下文 | `ArchitectureTest` 把任何 `app.*` 子包当上下文，通过 | 在 `coding-guide` 写 SHOULD：纯端口 + DTO、无对应 domain 包的，应并入使用它的上下文，或放在 `app.workflow.<能力>` |
| 9 | 端口与实现的包位对应 | `ToolCallParser` 端口 `app.conversation`、实现 `infrastructure.conversation`，其它 SDK 实现都在 `integration` | `coding-guide` 写明：实现含 SDK → `integration.<端口所在包>`；不含 → `infrastructure.<端口所在包>`，二者都要与端口同名后缀 |
| 10 | 长方法步骤注释约定 | 步骤编号与方法级编号混用（两个「2.」） | `coding-guide` 写成“方法内 `// N.` 从 1 起单层编号；超过 20 行优先拆方法而非加注释” |
| 11 | 测试支持类 | `app/src/test/.../testsupport/InMemory*`（10 类）、`SqliteIntegrationTestSupport`（`@BeforeEach` 清表重置 `sqlite_sequence`）、`FactLibraryFixture`（`.txt` 资源物化到 `target/` 避开 `DocumentationTest`） | 模板加 `testsupport` 样板（1 个 InMemory 仓储 + 1 个集成测试基类） |
| 12 | 前端工作区 | `frontend-maven-plugin` 钉死 Node/pnpm 版本、`--frozen-lockfile`、`vite outDir` 指向 `start/target/classes/static`，CI 无需预装 Node（`C/start/pom.xml:29-49`） | **用户裁定选 (c)：完整 `web/` 模板进骨架**（见 §5） |

### 3.3 文档范式（业务无关的骨架）

- **决策记录**（`C/docs/business/07-decisions-summary.md`）：“已拍板（不要再问）”`:13`、“已废弃 / 不要再带回的方案”`:65`、“状态与失败边界”`:73`；每条带日期与“用户拍板”；替换记法 `:23` “2026-12-26 起取代…”。建议模板 `docs/business/` 增加 `decisions-summary.md` 骨架，含“已废弃”章节。
- **设计锁定**（`11-context-compaction.md`）：`:3` 状态行、`:13` “已锁定的决定”表、`:237` “实现落点与边界（已实施）”、`:256` “后续阶段（本期不做）”；`:239` 把测试数写进文档当验收证据。
- **API 契约草案→定稿**（`12-http-api.md`）：`:1` 标“草案”→ `:69` “已实施的后端与构建改动”→ `:85` “已定行为与边界”。
- **调研文档标档案**：`C/AGENTS.md:94,98` 把早期选型文档标为“历史档案，除非重做选型不必改”，避免 AI 反复“修正”过期文档。

### 3.4 规则演进的模式（值得写进骨架的 AI 入口）

coach 的提交历史反复出现同一节奏，可作为 `AGENTS.md` 的 SHOULD：

```
问题暴露 → docs: 锁定设计/边界（先于代码） → feat: 实现 → 同提交同步 code-map
```

| 逼出规则的问题 | 提交 | 落点 |
|---|---|---|
| 引入 web/ 后第三方 .md 触发可达性闸门 | `0caa701` | `DocumentationTest` 过滤 + `.gitignore` |
| 注释中英混杂 | `b0ab9fd`、`cf65e08` | `coding-guide.md:51` 注释语言 SHOULD |
| 账本与 assistant 行对不上 | `984b466` | `schema.sql` UNIQUE + 复合外键 |
| 摘要失败被静默吞 | `95024b1` → `c28dd77` | `11-context-compaction.md` “失败可见性” + `turn_failure` 表 |
| 兜底路径不发终态事件 | `5ea3f80` | `ChatWorkflow.java:231` 步骤「4. 兜底」 |

## 4. 未检查与风险

- 调研阶段未在 coach 上运行 `./mvnw clean verify`；实施后本仓库已跑并通过（见 §5），生成项目的 JaCoCo/PITest 由 verify 门禁实际执行。
- H2 单方言化已由用户裁定为优化项；JDK 25 收窄是否采纳尚未讨论（本文不建议回流，模板保持 17–27）。
- 子代理结论中“约 N 行”的方法长度为估算；行号以 2026-12-30 工作树为准。
- 调研阶段未改模板；实施结果与验证证据见 §5。

## 5. 实施记录（2026-12-30 grill 决策后落地）

用户逐轮拍板的决策：SQLite 单库（Q1/Q16）；直接采纳包全收（Q2）；`needs-external` 门控 + 守卫类、不加空壳测试（Q3）；新增 `infrastructure.config` 角色（Q4）；`app.<ctx>` 必须有 `domain.<ctx>` 写成 ArchUnit MUST（Q5）；抽一个 `InMemoryOrderRepository`（Q6）；完整 `web/` 前端模板（Q7=c）；decisions-summary 骨架（Q8）；JDK 保持 17–27（Q9）；前端 React 19 + Vite + TS + antd 6 + pnpm（Q10）；布局 + `api/http.ts` + 示例页（Q11）；`frontend-maven-plugin` 默认开启（Q12）；typecheck + eslint + vitest 全硬门禁（Q13/Q18）；jsdom + testing-library + `vi.mock`（Q19）；eslint = typescript-eslint recommended + react-hooks + react-refresh（Q17）；CI 矩阵不变（Q15）。

### 5.1 改动清单（全部在 `src/main/resources/archetype-resources`，除非另注）

| 决策 | 改动 | 文件 |
|---|---|---|
| SQLite 单库 | 删 H2（`start`/`infrastructure`），`sqlite-jdbc` 在 `start` 为 runtime、`infrastructure` 为 test；`application.yaml` 改为 `./data/${rootArtifactId}.db`（生成项目为 `data/demo.db`）、`foreign_keys=on&busy_timeout=5000&journal_mode=WAL`、Hikari 池 4；新增 `start/src/test/resources/application-test.yaml` 指向 `target/`；`CheckoutFlowTest` 加 `@ActiveProfiles("test")` | `start/pom.xml`、`infrastructure/pom.xml`、`start/src/main/resources/application.yaml`、`start/src/test/resources/application-test.yaml`、`CheckoutFlowTest.java` |
| SQLite 单库 | `SchemaOwnershipTest` 改为 3 个 SQLite `@Test`（原 3×2 参数化）；`MyBatis*RepositoryTest` 加 `@AutoConfigureTestDatabase(replace = NONE)` + SQLite `@TestPropertySource` + `@Sql(schema.sql, test-reset.sql)`；新增 `db/test-reset.sql` 与专属 metadata fileSet | `SchemaOwnershipTest.java`、两个 MyBatis 测试、`db/test-reset.sql`、`archetype-metadata.xml` |
| SQLite 单库 | `schema.sql` 注释改 SQLite；`data.sql` 用 `INSERT OR IGNORE`；文档中 H2 声明全部改为 SQLite 单库（architecture / coding-guide / change-playbooks / business-code-map / sample-interactions / README / AGENTS） | 见各文件 |
| 直接采纳包 | `DocumentationTest` 改为按路径段跳过 `target`/`.git`/`node_modules`，`ARCHITECTURE_DOCS` 加 `frontend-workspace.md` | `DocumentationTest.java` |
| 直接采纳包 | `.gitignore` 加 `data/*`、`!data/.gitkeep`、`**/data/*.db`、`**/data/*.db-*`，模板自带 `data/.gitkeep`；`table-owners.properties` 注明影子表必须登记；pom 英文注释中文化 | `.gitignore`、`data/.gitkeep`、`table-owners.properties`、根/`infrastructure` pom |
| 直接采纳包 | coding-guide 增 4 条 SHOULD（注释语言中文、长方法单层编号、端口/实现包位、跨上下文列注释）；AGENTS 增「AI 开发节奏（SHOULD）」（docs 先行、历史档案标记、无本机路径/密钥） | `coding-guide.md`、`AGENTS.md` |
| `infrastructure.config` 角色 | `ArchitectureTest` 新增 `Role.CONFIG`、包位映射、依赖策略、逐类断言 `configClassesDependOnlyOnTheJdkKernelApplicationAndSpringConfiguration`（允许 JDK/kernel/app/config/Spring stereotype/`@Value`/`context.annotation`）；docs/AGENTS/coding-guide/playbook 同步 | `ArchitectureTest.java`、`architecture.md`、`coding-guide.md`、`AGENTS.md`、`change-playbooks.md` |
| `app.<ctx>` 需有 `domain.<ctx>` | `ArchitectureTest` 新增 `everyApplicationContextHasADomainCounterpart`；规则数 17→19 | `ArchitectureTest.java`、`architecture.md`、`business-code-map.md`、源仓库 `README.md`/`AGENTS.md` |
| 外部测试门控 | 根 pom 加 surefire `excludedGroups` + `external` profile；新增 `ExternalRequired` 守卫类；playbook P11、coding-guide 测试段说明 | 根 `pom.xml`、`ExternalRequired.java`、`change-playbooks.md`、`coding-guide.md` |
| 前端模板（Q7=c） | 新增 `web/`：React 19 + Vite + TS strict + antd 6 + icons；`package.json`（name 过滤为 `<rootArtifactId>-web`，scripts 含 typecheck/lint/test/build）、`eslint.config.js`（tseslint recommended + react-hooks + react-refresh）、`vite.config.ts`（`/api` 代理、`outDir ../start/target/classes/static`、vitest jsdom）、`src/App.tsx`、`src/api/http.ts`（ApiError 错误映射）、`src/api/types.ts`、`src/pages/DemoPage.tsx`（可用性→创建→支付/取消）、`src/api/http.test.ts`(4)、`src/pages/DemoPage.test.tsx`(3)、`src/test/setup.ts`、`pnpm-lock.yaml` | `web/**`、metadata 的 web fileSets |
| 前端模板 | `start/pom.xml` 加 `frontend-maven-plugin`（Node v24.22.3、pnpm 11.28.5、`install --frozen-lockfile`、`run build`、`run test`，均在 `generate-resources`）；`docs/frontend-workspace.md` 新增；playbook P10；README/AGENTS 文档地图与任务路由 | `start/pom.xml`、`docs/frontend-workspace.md`、`change-playbooks.md`、`README.md`、`AGENTS.md` |
| 决策记录骨架 | 新增 `docs/business/decisions-summary.md`（已拍板 / 已废弃含 H2 双库 / 状态与失败边界 / 待定），AGENTS 与 README 业务文档表登记 | `docs/business/decisions-summary.md`、`AGENTS.md`、`README.md` |
| 集成测试 | `verify.groovy` 增加断言：decisions-summary、frontend-workspace、`web/package.json` 名 `demo-web`、lockfile、`App.tsx`/`vite.config.ts`/`eslint.config.js`、`application-test.yaml`、`ExternalRequired.java` | `src/test/resources/projects/basic/verify.groovy`（源仓库） |

### 5.2 验证

- 本仓库：`.\.mvnw.cmd -B clean verify`（JDK 25）→ **BUILD SUCCESS**（2:21）。integration test 生成 `com.example.demo:demo` 并在其上运行完整 verify：BUILD SUCCESS，post-build `verify.groovy` 通过。
- 生成项目 Java 测试：**96 个**（kernel 1、domain 25、app 19、infrastructure 10、adapter 9、start 32）；`ArchitectureTest` 19 条、`DocumentationTest` 7 条全过；JaCoCo/PITest/Enforcer 门槛通过。
- 生成项目前端（由 Maven 驱动）：`pnpm install --frozen-lockfile`、`pnpm run build`（`tsc --noEmit && eslint . --max-warnings 0 && vite build`）、`vitest run` → **2 个测试文件、7 个测试全过**；静态产物写入 `start/target/classes/static`。
- 本地另跑过 `pnpm run typecheck`、`pnpm run lint`（0 警告）、`pnpm run test`、`pnpm run build`，再加 `vitest` 与 Vite 构建产物检查。
- 模板目录不含 `web/node_modules`；生成的 `package.json` name 为 `demo-web`；生成的根 pom 保留 `${needs-external.excluded-groups}` 占位。

### 5.3 未验证 / 风险

- 未在 JDK 17 上重跑完整 verify（本次本机只有 JDK 25；CI 矩阵仍是 17/25，由远端执行）。
- 首次前端构建需要网络下载 Node/pnpm 与依赖；离线构建会失败（已写入 README 与 frontend-workspace 文档）。
- SQLite 连接池 4 未做并发压测；WAL 下写仍串行。
- 未改 `docs/` 下历史调研报告（2026-12-27/28 的快照数字保持原样），当前数字以源仓库 `README.md` / `AGENTS.md` 为准。

### 5.4 推送前复核修复（2026-12-30）

推送前只读核对发现并修掉 3 个真实问题：

1. **`.gitignore` 形同虚设**：新增的 `data/` 段带前导空格，`git check-ignore` 实测未命中，运行期 `.db` 会被误加入版本库。已去掉缩进并改为 `data/*` + `!data/.gitkeep`；模板自带 `data/.gitkeep`（metadata 原样复制，`verify.groovy` 断言存在）。
2. **新生成项目默认启动失败**：全新目录没有 `data/`，SQLite 不会创建父目录，直接 `SQLITE_CANTOPEN`；并且 `spring-boot:run` 默认工作目录是 `start/`，与 `./data` 不一致。修复：模板带 `data/.gitkeep`；`start/pom.xml` 给 `spring-boot:run` 配 `<workingDirectory>${project.basedir}/..</workingDirectory>`；README 补“先 `./mvnw clean install` 再 `-pl start spring-boot:run`”（`-pl start` 不会构建兄弟模块）。
3. **库名/应用名被模块名替换**：模块资源里的 `${artifactId}` 在 archetype 生成时解析为模块名 `start`，运行时落成 `data/start.db`、应用名 `start`，与文档写的根 `<artifactId>` 不一致。`application.yaml` 与 `application-test.yaml` 改用 `${rootArtifactId}`，生成项目为 `data/demo.db`、`target/demo-test.db`、应用名 `demo`。

修复后复验（JDK 25）：

- `..mvnw.cmd -B clean verify` → **BUILD SUCCESS**（2:16）；生成项目 96 个 Java 测试、19 条架构规则、7 条文档规则、前端 2 文件 7 测试全过。
- 在生成项目根目录实测 `java -jar start/target/start-1.0.0-SNAPSHOT.jar`（`--spring.main.web-application-type=none`）：退出码 0，创建 `data/demo.db`，日志显示应用名 `demo`。
- 先 `install` 兄弟模块，再在生成项目根目录跑 `./mvnw -pl start spring-boot:run`：启动成功，库落在项目根 `data/`，未生成 `start/data/`；探测进程已结束。
- 复核输入：`git diff --check` 通过；改动与未跟踪文件中未检出本机绝对路径或密钥。
