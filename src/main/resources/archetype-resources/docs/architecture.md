# 架构与可执行规则

规则按**包角色**写，不按业务名写。新增一个领域上下文 `<ctx>` 时，不需要修改 `ArchitectureTest`；只要包名落在已声明的角色里，它就自动受保护。

## 包角色

根包是项目的主 Java 包（即入口类所在包）。下表里的 `<ctx>` 是上下文名，`<name>` 是工作流/集成名；它们是占位符，不是固定业务列表。

| 包 | 放什么 | 允许依赖 |
|---|---|---|
| `<root>` | 唯一 Spring Boot 入口 | JDK、Spring Boot 装配相关、kernel、adapter、infrastructure、start；根包只能有这一个类 |
| `kernel` | 最小共享内核（`DomainException`） | 仅 JDK 和 kernel |
| `domain.<ctx>` | 聚合、值对象、不变量、领域端口 | JDK、kernel、同上下文 domain/event |
| `domain.<ctx>.event` | 已发布事实契约 | 必须是 public record；JDK、kernel、同事件包；字段只用 String/基本类型 |
| `app.<ctx>` | 用例、Command/View DTO、事务边界 | JDK、kernel、同上下文 app/domain、任意 domain event、有限的 Spring API |
| `app.workflow.<name>` | 跨上下文编排；短事务 `*AppService` 或非事务 `*Workflow` | JDK、kernel、任意 app/event/workflow；**不能依赖任何 domain** |
| `infrastructure.<ctx>` | 端口实现（MyBatis XML mapper） | JDK、kernel、同上下文 domain/app/infrastructure、Spring stereotype + MyBatis；禁止 JDBC/JPA |
| `infrastructure.integration.<name>` | 调用方端口的 ACL / 第三方 SDK 适配 | JDK、kernel、任意 app、同包 helper、Spring stereotype、`org.springframework.beans.factory.annotation`（仅 `@Value` 配置注入）、`integration-sdk-allowlist.txt` 中的包；public 类必须实现 app 端口；**不能依赖 domain、MyBatis** |
| `infrastructure.config.<name>` | 只读 `@Value` 配置适配器（无 SDK、无跨上下文调用） | JDK、kernel、任意 app、同包 helper、Spring stereotype、`org.springframework.beans.factory.annotation`（仅 `@Value`）、`org.springframework.context.annotation`；**不能依赖 domain、MyBatis、第三方 SDK** |
| `adapter` | HTTP 入站、请求/响应、错误映射 | JDK、kernel、任意 app、adapter、Spring Web/HTTP/stereotype |
| `start.<ctx>`（可选） | 额外装配 | JDK、kernel、adapter、infrastructure、start；不直接 import app/domain |

`app.<ctx>` 与 `infrastructure.<ctx>` 的 `<ctx>` 必须相同才能互相引用；`app.workflow.*` 是唯一的 app 层跨上下文协调者，`infrastructure.integration.*` 是唯一的跨上下文同步适配层。`app.<ctx>` 必须有对应的 `domain.<ctx>`——纯端口/DTO 的技术能力包要么并入使用它的上下文，要么放进 `app.workflow.<name>`。

```mermaid
flowchart TB
    ADAPTER["adapter<br/>入站"] --> APP["app + app.workflow"]
    APP --> DOMAIN["domain + domain.event"]
    INFRA["infrastructure + integration"] --> APP
    INFRA --> DOMAIN
    ADAPTER --> KERNEL["kernel"]
    APP --> KERNEL
    DOMAIN --> KERNEL
    START["start"] --> ADAPTER
    START --> INFRA
```

## 规则清单

`ArchitectureTest` 共 19 条；没有 `allowEmptyShould(true)`。

