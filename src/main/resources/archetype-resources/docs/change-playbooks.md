# 变更作业书（AI 与人类共用）

> 这份文档回答“接到任务后按什么顺序做、做完怎么算完成”。代码写法见 [coding-guide.md](coding-guide.md)，约束及检查见 [architecture.md](architecture.md)，跨上下文选型见 [interaction-patterns.md](interaction-patterns.md)，当前示例业务的对应关系见 [business/business-code-map.md](business/business-code-map.md)（业务文档，可替换）。

## 每次任务都先做

1. **MUST** 读 [AGENTS.md](../AGENTS.md) 的文档地图和硬规矩，再按下面的任务类型读对应文档；不要只凭类名猜规则。
2. **MUST** 在 [business/business-code-map.md](business/business-code-map.md) 找到要改的业务规则/用例及其代码路径和测试，再读相关源码与现有测试。改业务前先看懂既有不变量和跨上下文副作用。
3. **MUST** 确认任务的完成判据：行为变化、不变量、对外契约、需要同步的文档和测试。产品/业务取舍不明确时问用户；技术实现按仓库已有模式选，不新增框架。
4. 改动完成后 **MUST** 跑 `./mvnw clean verify`（Windows：`.\mvnw.cmd clean verify`），并确认文档与代码同步。

## 通用完成判据（DoD）

- 代码：业务规则在 domain，事务在 `*AppService`（或 `*Workflow` 明确不放事务），依赖方向合法，无新增业务特判。
- 测试：新增/修改的行为有成功、边界、失败测试；既有测试不删不弱化；`mvnw clean verify` 绿（JaCoCo/PITest/Enforcer/Architecture/Documentation 全过）。
- 文档：业务变化同步 [business/business-code-map.md](business/business-code-map.md)；新/改的 domain 类型、AppService、Workflow 都出现在映射里；新文档从 AGENTS.md 可达；关键类型/方法有 Javadoc；业务文档不得写进架构/工程文档。
- 不降低质量阈值、不跳过检查、不把业务规则放到 adapter/infrastructure 来绕过规则。

## P1 修改现有业务规则或现有用例

**适用**：已有业务状态或规则变化，例如某状态不能再迁移、某资源创建/释放规则调整或某值对象约束变化。

**MUST 先读**：[business/business-code-map.md](business/business-code-map.md) 的对应上下文/规则、[coding-guide.md](coding-guide.md) 的 domain 与 app 章节、[architecture.md](architecture.md) 的事务与依赖规则。

1. 在 business-code-map 的“业务规则索引”定位规则（BR-xx）、domain 方法、AppService 和测试；在代码里确认前置条件与状态迁移。
2. 先确定变化属于哪一层：业务不变量/状态迁移 → domain 行为；用例步骤/事务/事件 → app；映射/表结构 → infrastructure；HTTP 契约 → adapter。不要把规则上移到 service 或 controller 来省事。
3. 先改/补失败测试：domain 规则补在对应 `*Test`；涉及事务/事件/回滚补 app 单测与 start 的跨层流程测试。
4. 修改 domain 行为与不变量，更新 app 用例（Command/View/事件），必要时更新 mapper/XML/schema 与 adapter DTO。
5. 检查跨上下文影响：是否改变 `domain.*.event` 载荷、Gateway/公开 AppService 契约、HTTP 状态或表；有则按 P3/P4 同步改对应方和测试。
6. 更新 business-code-map 的规则索引、用例路径、已知边界；如果编号/约束文字变化涉及架构规则，同步 architecture.md、README 和 AGENTS.md 中受影响的说明。
7. 运行 `mvnw clean verify`；查看失败是业务规则、事务还是文档/Javadoc 问题，修根因。

**完成判据**：规则在 domain 有兜底校验；旧行为回归测试仍绿；新边界测试覆盖；映射文档与代码一致；verify 绿。

## P2 在现有上下文新增一个用例

