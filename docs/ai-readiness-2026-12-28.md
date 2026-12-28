# AI 接手友好度审计与改进（2026-12-28）

> 2026-12-28 后续：模板文档已拆分为 `docs/` 顶层架构/工程约束 + `docs/business/` 示例业务，并新增文档分类分离闸门；生成项目当前为 97 个测试、`DocumentationTest` 7 条。本文中的 96 个测试等数字是本文所记阶段的快照，最新状态见 [documentation-separation-2026-12-28.md](documentation-separation-2026-12-28.md)。

> 审计对象：`web-quick-start-domain` 及其 Archetype 生成物。基线提交：`529ebec`。范围仅限本仓库；**没有修改 `interview-coach`**。

## 0. 结论

**改进前：结构闸门强，给 AI 的“作业书”弱。** 包角色、事务、事务外、SDK 边界、外键归属都有自动检查；但 AI 拿到仓库后，只有规则清单，缺少按任务触发的阅读指针、逐层写法、业务↔代码映射，关键注释也没有约束。文档本身还有一个 Archetype 过滤缺陷：所有 Markdown 的 `##` 标题会被 Velocity 当注释删除。

**改进后：入口可路由、写法有模板、业务有映射、文档与注释有闸门。**

| 维度 | 改进前 | 现在 |
|---|---|---|
| 根入口 | `AGENTS.md` 主要是规则清单，只链接 architecture / interaction-patterns | `AGENTS.md` 是唯一入口：MUST/SHOULD 定义、文档地图（何时 MUST 读/更新）、任务路由、完成判据；所有 `docs/*.md` 直接链接 |
| 文档可达性 | 顶层文档可从 README 到达；无检查 | `DocumentationTest` 检查从 AGENTS 的可达性、每个 docs 文件的直接链接、相对链接可解析、无孤儿文档 |
| 触发条件 | 无“什么时候看什么”的明确分支 | 文档地图 + 任务路由表（修改旧业务 / 加用例 / 加上下文 / 加表 / 加同步调用 / 加 Maven 模块 / 改规则） |
| 每层怎么写 | README/AGENTS 只有零散提示 | `docs/coding-guide.md`：kernel/domain/app/workflow/infrastructure/integration/adapter/start 逐层职责、模板、命名、异常、测试、注释约定 |
| 任务怎么做 | “加一个用例的固定套路”一段话 | `docs/change-playbooks.md`：P1–P9 分步作业、必读文档、完成判据、常见失败与边界 |
| 业务↔代码 | README 有代码地图，无业务规则/用例/测试索引 | `docs/business-code-map.md`：业务全貌、术语、2 个上下文、1 个工作流、BR-01–08 规则索引、用例路径、表归属、影响面 |
| 注释 | 52 个 main Java 中 28 个含 Javadoc；关键方法多处没有 | 46/52 含 Javadoc；domain/app 顶层类型、端口方法、AppService/Workflow/Controller/EventListener public 方法、domain 业务方法全部覆盖；`DocumentationTest` 检查存在性 |
| 独立模块 | 无“新上下文 vs 新 Maven 模块”的区分 | P4（新业务上下文=新包）与 P7（新 Maven 模块=构建决策，先问用户）分开；P7 说明模块 POM、reactor、Enforcer、ArchUnit 导入的连带改动 |
| 生成物文档 | README 写死每层测试数，业务一改就过期；Markdown 标题被删除 | 生成 README 不再维护易变测试数（以 verify 输出为准）；Markdown 原样复制，标题完整保留 |
| 生成物测试 | 90 个（kernel 1/domain 25/app 19/infra 13/adapter 9/start 23） | 96 个（start 23→29，新增 `DocumentationTest` 6 个）；覆盖/变异阈值不变 |

## 1. 发现与修复

### 1.1 “文档根可达”与“什么时候必须读”

改进前 `AGENTS.md` 只有开头一句“动手前先读 architecture，跨上下文先读 interaction-patterns”，没有 MUST/SHOULD 的语义，也没有“改业务前读什么、改完必须同步什么”的映射；文档是否可达、链接是否存在只能靠肉眼。

现在：