| 规则 | 说明 |
|---|---|
| `kernelDependsOnlyOnTheJdkAndKernel` | kernel 不得引入 Spring 或业务上下文 |
| `domainDependsOnlyOnTheJdkKernelAndDomain` | domain 的外部依赖只有 JDK、kernel、domain |
| `domainDoesNotUseInfrastructureJdkApis` | 明确禁止 `java.sql`、`javax.sql`、`java.net`、`java.nio.file`、`java.util.logging`、JMX、RMI、security 等 |
| `appDependsOnlyOnTheJdkKernelDomainAndApplicationSpringApis` | app 只允许 Spring context、stereotype、`transaction.annotation`；JDBC/Web/LangChain4j/Jackson 等会失败 |
| `adapterDependsOnlyOnTheJdkKernelApplicationAdapterAndSpringWeb` | adapter 不能 import domain；Spring 仅 Web/HTTP/stereotype |
| `infrastructureCoreDependsOnlyOnTheJdkAndDomainAndMyBatis` | 普通 infrastructure 只允许 Spring stereotype + MyBatis；禁止 JDBC/JPA |
| `integrationAdaptersDependOnlyOnApplicationAndAllowlistedSdks` | integration 只允许 app、kernel、Spring stereotype/`@Value` 与 allowlist 中的第三方包；app/domain 包白名单仍禁止这些 SDK |
| `configClassesDependOnlyOnTheJdkKernelApplicationAndSpringConfiguration` | `infrastructure.config` 只允许 app、kernel、Spring 配置注解与 `@Value`；不允许 SDK 与 domain |
| `bootstrapClassDependsOnlyOnTheJdkSpringBootAndCompositionRoot` | 根包入口不能直接依赖 app/domain |
| `applicationAndAdapterNeverDependOnInfrastructure` | 即使白名单调整，也不允许 app/adapter → infrastructure |
| `dependenciesFollowTheLayerAndContextPolicy` | 核心规则：按角色/上下文逐条检查依赖；跨上下文、workflow 位置、integration 位置都在这里 |
| `allMainClassesUseDeclaredLayerAndContextPackages` | 根包下的每个 main 类都必须落入某个声明的角色；`org.smm...` 之外或随意新包都会失败 |
| `rootPackageHasExactlyOneSpringBootEntryPoint` | 根包只能有一个类，且必须是 `@SpringBootApplication` |
| `publishedEventContractsAreImmutablePublicRecords` | `domain.<ctx>.event` 中的类型必须是 public record；结合角色策略，字段不能带领域对象 |
| `integrationAdaptersImplementAnApplicationPort` | `infrastructure.integration.*` 的 public 类必须实现一个 app 端口；同包非 public helper 可以存在 |
| `everyApplicationContextHasADomainCounterpart` | 每个 `app.<ctx>` 必须存在 `domain.<ctx>`（含 event）；没有领域类型的包说明切错了，见包角色说明 |
| `transactionsLiveOnlyOnPublicAppServiceMethodsThatNeedOne` | 无类级 `@Transactional`；只能在 `app` / `app.workflow` 的 public 实例方法上；public 的 `*AppService` 方法必须有；`*Workflow` 故意不叫 AppService，因而不开事务 |
| `modulesHaveNoCycles` | Maven 模块（kernel/domain/app/infrastructure/adapter/start）无环 |
| `contextGraphsHaveNoCycles` | domain、app、infrastructure 的上下文切片图无环 |

## 持久化：只有 MyBatis

- 业务持久化只写 `infrastructure.<ctx>` 的 `*Mapper` 接口、MyBatis XML（`infrastructure/src/main/resources/mapper/*.xml`）、Row 对象和 `MyBatis*Repository`；domain 只看到端口。
- `infrastructure` 依赖 `mybatis-spring-boot-starter`，`start` 配置 `mybatis.mapper-locations=classpath:mapper/*.xml`；没有 MyBatis、JPA 和直接 `JdbcClient` 并存的选择。
- MyBatis 只出现在 infrastructure：domain/kernel 禁止依赖，integration 也不能 import 它。MyBatis 不会成为 domain/app 的类型。
- XML mapper 用显式 `resultMap`；Row 类型是 infrastructure 的内部实现，不能出现在 app 端口或 domain 事件。

## 第三方 SDK 与 integration