**适用**：已有上下文增加一个业务动作或查询（例如新增一个写用例或读模型）。

1. 判断是否需要新聚合行为/值对象；需要则先在 `domain.<ctx>` 加行为与测试；只需组合已有行为则复用，不新增冗余方法。
2. 在 `app.<ctx>` 加 `*AppService` public 方法（读方法 `readOnly = true`）、`Command`/`View` record；所有 public `*AppService` 方法带 `@Transactional`。按需发布领域事件。
3. 持久化：复用现有 repository 端口与 Mapper；新表/新列按 P5 同时改 XML、Row、schema、table-owners 和测试。
4. 在 `adapter.<ctx>` 加 Controller 方法和 Request/Response record；新增异常类型同步 `ApiExceptionHandler` 与 MockMvc 状态码测试。
5. 补测试：domain 行为；AppService 的 fake 仓储/事件测试；mapper 测试（如改了 SQL）；adapter MockMvc；跨层流程若有集成行为补 start 的流程测试。
6. 更新业务文档 `business-code-map.md` 的用例路径、规则索引（如新增规则）和类型清单；如改动示例接口，同步更新该文档与 `sample-interactions.md`。只需改业务文档，不改架构/工程约束文档。
7. `mvnw clean verify`。

**完成判据**：从 adapter 到存储有完整路径；无跨上下文直接依赖；测试覆盖成功/边界/失败；映射文档列全新增类型；verify 绿。

## P3 新增/修改领域事件与订阅者

**MUST 先读**：[interaction-patterns.md](interaction-patterns.md) 的领域事件规则与选型表；若当前业务有示例实现，再读 `business/sample-interactions.md`。

1. 事件是已发生事实：在 `domain.<ctx>.event` 新建 public record，字段只用 String/基本类型等；不要放领域对象或另一个上下文的类型。已有事件改字段属于契约变更，要检查所有订阅者与测试。
2. 发布：在发布方 `*AppService`（事务内）保存状态后 `events.publishEvent(...)`；不要在 domain 里发布事件。
3. 订阅：在订阅方 `app.<ctx>` 放 listener（`@Component` + `@EventListener`）；同步事件失败会使发布方事务回滚，所以监听器不得做不可回滚的外部副作用。
4. 测试发布条件（只在正确状态/时机发布）、监听器行为、监听器失败回滚；涉及跨层时补流程测试。
5. 更新 `business/business-code-map.md`（及示例交互文档，如有）的事件契约、订阅者、流程路径与影响说明。
6. `mvnw clean verify`。

**边界**：这是进程内同步事件，不是跨进程 integration event；需要可靠异步/outbox 时先向用户确认并另立设计，不要偷偷加 Kafka。

## P4 新增一个业务上下文（独立业务）

**适用**：在现有系统新增一个有自己语言和不变量的业务领域（例如 `<new-ctx>`）。业务上下文默认是各层模块下的新包，不是新 Maven 模块。

**MUST 先读**：本文档 P2、P3、P5；[coding-guide.md](coding-guide.md)；[architecture.md](architecture.md) 的包角色。

