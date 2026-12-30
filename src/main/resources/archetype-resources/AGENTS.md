# AGENTS.md

这个项目是 Java 17+ + Spring Boot 4.2 的 DDD-lite 多模块骨架。**本文件是唯一入口**：先读完本文件，再按任务读下面的文档。约束词：**MUST（必须）** 违反即缺陷；**SHOULD（应当）** 是默认做法，偏离要写理由；**MAY（可以）** 可选。

## 开始任何任务前（MUST）

1. 读本文件，再读 [README.md](README.md)；任何代码或规则改动前读 [docs/architecture.md](docs/architecture.md)。
2. 用下面的文档地图按任务补读；按 [docs/change-playbooks.md](docs/change-playbooks.md) 对应 P 编号执行，完成判据以 playbook + [docs/coding-guide.md](docs/coding-guide.md) 的 DoD 为准。
3. 改业务前 **MUST** 读文末“业务文档”区的 [docs/business/business-code-map.md](docs/business/business-code-map.md)（以及交互相关的 [docs/business/sample-interactions.md](docs/business/sample-interactions.md)）的对应规则、用例路径和测试，并先读相关源码；不要只凭类名猜。
4. 产品规则、对外契约、数据保留、安全或跨进程架构不明确 → 问用户；技术实现沿用仓库已有模式，不新增框架/中间件。

## 文档地图（架构 / 工程约束；业务无关）

| 文档 | 回答什么 | 什么时候 MUST 读 | 什么时候 MUST 更新 |
|---|---|---|---|
| [README.md](README.md) | 项目总览、构建/运行命令、文档分类导航 | 首次进入；命令不确定时 | 构建/运行方式、文档导航变化时 |
| [docs/architecture.md](docs/architecture.md) | 可执行规则、包角色、依赖方向、数据库/SDK/事务约束、质量门 | **任何代码或规则改动前** | 规则、包角色、质量阈值、检查方式变化时 |
| [docs/coding-guide.md](docs/coding-guide.md) | 每层怎么写、命名、注释、测试与完成判据（占位符示例） | **写或改任何 main/test 代码前** | 编码约定或代码模板中的模式变化时 |
| [docs/change-playbooks.md](docs/change-playbooks.md) | 修改旧业务、加用例、加上下文、加表、加模块、改规则的分步作业与完成判据 | **接到任何变更任务、动手前** | 新增或改变一类变更流程时 |
| [docs/interaction-patterns.md](docs/interaction-patterns.md) | Gateway / 编排 / 领域事件的业务无关选型、事务与失败语义 | **新增或修改跨上下文调用、事件、workflow 前** | 交互模式或失败语义变化时 |
| [docs/frontend-workspace.md](docs/frontend-workspace.md) | `web/` 前端的目录、命令、Maven 构建接入、测试与门禁 | **改 `web/` 或接前端页面/构建前** | 前端目录、构建或测试约定变化时 |

**文档分类是硬约定**：`docs/` 顶层只放业务无关的架构/工程约束；具体业务规则、类型名、接口、表、流程和测试映射只放 `docs/business/`。架构/工程约束文档、`AGENTS.md`、`README.md` MUST 保持业务无关。业务文档（当前是模板示例）的入口见文末「业务文档」区。

新增 `docs/*.md` **MUST** 放进正确分类并在本文件直接链接、写明读写时机；否则 `DocumentationTest` 失败。文档里的路径、类名、规则编号和测试名是代码契约的一部分，代码变了 MUST 同步。

## 任务路由

| 任务 | 必读文档（地图之外） | 作业书 |
|---|---|---|
| 修改现有业务规则/用例 | business-code-map 对应章节、coding-guide 的 domain/app | P1 |
| 在现有上下文新增用例 | coding-guide、business-code-map | P2 |
| 新增/修改领域事件与订阅者 | interaction-patterns、coding-guide | P3 |
| 新增业务上下文 | architecture、coding-guide、business-code-map、interaction-patterns | P4 |
| 新增/修改表、列、Mapper | coding-guide、architecture、business-code-map | P5 |
| 新增/修改跨上下文同步调用或 SDK | interaction-patterns、architecture、coding-guide | P6 |
| 新增 Maven 模块 | architecture、根 POM、README；**先向用户确认** | P7 |
| 改架构规则、质量阈值、CI | architecture、README、ArchitectureTest、模块 POM；**先向用户确认** | P8 |
| 只改文档/注释 | coding-guide 注释约定、本文件文档分类 | P9 |
| 新增/修改前端页面、API 调用或前端构建 | frontend-workspace、architecture（接口契约） | P10 |
| 新增需要外部服务的测试 | coding-guide 的测试写法、frontend-workspace 的测试命令（前端） | P11 |

## 硬规矩