- `integration-sdk-allowlist.txt`（start 测试资源）列出只允许在 `infrastructure.integration` 出现的第三方包；当前预置 `dev.langchain4j..`、`tools.jackson..`。SDK 依赖仍要显式写 POM。
- integration 的 Spring 白名单只有 stereotype 和 `org.springframework.beans.factory.annotation`（`@Value` 配置注入）；其它 Spring 包（例如 `Environment`）仍会被拒绝。
- public 的 integration 类必须实现 app 端口；同包非 public helper 可以复用 SDK 类型。app/domain 的白名单没有这些包，因此 SDK 类型不会越过应用端口。
- 新增 SDK = POM 依赖 + allowlist 条目 + 端口/适配器 + 测试；不要放宽 app/domain 的导入白名单。

## 配置适配器：只读、无 SDK

- 不含第三方 SDK、只把 `@Value` 读到的配置翻译成调用方端口值的适配器放 `infrastructure.config.<name>`；它不允许 import domain、MyBatis 或任何 SDK。
- 需要进程内缓存或任何第三方库的适配器仍属于 `infrastructure.integration.<name>`，并按 SDK 规则登记 allowlist。
- `infrastructure.config` 允许的 Spring 包只有 stereotype、`org.springframework.beans.factory.annotation`（`@Value`）与 `org.springframework.context.annotation`（`@Configuration`/`@Bean`）；其它 Spring 包仍被拒绝。

## 导入完整性

`importClasses()` 不是调用 `importPackages` 后数一个下限。它：

1. 从根 `pom.xml` 读出所有 reactor 模块；
2. 要求每个模块的 `target/classes` 都存在并且至少有一个 main class；
3. 直接 `importPaths` 这些目录；
4. 把文件系统里的全部 main class 名与 ArchUnit 实际导入的名称做**精确集合相等**；
5. 任何包外类、漏读 class、模块遗漏都会失败。

这就是为什么该规则不受 Archetype integration test 的 `target/test-classes/...` 路径影响，也不依赖测试类路径上依赖是目录还是 JAR。

ArchUnit 1.5.1 读 class 失败默认只有 WARN；精确集合断言把这个漏洞变成构建失败。

## Maven Enforcer

- 根 POM：禁止 Lombok、要求 JDK 17–27、Maven 3.9+。
- `kernel`：禁止 Spring、SLF4J、Jackson、MyBatis/Baomidou、Commons、Guava、Hutool 及其他业务模块。
- `domain`：禁止 Spring、SLF4J、Jackson、MyBatis/Baomidou、Commons、Guava、Hutool，以及 app/infrastructure/adapter/start 模块。
- `app`：禁止 infrastructure/adapter/start。
- `infrastructure`：禁止 adapter/start；允许 app 是为了实现调用方端口（Gateway）。
- `adapter`：禁止 infrastructure/start；不直接声明 domain 依赖。
- `start`：只声明 adapter / infrastructure / SQLite 驱动 / 测试依赖。

ArchUnit 仍检查传递进入 classpath 的越权 import；Enforcer 只是把很多绕过提前到依赖解析阶段。

## 事务边界

文档与注释也是可执行约束：`DocumentationTest` 检查所有 Markdown 从 `AGENTS.md` 可达、每个 `docs/` 文件被 AGENTS 直接链接、相对链接可解析；`docs/` 顶层只允许业务无关的架构/工程文档，业务文档必须位于 `docs/business/`；架构/工程文档、`AGENTS.md`、`README.md` 不得出现当前业务类型名或上下文名；`docs/business/business-code-map.md` 覆盖全部 domain 顶层类型/AppService/Workflow；关键类型和 public 方法有 Javadoc。如何写见 [coding-guide.md](coding-guide.md)，按任务改见 [change-playbooks.md](change-playbooks.md)，业务映射见 [business/business-code-map.md](business/business-code-map.md)。

当前全部 `@Transactional` 都在 app 的 public 实例方法上。规则要求：

- 类级 `@Transactional` 全局禁止；
- public 的 `*AppService` 方法必须带 `@Transactional`，读方法可以 `readOnly = true`；
- 非 app 层（包括 adapter、infrastructure、domain）不能带；
- 编程式事务 API 不进入 app 的 Spring 白名单（只放行 `org.springframework.transaction.annotation`）。

Spring 的代理仍要求外部调用（自调用不会经过代理）；静态规则不能替代这一点，新用例要有集成测试覆盖。