1. 先写业务边界：上下文名（小写、单数或领域词）、职责、不变量、它需要谁的能力、它会发布什么事实。不要改 ArchitectureTest 的业务名单。
2. 在 `domain.<ctx>` 建聚合/值对象/仓储端口；在 `domain.<ctx>.event` 如需要建 public record；给每个顶层类型写 Javadoc。`app.<ctx>` 与 `domain.<ctx>` 必须成对出现（`everyApplicationContextHasADomainCounterpart`）；纯技术能力包并入使用它的上下文或放 `app.workflow.<name>`。
3. 在 `app.<ctx>` 建 `*AppService`、Command/View；若需要与现有上下文同步交互，不要直接调用对方 AppService：在调用方 app（通常 workflow）定义端口，走 P6 的 integration 适配器；若其他上下文需要响应本上下文事实，走 P3 事件。
4. 在 `infrastructure.<ctx>` 建 MyBatis 适配器/Mapper/Row/XML；新表在 `db/schema.sql` 声明并到 `db/table-owners.properties` 登记归属。不要在普通 infrastructure 里调用其他上下文。
5. `adapter.<ctx>` 加入口；`app.workflow.<name>` 如需要跨上下文编排/长流程，加 `*AppService`（短事务）或 `*Workflow`（非事务）。
6. 补层内测试与至少一个真实流程测试；跨上下文的同步调用必须有 integration 适配器测试，事件必须有发布/监听/回滚测试。
7. **MUST** 在 `business/business-code-map.md` 新增 `## 上下文：<ctx>`（以及需要时的 `## 工作流：<name>`），列全类型、用例路径、表、规则与测试；否则 `DocumentationTest` 失败。只有出现新的通用约定时才更新 architecture.md 等工程约束文档。
8. `mvnw clean verify`。

**完成判据**：`domain.<ctx>`/`app.<ctx>`/`infrastructure.<ctx>` 包角色完整；没有互相 import 其他上下文；跨上下文只通过 event、Gateway+ACL、workflow 编排三种方式；business-code-map 覆盖新上下文全部 domain 类型与 AppService/Workflow；verify 绿。

## P5 新增/修改表、列或 MyBatis 映射

**MUST 先读**：[coding-guide.md](coding-guide.md) 的 infrastructure 与持久化部分、[architecture.md](architecture.md) 的持久化/SQL 归属。

1. 先确定表归属哪个上下文；跨上下文外键禁止，同上下文外键允许（当前示例的同上下文外键见业务文档 `business-code-map.md` 的数据表章节）。
2. 同步修改：`db/schema.sql`（SQLite 方言）→ `db/table-owners.properties`（每张生产表一条，含引擎生成的影子表）→ `mapper/<聚合>Mapper.xml`（显式 resultMap）→ Mapper 接口 → Row → `MyBatis<聚合>Repository`。
3. 保持端口签名不变时改映射实现；端口语义变化时同步 domain 端口和调用方。`save` 仍是 update-then-insert，除非另写版本字段/乐观锁并测试并发。
4. 补/改 `@MybatisTest` 测试：`@AutoConfigureTestDatabase(replace = NONE)` + `@TestPropertySource` 设置 SQLite 临时库与 `mybatis.mapper-locations`，`@Sql(scripts = {"classpath:db/schema.sql", "classpath:db/test-reset.sql"})`；不要用 `@Nested`。若改 seed 或运行时行为，补 start 的流程测试。
5. `SchemaOwnershipTest` 在 SQLite 内存库上应通过；跨上下文列在 `schema.sql` 用注释标明 `-- <table>.<col>, cross-context: no foreign key`。更新 `business/business-code-map.md` 的表/字段/规则说明。
6. `mvnw clean verify`。

**注意**：目前没有 Flyway/Liquibase，schema 是全量重建脚本，运行时与测试都用 SQLite；改生产数据库迁移不属于本骨架已覆盖范围，需要另行确认方案并补真实运行测试。

## P6 新增或修改跨上下文同步调用（Gateway + ACL）

**MUST 先读**：[interaction-patterns.md](interaction-patterns.md) 的选型规则与失败语义；若当前业务有示例实现，再读 `business/sample-interactions.md`；[architecture.md](architecture.md) 的 integration 规则。