- 定义统一的约束词：**MUST（必须）**、**SHOULD（应当）**、**MAY（可以）**；MUST 偏离只能用户批准并同步改规则/文档。
- 文档地图列出 6 个入口：README、architecture、coding-guide、change-playbooks、interaction-patterns、business-code-map，并各自给出“何时 MUST 读”“何时 MUST 更新”。
- 任务路由表把任务直接映射到文档与 playbook 编号，避免 AI 只读完规则就开始改代码。
- 根 `AGENTS.md` 保留唯一入口地位；新增 `docs/*.md` 若不从 AGENTS 直接链接，`DocumentationTest` 失败。

### 1.2 “每个模块、每个业务怎么写”

新增 [coding-guide.md](../src/main/resources/archetype-resources/docs/coding-guide.md)，覆盖：

- 通用约定（record/实体区分、不可变、命名、异常、构造器注入、不使用 Lombok）；
- 每个包角色的“放什么/不放什么/模板/注释/测试”；特别包括：
  - `domain`：聚合与值对象模板、不变量、行为方法、仓储端口、事件契约；
  - `app`：一个 public 方法一个用例、`@Transactional` 只在这里、事件在保存后发布；
  - `app.workflow`：短事务 `*AppService` 与非事务 `*Workflow` 的边界、外部调用在事务外、失败没有自动补偿；
  - `infrastructure`：MyBatis XML mapper、Row、update-then-insert 的 `shortcut:`、`@MybatisTest` 配置与不要用 `@Nested` 的坑；
  - `infrastructure.integration`：public 适配器实现 app 端口、SDK allowlist、类型翻译；
  - `adapter`：只做 HTTP 转换与委托，不写业务；
  - `start`：唯一入口、装配、配置、测试分层；
- 持久化/表/外键/测试命名/覆盖率与变异测试要求，以及最终 DoD 清单。

新增 [change-playbooks.md](../src/main/resources/archetype-resources/docs/change-playbooks.md)，把“旧业务改造、新增功能、新上下文、跨模块调用、新模块”拆成可执行任务：

| 场景 | Playbook | 关键约束 |
|---|---|---|
| 修改现有业务规则/用例 | P1 | 先定位规则与影响面；规则在 domain 兜底；不改测试阈值 |
| 现有上下文新增功能 | P2 | domain 行为 → AppService → 映射 → adapter → 测试 → 映射文档 |
| 新增领域事件与订阅 | P3 | 事件是 public record 事实；同步事务语义；监听器失败回滚；不是 integration event |
| 新增业务上下文 | P4 | 是各层下的新包，不是新 Maven 模块；跨上下文只走事件/Gateway/workflow；必须加映射章节 |
| 新表/列/Mapper | P5 | schema/table-owners/XML/Row/适配器/测试同步；同上下文外键；无迁移框架说明 |
| 跨上下文同步调用/SDK | P6 | 调用方定义端口 → integration 适配器 → allowlist；不 import 对方 domain |
| 新增 Maven 模块 | P7 | 属构建决策，**先问用户**；同步根 POM、模块 POM、Enforcer、文档；业务上下文默认不需要 |
| 改架构规则/阈值 | P8 | 先获批准；规则可失败验证；同步规则表；不得 `allowEmptyShould`/skip |
| 改文档/注释 | P9 | 同步文档地图/业务映射；Javadoc 写契约不复述签名 |

跨上下文调用的选型仍以 [interaction-patterns.md](../src/main/resources/archetype-resources/docs/interaction-patterns.md) 为准；新的任务路由强制“加事件/加 Gateway/workflow 前 MUST 读”，并明确“只需要同步能力→Gateway+ACL；一个用例统一本地事务→workflow；已发生事实多方响应→事件；禁止直接 import 对方领域/跨上下文共享表/跨上下文外键”。

### 1.3 业务—代码映射

改进前只有 README 的“代码地图”（按目录列类名）与 interaction-patterns 的交互模板，没有专门文档回答“业务规则落在哪个方法、改了会波及哪些用例/表/事件/测试”。

现在新增 [business-code-map.md](../src/main/resources/archetype-resources/docs/business/business-code-map.md)：