**长流程模式**：`app.workflow.<name>.*Workflow` 没有 `@Transactional`，按顺序调用短用例/端口；每个被调用的 `*AppService` 自己开短事务。典型模式是：`*Workflow` → `*AppService` 写状态 → 事务外调用 `infrastructure.integration` 端口 → `*AppService` 写回。不要把这类类命名为 `*AppService`，否则事务规则会要求它带 `@Transactional`。模板示例业务中有一个只读长流程实例，具体入口见 [business/sample-interactions.md](business/sample-interactions.md)。

## 如何证明规则会拦

可以在临时副本里做这些破坏；源仓库不要提交这些类：

1. 新建 `domain.a.A` 引用 `domain.b.B`，再让 `domain.b` 引用 `A`：角色策略和上下文无环规则失败。
2. 在 `app.a` 里 import `domain.b.B`：角色策略失败。
3. 在 `adapter.a` 里直接 import `domain.a.A`：adapter 白名单和角色策略失败。
4. 新建 public 的 `app.a.*AppService` 方法但不加 `@Transactional`：事务规则失败。
5. 在 `domain` 模块的 `com.other` 包建类：导入精确断言失败。
6. 在根包以外新增 `org.smm...` 下的业务类：导入精确断言 + 未声明角色失败。

只改文档不能改变这些结果。

## 添加约束的正确方式

- 结构规则写成包角色或 ArchCondition，不写业务上下文名单。
- 依赖版本/库级禁令写成对应模块 POM 的 Enforcer。
- 新增或修改规则时，同时更新本文档的规则表和生成模板中的 `README.md` 约束表。
- 不能机器检查的内容只能写“建议”，不得写成必须。

## 质量门

| 模块 | JaCoCo 行覆盖最低值 | PITest |
|---|---|---|
| kernel | 100% | — |
| domain | 90% | 变异分数 ≥90%，测试覆盖 ≥90% |
| app | 90% | 变异分数 ≥90%，测试覆盖 ≥90% |
| infrastructure | 85% | — |
| adapter | 90% | — |
| start | 不设门槛（装配/测试层） | — |

- 覆盖率报告在 `<module>/target/site/jacoco/`，PITest 报告在 `<module>/target/pit-reports/`。
- PITest 只覆盖 domain/app 两个核心模块；infrastructure/adapter 由行覆盖和 SQLite/MockMvc 行为测试负责。
- 数据库：`SchemaOwnershipTest` 在 SQLite 内存库上加载 `db/schema.sql`，用 JDBC `DatabaseMetaData` 读取表与已导入外键；表归属由 `db/table-owners.properties` 声明（引擎生成的影子表也要声明）。同上下文外键允许，跨上下文外键失败；测试内还有跨/同上下文的样例外键验证检测器。当前示例业务的外键归属见 [business/business-code-map.md](business/business-code-map.md)。
- `-DskipTests`、`-Dmaven.test.skip`、`-Djacoco.skip`、`-Dpitest.skip` 等本地跳过参数不能作为提交理由；CI 必须使用不带这些参数的 `clean verify`。

## 已知边界

- 分支保护、required check、CODEOWNERS 不在仓库文件内；本地 `mvn verify` 只能算开发反馈。远端必须单独设置才能防止直接绕过。
- PITest 没有覆盖 infrastructure/adapter/start；`start` 不设行覆盖门槛。
- 数据库权限/归属是声明式配置：每张表必须在 `db/table-owners.properties` 中声明归属；新增表不声明会失败。它不是数据库权限隔离。
- SQLite 是唯一的数据库：运行时与测试都用它（`start/src/main/resources/application.yaml`、`start/src/test/resources/application-test.yaml`）。切换到其它数据库不属于骨架已验证的范围，必须补真实运行测试并同步文档。
- JDK 版本域是 17–27（Spring Boot 4.2 的支持范围），Maven 最低 3.9；更旧环境不支持。
- 这是一个 DDD-lite 骨架，不是通用 BPM/消息平台；跨进程一致性需要 integration event + outbox，需要另行设计和补规则。
- `DocumentationTest` 只检查 Javadoc 是否存在，不判断注释是否有信息量；文档可达性与映射覆盖也不能证明业务描述准确。这些仍由代码审阅和业务评审负责。