1. 先判断是否真的需要同步调用：只是某个上下文状态变化后的副作用 → 优先 P3 事件；需要在一个用例里按顺序协调并统一回滚 → workflow + Gateway。不要把别的上下文的内部仓储直接注入。
2. 在调用方 app 定义能力端口（例如 `<CallerGateway>`），方法用调用方语言；不要照搬对方全部 API。
3. 在 `infrastructure.integration.<name>` 写 public `*Adapter implements <端口>`，调用对方 AppService，把对方 View 翻译成调用方 DTO；不 import domain，不 import MyBatis，不泄漏 SDK 类型。
4. 引入第三方 SDK 时：显式加 POM 依赖，把 SDK 包写进 `start/src/test/resources/architecture/integration-sdk-allowlist.txt`，只让 integration 适配器/同包 helper 使用；为翻译、错误、边界写单元测试。integration 如需读取 Spring 配置，白名单只允许 `org.springframework.beans.factory.annotation`（`@Value`）；不要顺手引入其它 Spring 包。只读 `@Value`、不含 SDK 的配置适配器放 `infrastructure.config.<name>`，不要为了配置把普通适配器塞进 integration。
5. 更新 `business/business-code-map.md`（及示例交互文档，如有）的交互契约/流程路径、影响说明；若引入新的通用交互模式，补 `interaction-patterns.md` 与对应测试；只改业务示例时不要改架构约束文档。
6. `mvnw clean verify`。

**完成判据**：端口在调用方 app，实现在 integration；`integrationAdaptersImplementAnApplicationPort` 通过；app/domain 无 SDK import；调用失败语义有测试；业务映射已更新。

## P7 新增一个 Maven 模块（少用，需先确认）

**适用**：确实需要新的构建边界/依赖隔离，而不是“新建一个业务上下文”。业务上下文默认复用现有 `domain`/`app`/`infrastructure`/`adapter` 模块。

**MUST 先读**：本文档 P4；[architecture.md](architecture.md) 的模块角色/Enforcer/导入完整性；根 `pom.xml` 与模块 POM。动手前 **MUST** 向用户确认模块边界和依赖方向。

1. 决定模块属于哪一层；新建目录与 `pom.xml`，parent 指向根项目，沿用同层模块的 Enforcer、JaCoCo/PITest 与依赖管理。
2. 在根 `pom.xml` 的 `<modules>` 加入模块；如果该模块承担受保护角色，把代码放进对应包角色（根包下现有层包），不要自造未声明包名。
3. 维护依赖方向：模块 POM 与 `ArchitectureTest` 的依赖检查都要通过；ArchitectureTest 从根 POM 读取所有模块，模块必须有 `target/classes` 和 main class。
4. 同步 README/AGENTS.md 的模块与文档导航；若是 archetype 模板本身，还必须同步 `archetype-metadata.xml` 的模块文件集并加生成物校验。
5. 补新模块测试，`mvnw clean verify` 必须覆盖新模块。

**完成判据**：根 reactor 构建包含新模块；依赖角色合规；Enforcer/JaCoCo/PITest/ArchUnit/Documentation 全过；文档不含失效路径。未获用户确认不要新增模块。

## P8 修改架构规则、质量阈值或安全边界

**先**向用户确认这是有意收紧/放宽，并同步修改文档。**MUST 先读** [architecture.md](architecture.md)、`ArchitectureTest`、各模块 POM 与 README/AGENTS.md 的导航说明。

1. 新规则优先写成包角色/ArchCondition/Enforcer/测试，不写业务名单；不要加 `allowEmptyShould(true)`。
2. 规则必须能失败：在临时副本里制造违规并确认 `verify`/对应测试失败，再恢复；把验证方法写进验证记录。
3. 同步更新 architecture.md 规则表、README/AGENTS.md 中受影响的说明与硬规矩；若改动文档分类/闸门，更新 coding-guide 与 DocumentationTest。
4. 若规则涉及 Javadoc/文档，更新 DocumentationTest 与 coding-guide；阈值变化必须记录原因。
5. `mvnw clean verify`；不要通过 `-DskipTests`/`-Djacoco.skip`/`-Dpitest.skip` 或删测试来变绿。

## P9 改文档或注释