1. 改完运行 `./mvnw clean verify`（Windows：`.\mvnw.cmd clean verify`）。必须绿；失败就改代码，**不要**改测试、删规则、加 `allowEmptyShould(true)`、跳过 Enforcer，或用 `-DskipTests` / `-Djacoco.skip` / `-Dpitest.skip` 绕过质量门。
2. 不用 Lombok（`@Data`、`@Slf4j` 等都禁止）。值对象、DTO 用 Java `record`；实体用显式 getter/行为方法，不提供 setter。
3. 包角色就是约束：`kernel`、`domain.<ctx>`、`domain.<ctx>.event`、`app.<ctx>`、`app.workflow.<name>`、`infrastructure.<ctx>`、`infrastructure.integration.<name>`、`infrastructure.config.<name>`、`adapter`、`start`。根包只放唯一的 Spring Boot 入口。长流程用 `*Workflow`，短事务用例用 `*AppService`。`app.<ctx>` 必须有对应的 `domain.<ctx>`（含 event）；纯端口/DTO 的技术能力包并入使用它的上下文或放 `app.workflow.<name>`。
4. 普通 `app.<ctx>` 不能依赖其他 app 上下文或其他 domain 上下文；只有 `app.workflow.<name>` 可以编排多个 app；它不能 import domain。
5. 应用上下文需要跨上下文同步能力或第三方 SDK 时，只能在自己或 workflow 的 app 层定义端口，由 `infrastructure.integration.<name>` 实现并翻译。public 适配器必须实现 app 端口，不能 import domain；SDK 包要写入 `start/src/test/resources/architecture/integration-sdk-allowlist.txt`。app/domain 不能出现 SDK 类型，MyBatis 只能在普通 infrastructure 实现，不能在 integration。integration 额外允许 `org.springframework.beans.factory.annotation`（`@Value` 读取配置），其它 Spring 包仍不允许。只读 `@Value`、不含 SDK 的配置适配器放 `infrastructure.config.<name>`（同样只允许 stereotype、`@Value` 与 `org.springframework.context.annotation`）。
6. Adapter 只依赖 app/kernel/Spring Web，永远不能 import domain 或 infrastructure。`app.*` 不能 import infrastructure。
7. `domain.<ctx>.event` 里是 public record，只放 String/基本类型，不能带领域对象。普通 `app.<ctx>` 可以订阅任意事件；事件发布者不知道订阅者。
8. `@Transactional` 只加在 `app.*` / `app.workflow.*` 的 `*AppService` 的 public 实例方法；所有 public 的 `*AppService` 方法都必须有它；全局禁止类级注解。AI/外部 SDK 的长流程放在 `*Workflow`（非事务），事务外调用外部端口，短数据库步骤仍调用 `*AppService`。
9. `domain` 只依赖 JDK、kernel 和自己的 domain；禁止 JDBC、网络、文件、日志等 JDK 基础设施 API。
10. 不新增无法自动验证的“规范”。能写成 Enforcer / ArchUnit / 测试的就写成检查；不能机器的，只能明确写“建议”，不要写成硬约束。
11. 不要为新业务上下文往 `ArchitectureTest` 加具体业务名单（上下文名、聚合名等）。规则是通用的，按包角色自动覆盖。
12. 质量门不得擅自降低：JaCoCo 行覆盖 kernel ≥100%、domain/app ≥90%、infrastructure ≥85%、adapter ≥90%；PITest（domain/app）变异分数和测试覆盖均 ≥90%。确需调整阈值，必须由用户明确同意并同步改文档，不能用 skip 开关。
13. 数据库 schema 只允许同上下文外键，禁止跨上下文外键；每张表必须在 `db/table-owners.properties` 中声明归属。`SchemaOwnershipTest` 失败时改设计或归属，不要删检测器；跨上下文关系仍用应用层 ID。
14. 持久化固定使用 MyBatis + XML mapper，业务代码不用 `JdbcClient`、JPA/Hibernate 或其它 ORM。Mapper/Row 类型只留在 infrastructure，domain 只看到 `*Repository` 端口；`mybatis.mapper-locations=classpath:mapper/*.xml` 必须保留。
15. 关键注释是代码契约：domain/app 每个顶层类型、domain/app 端口方法、`*AppService`/`*Workflow`/`*Controller`/`*EventListener` 的 public 方法、domain 中含分支/校验/状态变化的 public 方法 **MUST** 有非空 Javadoc；Javadoc 写约束、事务/失败语义，不复述签名；已知限制用 `// shortcut: <限制>, <何时升级>`。`DocumentationTest` 检查 Javadoc 存在性，内容质量由审阅负责。
16. 改业务 MUST 同步文末业务文档区的 `business-code-map`；新增业务 domain 类型、AppService、Workflow 不写入映射会让 `DocumentationTest` 失败。改规则/阈值 MUST 同步 architecture.md、README 和本文受影响条目。
17. 文档分离是硬约定：业务文档只放 `docs/business/`；`docs/` 顶层的架构/工程约束文档、`AGENTS.md`、`README.md` 不得出现具体业务类型名或上下文名（`DocumentationTest` 检查）。替换业务时替换 `docs/business/` 与对应代码/测试；架构/工程约束文档不为换业务而改。