- 业务全貌与术语表（Order、Money、Stock、StockReservation、OrderRef、可用量等）；
- `## 上下文：order` / `## 上下文：inventory`：职责、不变量、代码地图、改动影响面；
- `## 工作流：checkout`：`CheckoutAppService`、`CheckoutInspectionWorkflow`、`InventoryGateway`、事务与失败语义；
- 跨上下文契约表（OrderPaid / OrderCancelled / Gateway 方法）；
- 7 个 HTTP 入口到 adapter → app → domain → 持久化/事件 → 测试的逐条路径；
- 表归属与关键约束；
- BR-01–08 业务规则索引（规则→domain 兜底→测试）；
- 修改前阅读路线、已知边界。

`DocumentationTest` 会检查：每个 domain 上下文有 `## 上下文：<ctx>`，每个 workflow 目录有 `## 工作流：<name>`，domain 下全部顶层类型、全部 `*AppService` 与 `*Workflow` 名称都出现在该文档；新增类型不写映射会失败。

### 1.4 注释

改进前：52 个 main Java 文件只有 28 个含 Javadoc；例如 `OrderRepository` 有说明但 `StockRepository` 没有，`CheckoutController` 类/方法无说明，`OrderAppService` 的方法和其他 DTO 多数无说明。

现在：

- 机器检查范围：`domain.*`/`app.*` 每个顶层类型非空 Javadoc；domain/app 端口接口的每个方法；`*AppService`、`*Workflow`、`*Controller`、`*EventListener` 的每个 public 方法；adapter 的 `*Controller` 类；domain 中含分支/校验/状态变化的 public 方法（单语句返回/委托与 `@Override` 除外）。
- 自动检查位于 `start/src/test/java/.../DocumentationTest.java`；实现用 JDK `com.sun.source` AST + `DocTrees` 读 Javadoc，避免正则误判。
- 内容约定仍是 SHOULD/审阅：Javadoc 写契约、约束、事务/失败语义，不复述签名；已知限制用 `// shortcut: <限制>, <何时升级>`。
- 结果：main Java 中 46/52 含 Javadoc；剩余 6 个是 adapter DTO 5 个与 `ArchetypeApplication`（不在强制范围内）。
- 边界：`DocumentationTest` 只判断“存在且非空”，不能判断注释是否有信息量；后者仍需代码审阅。

### 1.5 文档数字漂移

生成模板 README 原先写死“90 个测试”“每层测试数量”“合计 90”。业务一新增测试这些数字就过期；AI 可能误以为文档是权威而改测试数量或忽略漂移。

处理：生成 README 的测试表改为按层列测试类与职责，明确“测试数量以每次 verify 输出和 surefire-reports 为准，不在本文档维护会过期的数字”。根仓库报告保留当前基线快照（96），只是验证记录，不是生成项目的动态配置。

### 1.6 隐藏缺陷：Velocity 删除 Markdown 标题

审计时在生成物中发现：模板 Markdown 被 Archetype 的 Velocity 过滤后，所有以 `##` 开头的行被当作 Velocity 行注释删除（`###` 同样包含 `##`），生成 README/AGENTS/architecture 等只剩标题 `#` 或正文，二级标题全部消失；过滤后的 Java 字符串中的字面量 `##` 也会截断该行。这直接影响文档可读性与新的文档闸门。

修复：

- `archetype-metadata.xml` 把 `README.md`、`AGENTS.md`、`docs/**` 从 filtered=true 文件集移到 filtered=false 文件集，Markdown 原样复制；
- 移除 Markdown 中仅有的 3 个 Velocity 占位符（标题与 2 处根包说明），改成不依赖模板属性的表述；
- Java 中检查标题字面量改为运行时构造，避免再次被过滤截断；
- 用生成物验证：修复前生成 README 中 `##` 行为 0；修复后 README/AGENTS/architecture/coding-guide/change-playbooks/business-code-map 分别有 10/8/11/14/12/11 个二级标题，`DocumentationTest` 6 个测试通过。

### 1.7 “独立模块”的含义

改进前 README 的“加上下文”没有区分“业务上下文”与“Maven 模块”。现在明确：