- 文档根是 [AGENTS.md](../AGENTS.md)；新增文档 **MUST** 先在 AGENTS.md 直接链接并写清 MUST 读/更新时机，且放进正确分类，否则 `DocumentationTest` 失败。
- 分类规则：`docs/` 顶层只允许业务无关的架构/工程约束；业务文档只放 `docs/business/`。具体业务类型名/上下文名不得出现在顶层约束文档、AGENTS.md、README.md。
- 业务变化只同步 `business/` 文档；编码/注释约定变化同步 coding-guide；规则或阈值变化同步 architecture.md 与受影响的工程文档；跨上下文交互的通用规则变化同步 interaction-patterns.md，具体示例变化同步 `business/sample-interactions.md`。
- Javadoc 只写代码表达不出的契约/约束/失败语义，不写“获取 id”这类同义反复；中文或英文与周围文件保持一致即可，但同一类里不要混用。
- 改完文档跑 `mvnw clean verify`；`DocumentationTest` 会拒绝死链、不可达文档、未按分类放置的文档、顶层文档中出现业务类型名/上下文名、未覆盖的业务映射和缺失的关键 Javadoc。

## P10 前端页面接入（`web/`）

**适用**：新增或修改 `web/` 下的 React/TypeScript 页面、调用后端 HTTP API、调整前端构建或测试。**MUST 先读**：[frontend-workspace.md](frontend-workspace.md)、[architecture.md](architecture.md) 的包角色与接口契约说明。

1. API 调用集中在 `web/src/api/`，页面不直接 `fetch`；请求/响应类型与后端 Controller 的 JSON 一一对应，改后端契约时同步改类型、示例页与测试。
2. 页面组件放 `web/src/pages/`（或按功能分目录），全局样式在 `web/src/global.css`；不引入第二个组件库，不绕过 antd 的布局/主题约定。
3. 修改后运行 `pnpm typecheck`、`pnpm lint`、`pnpm test`、`pnpm build`（或直接 `mvnw clean verify`——Maven 的 `start` 模块会调用 `pnpm install --frozen-lockfile`、`pnpm build` 与 `vitest run`）。
4. 依赖变更 MUST 提交更新后的 `web/pnpm-lock.yaml`，并保持 `package.json` 与 `frontend-maven-plugin` 里钉死的 Node/pnpm 版本一致。
5. 改了示例接口/页面行为后同步 `docs/business/business-code-map.md`；只改前端约定时同步 [frontend-workspace.md](frontend-workspace.md)。

**完成判据**：`web/` 构建产物进入 `start/target/classes/static`；`pnpm build`（含 `tsc --noEmit`、`eslint . --max-warnings 0`）与 `vitest run` 通过；`mvnw clean verify` 绿。

## P11 新增需要外部服务的测试

**适用**：测试要连真实模型、真实数据库或其它外部 HTTP 服务。

1. 测试类或方法打 `@Tag("needs-external")`；默认 `mvnw clean verify` 会排除它，不加跳过参数也不会失败。
2. 本地运行用 `mvnw -Pexternal verify`（或 `-Pexternal -Dtest=<类>`）；启动时用 `ExternalRequired.assertEnvPresent("ENV_NAME")` 守卫，环境变量缺失快速失败，不要静默跳过。
3. 外部服务的地址/密钥只从环境变量读取，不写进 `application.yaml`、测试代码或文档；缺失时提示设置变量或去掉 `-Pexternal`。
4. 把新增的外部标签/配置同步到本 playbook 与 [coding-guide.md](coding-guide.md) 的“测试怎么写”。

**完成判据**：默认 `verify` 不依赖外部服务；`-Pexternal` 缺环境变量时失败原因清晰；不把真实密钥或本机路径提交进仓库。

## 处理不确定时的决策顺序

1. 已有业务文档/测试能回答 → 按它做，不重新发明。
2. 仓库已有同类模式 → 照做（先搜索同层代码与测试）。
3. 涉及产品规则、对外契约、数据保留、安全或跨进程架构 → 问用户，不自行扩大范围。
4. 纯技术细节且无先例 → 选最小、可测试、符合依赖方向的方案，在提交说明中写理由；不引入新框架/中间件。