## AI 开发节奏（SHOULD）

- 规则/设计先于代码：问题暴露时先用 `docs:` 锁定边界与失败语义，再 `feat:` 实现，同一提交同步 `business-code-map`。
- 过期选型文档在开头标注「历史档案，除非重做选型不必改」，当前结论写进 `docs/business/decisions-summary.md`，不要反复“修正”旧文档。
- 文档、测试、配置里不写本机绝对路径、环境变量值或密钥；需要外部服务的测试打 `@Tag("needs-external")` 并用 `-Pexternal` 手动运行。

## 模块角色速查（不绑定具体业务）

- `kernel`：最小共享内核，只放跨上下文、无框架依赖的基础类型。
- `domain.<ctx>`：聚合、值对象、端口、领域事件契约；只依赖 JDK、kernel、同上下文 domain。
- `app.<ctx>`：用例、Command/View DTO、事务边界；只依赖同上下文 app/domain。
- `app.workflow.<name>`：跨上下文编排者；不 import domain，不能直接写业务不变量。
- `infrastructure.<ctx>`：MyBatis 端口实现、Row/Mapper/XML、`db/schema.sql`、`db/table-owners.properties`。
- `infrastructure.integration.<name>`：跨上下文 Gateway / 第三方 SDK 的 ACL 适配器；带 SDK 的进程内缓存也放这里并登记 allowlist。
- `infrastructure.config.<name>`：只读 `@Value` 配置适配器，不含 SDK、不 import domain。
- `adapter`：HTTP 入站、请求/响应、错误映射；不 import domain/infrastructure。
- `start`：唯一 Spring Boot 入口、配置、架构/文档闸门与端到端测试。

当前示例业务的具体类、端口、表、API 与测试映射见文末业务文档区，不在本文件重复。

## 完成前（MUST）

- 代码、测试、文档在同一个改动里：业务规则 → `docs/business/business-code-map.md`；新用例 → 测试 + 映射；新上下文 → P4 全部包与映射章节；新文档 → AGENTS 文档地图并放入正确分类。
- 补/改同层测试并运行 `./mvnw clean verify`；不要用跳过参数。
- 向用户报告：改了什么、验证了什么、仍跳过/未验证什么。

## 边界（不要擅自加）

没有 CQRS 框架、outbox、Kafka/事件总线、MapStruct、搜索 DSL、AOP 日志、Security。持久化固定为 MyBatis，不接 JPA/Hibernate。领域事件目前是进程内同步 `@EventListener`；要跨进程先确认，再补 integration event + outbox。

## 本地强制与远端限制

本地 `mvn clean verify` 已包含测试、架构规则、文档/注释/文档分离检查、JaCoCo、PITest、表归属/外键检查和 Enforcer，但它仍是开发反馈：可以删测试、改 POM、改阈值或用 skip 参数绕过。要成为不可绕过的合入闸门，远端还要配置分支保护、required check（CI 的 verify）和 CODEOWNERS 保护 `ArchitectureTest`、`DocumentationTest`、SDK allowlist、表归属清单、模块 POM、CI 配置。仅在文档里写“必须遵守”不构成强制。

## 业务文档（模板示例；生成真实项目后 MUST 替换）

当前内容为模板自带的示例业务。生成真实项目后 MUST 用真实业务文档替换以下文件的内容（文件名和本表链接保持不变；如增删或改名，必须同步本表，否则 `DocumentationTest` 会失败）：

| 文档 | 回答什么 | 什么时候 MUST 读 | 什么时候 MUST 更新 |
|---|---|---|---|
| [docs/business/business-code-map.md](docs/business/business-code-map.md) | 示例业务规则、领域模型、用例、接口、数据表、测试和代码路径 | **改业务规则/用例/领域模型/API/表前** | **每次业务改动**；新增 domain 类型、AppService、Workflow 必须同步 |
| [docs/business/sample-interactions.md](docs/business/sample-interactions.md) | 示例业务对 Gateway / 编排 / 领域事件三个交互模板的具体实现、时序与失败路径 | **改示例业务交互、Gateway/ACL、事件订阅或 workflow 前** | 交互实现/测试变化时 MUST 更新 |
| [docs/business/decisions-summary.md](docs/business/decisions-summary.md) | 已拍板决策（不要再问）、已废弃方案（不要再带回）、状态与失败边界 | **动手前查有没有已拍板/已废弃的条目** | 决策拍板、方案废弃或边界变化时 |

业务文档中允许出现具体业务类名、上下文名、接口与表；架构/工程约束文档、`AGENTS.md`、`README.md` 不得复制这些业务名字或规则。替换业务时只需替换业务文档与对应代码/测试，架构约束文档保持不变。