- 新业务上下文默认是现有层模块下的新包（`domain.<ctx>` 等），不应为一个上下文新增 Maven 模块；
- 只有确需构建边界/依赖隔离时才新增 Maven 模块（P7），且必须先向用户确认；写明根 POM `<modules>`、模块 POM、Enforcer、ArchUnit 对 reactor 的导入完整性、README/AGENTS 更新；若是 Archetype 模板本身还要改 `<archetype-metadata.xml>`。

## 2. 当前可执行闸门（与本主题相关）

- `ArchitectureTest` 17 条：包角色/上下文依赖、事务位置、事件契约、integration 适配器与 SDK allowlist、模块/上下文无环、导入精确覆盖；规则按包角色，不写业务名。
- `DocumentationTest` 6 条：Markdown 从 AGENTS 可达；docs 文件被 AGENTS 文档地图直接链接；相对链接可解析；business-code-map 覆盖上下文/domain 类型/AppService/Workflow；public 类型 Javadoc 存在；重要 public 方法 Javadoc 存在。
- `SchemaOwnershipTest`：表归属声明、同上下文外键允许/跨上下文外键拒绝，在 H2 与 SQLite 上验证。
- 原有 Enforcer、JaCoCo、PITest 门槛保持不变；没有通过降低门槛或删除测试换取通过。

## 3. 验证证据

- JDK 17：`mvn -B -ntp clean verify` → BUILD SUCCESS；生成项目 96 个测试（kernel 1、domain 25、app 19、infrastructure 13、adapter 9、start 29；start 内 `ArchitectureTest` 17、`CheckoutFlowTest` 6、`DocumentationTest` 6）。
- JDK 25：同样 clean verify → BUILD SUCCESS；96 个测试全过。
- 行覆盖保持：kernel 100%、domain 95.5%、app 93.8%、infrastructure 87.1%、adapter 94.3%。
- PITest 保持：domain 67/67 mutants killed、app 42/42 killed（100%）。
- 反向验证（临时副本，不提交）：

| 违规 | 结果 |
|---|---|
| 删除 `OrderStatus` 的类型 Javadoc 与 `OrderAppService` 的类型/方法 Javadoc | `publicTypesHaveJavadoc`、`importantMethodsHaveJavadoc` 失败并列出具体类型/方法 |
| 从 AGENTS 文档地图移除 coding-guide 直接链接 | `everyDocsFileIsLinkedDirectlyFromAgentsMd` 失败 |
| README 加入不存在的链接 | `everyRelativeMarkdownLinkResolves` 失败并指出 README→docs/does-not-exist.md |
| 新增 domain 类型 `UnmappedThing` 但不写入 business-code-map | `businessCodeMapCoversEveryContextTypeAndEntryPoint` 失败 |
| 新增 `docs/orphan.md` 且无入链 | `everyMarkdownDocumentIsReachableFromAgentsMd` 失败 |

## 4. 仍未覆盖 / 需要人工判断

- 文档/注释闸门只能证明“存在、可达、覆盖”；不能证明规则描述正确、Javadoc 有信息量、业务文档与代码语义一致。这些仍需代码审阅与业务评审。
- 根 Archetype 源仓库自身的 `README.md`/`AGENTS.md`/`docs/*.md` 目前仍没有单独的门禁测试；其模板文档通过生成项目的 `DocumentationTest` 在 Archetype IT 中间接验证，根报告文档靠根 README 链接（本轮已人工核对）。
- 没有引入 Checkstyle/Spotless/PMD 等风格或静态分析工具；命名、注释质量、代码格式等除上述闸门外仍是 SHOULD/审阅级约定。
- 不是所有 MUST 都有机器闸门：例如“新增 NotFound 异常必须补 HTTP 映射/测试”“偏离默认模式要写理由”等依赖审阅；`mvn verify` 也可被本地 skip 参数绕过，远端 branch protection/CODEOWNERS 仍是最终防线（本仓库已有 required checks，但 CODEOWNERS 在单维护者下不强制审批）。
- 生成项目仍是 H2 运行时、SQLite 仅 schema 测试；无真实 LangChain4j/AI 适配器、无 outbox/分布式一致性；这些属于既有边界，本轮未改变。
- 未验证 JDK 26/27；仅验证 JDK 17 与 JDK 25。
- `interview-coach` 未迁移、未修改。