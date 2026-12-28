# 项目根文档（DDD-lite 多模块骨架）

> 一个 Java 17+ + Spring Boot 4.2 的 DDD-lite Maven 多模块脚手架。
> 重点不是把类名叫 AggregateRoot / ValueObject，而是**让不合法依赖、事务位置和未检查的类真的会让构建失败**。

当前示例用 Order × Inventory 展示三个跨上下文模板：**Gateway + ACL、应用层编排、领域事件**；持久化通过 **MyBatis XML mapper**；架构规则本身只认“层 + 角色 + 上下文”的包约定，不认订单或库存这些业务名。

> **AI / 新接手者**：先读 [AGENTS.md](AGENTS.md)（唯一入口：文档地图、MUST 阅读触发、任务路由）。改业务前读 [docs/business-code-map.md](docs/business-code-map.md)；写代码前读 [docs/coding-guide.md](docs/coding-guide.md)；动手按 [docs/change-playbooks.md](docs/change-playbooks.md) 的 P 编号执行。

## 快速开始

要求：**JDK 17–27**、**Maven 3.9+**。仓库自带 `mvnw`（首次会下载 Maven 3.10.2），也可以使用本机 Maven。

```bash
./mvnw clean verify     # 测试 + 17 条 ArchUnit + Enforcer + JaCoCo + PITest + 文档/注释检查
./mvnw clean install    # 同样跑完所有闸门后再安装模块
./mvnw -pl start spring-boot:run
```

默认 `http://localhost:8080`，H2 内存库，开箱即用。启动时会 seed `SKU-1` 库存 10 件。

```bash
# 1) Gateway：查库存（返回 {sku, requested, available, enough}）
curl -s 'http://localhost:8080/api/checkouts/availability?sku=SKU-1&quantity=2'

# 2) Orchestration：下单并预占库存（一个本地事务）
curl -sX POST http://localhost:8080/api/checkouts \
  -H 'Content-Type: application/json' \
  -d '{"customerId":"customer-1","sku":"SKU-1","quantity":3,"amount":300.00,"currency":"CNY"}'

# 3) Domain events：支付 / 取消（库存通过事件确认 / 释放）
curl -s -X POST http://localhost:8080/api/checkouts/<orderId>/pay
curl -s -X POST http://localhost:8080/api/checkouts/<orderId>/cancel
curl -s http://localhost:8080/api/checkouts/<orderId>
curl -s http://localhost:8080/api/orders/<orderId>          # 只读
```

写操作**只**走 `/api/checkouts`；订单冲突返回 409 `application/problem+json`；找不到 404；非法 id 或参数 400；订单号是 UUID。

## 包与角色（规则只认这些）

根包是项目的主 Java 包（即入口类所在包）。每个层下面的第一段是上下文，例如 `domain.order`、`app.inventory`；不是类名或框架名。

| 包 | 角色 | 允许依赖 |
|---|---|---|
| `<root>` | Spring Boot 入口 | 只能有一个类，且必须是 `@SpringBootApplication`；只允许 JDK、Spring Boot 和装配入口 |
| `kernel` | 最小共享内核 | 只允许 JDK 和 kernel 自己；不得有 Spring、MyBatis 或业务上下文 |
| `domain.<ctx>` | 领域上下文 | JDK、kernel、**同一上下文的 domain**；其他上下文的 `.event` 不能反向依赖 |
| `domain.<ctx>.event` | 已发布事件契约 | 必须是 public record；只能依赖 JDK、kernel、同事件包；字段不能带领域对象（示例用 String ID） |
| `app.<ctx>` | 应用上下文 | JDK、kernel、自己的 domain、自己的 app；可以订阅任意上下文的 event；只允许 Spring 的 context / stereotype / transaction.annotation |
| `app.workflow.<name>` | 跨上下文编排；`*Workflow` 为非事务长流程 | JDK、kernel、任意 app、任意 event、workflow；**不能 import domain** |
| `infrastructure.<ctx>` | 持久化/本地实现 | JDK、kernel、同上下文的 domain/app/infrastructure；只允许 Spring stereotype + **MyBatis**（XML mapper，不用 JdbcClient） |
| `infrastructure.integration.<name>` | 跨上下文 Gateway / 第三方 SDK 的 ACL | JDK、kernel、任意 app、同包 helper、Spring stereotype、`org.springframework.beans.factory.annotation`（`@Value`），以及 **integration-sdk-allowlist.txt** 中的包；public 类必须实现 app 端口；不能 import domain、MyBatis |
| `adapter.<ctx>` | 入站 HTTP 适配 | JDK、kernel、任意 app、adapter；只允许 Spring stereotype / Web / HTTP；**永远不能 import domain 或 infrastructure** |
| `start.<ctx>`（可选） | 装配代码 | 只允许 JDK、kernel、adapter、infrastructure、start；禁止直接 import app / domain |

`app.order` 不能 `import app.inventory`；后者也不能反向。只有 `app.workflow.*` 可以调用多个 AppService。同步跨上下文调用只由 `infrastructure.integration.*` 实现；普通 `infrastructure.order` 只能碰 order 自己的 app/domain，并且只能用 MyBatis。

所有 application 代码只能通过 MyBatis XML mapper 持久化；`JdbcClient` 等直接 JDBC 访问不在允许范围内。第三方 SDK 只能出现在 `infrastructure.integration` 的 public 适配器或同包 helper 中，app/domain 的包白名单不允许这些 SDK。

```mermaid
flowchart TB
    ADAPTER["adapter<br/>HTTP 入站"] --> APP["app<br/>用例 + app.workflow 编排"]
    APP --> DOMAIN["domain<br/>聚合 · 端口 · event 契约"]
    KERNEL["kernel<br/>DomainException"]
    INFRA["infrastructure<br/>MyBatis · integration ACL"] --> DOMAIN
    INFRA --> APP
    ADAPTER --> KERNEL
    START["start<br/>装配"] --> ADAPTER
    START --> INFRA
    DOMAIN --> KERNEL
    APP --> KERNEL
```

## 可执行约束

规则在 `start` 模块的 `ArchitectureTest` 与各模块 POM 的 Maven Enforcer 中。**没有对应自动检查的句子只是说明，不算约束。**

| 约束 | 机器检查 |
|---|---|
| domain 只用 JDK、kernel、自己的 domain；禁止 `java.sql`、`java.net`、`java.nio.file`、日志等 JDK 基础设施 API | `domain/pom.xml` Enforcer + `ArchitectureTest.domainDoesNotUseInfrastructureJdkApis` / 分层白名单 |
| 跨上下文依赖按角色表判断；新上下文自动覆盖 | `dependenciesFollowTheLayerAndContextPolicy`（自定义 ArchCondition） |
| 所有 main class 都在已声明角色包内；每个模块都有 main class | `allMainClassesUseDeclaredLayerAndContextPackages` + 导入断言 |
| 所有模块的所有 main class 都必须被 ArchUnit 导入，包括根包外的类 | `reactorClassDirectories` 直接导入 `target/classes`，与 `reactorMainClassNames` 做**精确集合相等** |
| 根包只能有唯一的 `@SpringBootApplication` | `rootPackageHasExactlyOneSpringBootEntryPoint` |
| 发布事件必须是 public record | `publishedEventContractsAreImmutablePublicRecords` |
| integration 的 public 类必须实现 app 端口；同包 helper 可以存在 | `integrationAdaptersImplementAnApplicationPort` |
| 第三方 SDK 只在 integration 中出现；app/domain 不允许 import | `integrationAdaptersDependOnlyOnApplicationAndAllowlistedSdks`；app/domain 的包白名单；allowlist 由 `integration-sdk-allowlist.txt` 加载 |
| 持久化只用 MyBatis：无 JDBC/JPA/其他 ORM import | `infrastructureCoreDependsOnlyOnTheJdkAndDomainAndMyBatis`；MyBatis 只允许在 infrastructure，不进 domain/kernel |
| `@Transactional` 只能出现在 `app.*` / `app.workflow.*` 的 public 实例方法；所有 public 的 `*AppService` 方法都必须有它；全局禁止类级注解；长流程用 `*Workflow`，不使用事务 | `transactionsLiveOnlyOnPublicAppServiceMethodsThatNeedOne` + `noClasses()` 规则 |
| app / adapter 永不依赖 infrastructure；adapter 永不依赖 domain；start 不直接依赖 app/domain | 分层白名单 + `applicationAndAdapterNeverDependOnInfrastructure` |
| 模块图与 context 图无循环 | `modulesHaveNoCycles`、`contextGraphsHaveNoCycles` |
| 禁用 Lombok | 根 POM Enforcer |
| JDK 17–27、Maven 3.9+ | 根 POM Enforcer |
| 行覆盖：kernel ≥100%、domain/app ≥90%、infrastructure ≥85%、adapter ≥90% | 各模块 POM 的 `jacoco-maven-plugin` `check`（`verify` 阶段） |
| domain/app 的变异分数 ≥90%，被变异类的行覆盖 ≥90% | 两个模块 POM 的 `pitest-maven` + `pitest-junit5-plugin`（`verify` 阶段） |
| 数据库只允许同上下文外键；表归属写在 `db/table-owners.properties`；跨上下文外键失败 | `SchemaOwnershipTest` 在 H2 与 SQLite 上加载 `db/schema.sql`，用 `DatabaseMetaData` 检查表归属与 `getImportedKeys`；样例覆盖跨上下文拒绝、同上下文允许 |
| 不允许“空规则通过” | 无 `allowEmptyShould(true)`；每个规则对象都有真实目标，导入断言要求精确覆盖 |
| 文档从 `AGENTS.md` 可达；业务映射覆盖全部 domain 类型、AppService、Workflow；关键 Javadoc 存在 | `DocumentationTest`：Markdown 链接/可达性、`docs/business-code-map.md` 覆盖、javac AST 检查 Javadoc；Javadoc 内容质量仍由审阅负责 |

为什么导入采用“扫 `target/classes` 再 `importPaths`”，而不是 `importPackages`：Archetype 的 integration test 会把生成项目放在外层的 `target/test-classes` 下，且模块依赖可能以 JAR 出现在测试类路径；前一种做法不依赖 classpath 解析，也不受这个路径影响。

ArchUnit 读 class 失败默认只有 WARN；`reactorMainClassNames` 与 imported 名称集合做 `containsExactlyInAnyOrderElementsOf`，所以任何漏读都会失败。

## 质量门

`./mvnw clean verify` 会在测试之后运行以下门槛，失败即 BUILD FAILURE：

| 模块 | 行覆盖（JaCoCo） | 变异测试（PITest） |
|---|---|---|
| kernel | ≥100% | — |
| domain | ≥90% | 变异分数 ≥90%，测试覆盖 ≥90% |
| app | ≥90% | 变异分数 ≥90%，测试覆盖 ≥90% |
| infrastructure | ≥85% | — |
| adapter | ≥90% | — |
| start | 不设门槛（只有启动类与测试） | — |

- 覆盖率报告在 `<module>/target/site/jacoco/`；Mutation 报告在 `<module>/target/pit-reports/`。
- PITest 只变异 `domain` 与 `app` 两个核心模块的全部类；infrastructure/adapter 以行覆盖 + H2/MockMvc 测试负责，start 是装配与端到端测试层。
- 以下行为会成功让本地命令跳过门槛，但 CI 必须禁止：`-DskipTests`、`-Dmaven.test.skip`、`-Djacoco.skip`、`-Dpitest.skip`，或直接删改测试/规则/POM。要防这些，必须靠远端 required check + CODEOWNERS + 人工审阅。

## 长流程、第三方 SDK 与事务边界

- **短用例**用 `*AppService`：public 实例方法全部 `@Transactional`，事务只包住数据库步骤。
- **长流程**用 `app.workflow.<name>` 里的 `*Workflow`：它不叫 `*AppService`，所以不被强制加事务；可以按顺序调用多个短用例和集成端口。AI/外部 SDK 调用放在这里，绝不能放进数据库事务。当前 `CheckoutInspectionWorkflow` 是无事务、跨两步的只读编排；AI 会话的 workflow 继承同样结构，只需把外部调用放在两步之间。
- **外部 SDK 只能出现在 `infrastructure.integration`**：public 适配器实现 app 层端口，helper 可以是同包非 public 类。允许的第三方包写在 [integration-sdk-allowlist.txt](start/src/test/resources/architecture/integration-sdk-allowlist.txt)（当前示例条目：`dev.langchain4j..`、`tools.jackson..`），app/domain 的包白名单不包含它们；新增 SDK 必须同时改 POM 和这个 allowlist，并由代码审阅确认没有把 SDK 类型放进 app 端口。

## 三种交互模板

| 模板 | 入口 | 机制 | 代码入口 |
|---|---|---|---|
| Gateway + ACL | `GET /api/checkouts/availability` | checkout 在 `app.workflow.checkout` 定义 `InventoryGateway` 端口；`infrastructure.integration.checkout.InventoryGatewayAdapter` 实现并翻译 Inventory 的 `StockView`/`ReservationView` | `app/workflow/checkout/InventoryGateway.java`、`infrastructure/integration/checkout/InventoryGatewayAdapter.java` |
| Orchestration | `POST /api/checkouts` | `app.workflow.checkout.CheckoutAppService.checkout` 在同一个 `@Transactional` 里调用 `app.order` 与 Gateway | `app/workflow/checkout/CheckoutAppService.java` |
| Domain events | `POST /api/checkouts/{id}/pay` 或 `/cancel` | `app.order.OrderAppService` 发布 `OrderPaid(String)` / `OrderCancelled(String)`；`app.inventory.InventoryOrderEventListener` 同步确认/释放 | `domain/order/event/*`、`app/inventory/InventoryOrderEventListener.java` |

调研结论、适用场景、Mermaid 时序图和失败路径见 [docs/interaction-patterns.md](docs/interaction-patterns.md)。

## 代码地图（当前示例）

```text
kernel/               DomainException
domain/order/         Order、OrderId、CustomerId、Money、OrderStatus、OrderRepository
  event/              OrderPaid(String)、OrderCancelled(String)
domain/inventory/     Stock、StockReservation、Sku、Quantity、OrderRef、ReservationStatus、两个仓储端口
app/order/            OrderAppService（create/pay/cancel/get）
app/inventory/        InventoryAppService、InventoryOrderEventListener
app/workflow/checkout/ CheckoutAppService（短事务）、CheckoutInspectionWorkflow（非事务）、InventoryGateway、Command/View/快照
infrastructure/order|inventory/  MyBatisOrderRepository、MyBatisStockRepository、MyBatisStockReservationRepository（实现 domain 端口），以及 Row/Mapper 接口
infrastructure/src/main/resources/mapper/  OrderMapper.xml、StockMapper.xml、StockReservationMapper.xml
infrastructure/integration/checkout/ InventoryGatewayAdapter（ACL）
adapter/order|checkout|common/    REST 与 RFC 7807 异常映射（GET /api/checkouts/{id} 走 CheckoutInspectionWorkflow）
infrastructure/src/main/resources/db/  schema.sql、data.sql、table-owners.properties
start/                ArchetypeApplication、application.yaml、ArchitectureTest、CheckoutFlowTest
```

`InventoryGatewayAdapter` 的跨上下文调用是唯一允许的同步跨 app 依赖入口；它只翻译 app 视图，不 import domain。

## 测试

| 层 | 测试与职责 |
|---|---|
| kernel | `DomainExceptionTest` |
| domain | `OrderTest`、`MoneyTest`、`StockTest`、`StockReservationTest`（不变量与状态迁移） |
| app | `OrderAppServiceTest`、`InventoryAppServiceTest`、`CheckoutAppServiceTest`（fake 仓储/事件） |
| infrastructure | `MyBatisOrderRepositoryTest`、`MyBatisInventoryRepositoryTest`（真实 XML/H2）、`SchemaOwnershipTest`（H2 与 SQLite 表归属/外键） |
| adapter | `OrderControllerTest`、`CheckoutControllerTest`（MockMvc 状态码/JSON） |
| start | `CheckoutFlowTest`（全链路）、`ArchitectureTest`（17 条结构规则）、`DocumentationTest`（文档与注释） |

测试数量随业务代码演进，**以每次 `verify` 输出和 `<module>/target/surefire-reports` 为准，不要在本文档维护会过期的数字**。`mvn verify` 之前先 `clean`，避免删除/移动源文件后的历史 class 留在 `target/classes`。

## 加用例 / 加上下文

> 完整分步、触发时必读文档、完成判据和失败处理见 [docs/change-playbooks.md](docs/change-playbooks.md)；以下是速查，不是替代。

1. 不变量、状态迁移、端口放 `domain.<ctx>`；`@Transactional` 只加在 `app.*` / `app.workflow.*` 中 `*AppService` 的 public 实例方法上。
2. 普通 `app.<ctx>` 只调用自己上下文；要串多个上下文，新建 `app.workflow.<name>` 的类并让它只依赖 app DTO/服务。短事务用 `*AppService`；长流程/AI 调用用 `*Workflow`（非事务，不叫 `*AppService`）。
3. 需要同步调用另一个上下文或第三方 SDK：在调用方 app（通常是 workflow）定义端口，在 `infrastructure.integration.<name>` 实现并翻译；public 实现类必须实现 app 端口，SDK 包还要写入 `start/src/test/resources/architecture/integration-sdk-allowlist.txt`，app/domain 不得 import SDK 类型。
4. 需要发布事实：在 `domain.<ctx>.event` 建 public record，只放 String/基本类型；订阅方放 `app.<ctx>`。
5. 持久化只写 MyBatis XML mapper：新表用 mapper XML，不写 `JdbcClient`；新表/迁移表必须同步 `db/table-owners.properties`，同上下文外键允许、跨上下文外键不能通过。
6. 写/改关键类型和方法时补 Javadoc（见 [docs/coding-guide.md](docs/coding-guide.md) 的注释约定）；业务类型、规则或流程变化同步 [docs/business-code-map.md](docs/business-code-map.md)。
7. 不要为新上下文改 `ArchitectureTest` 的业务名单；包角色正确就会自动被检查。修改规则本身需要同步修改本文档的约束表与 [docs/architecture.md](docs/architecture.md)。

## 明确不做 / 留白

- 没有 CQRS 框架、outbox、Kafka/事件总线、MapStruct、搜索 DSL、AOP 日志、Security、Actuator。持久化固定为 MyBatis + XML mapper；不接 JPA/Hibernate，也不在业务代码中使用 JdbcClient。
- 领域事件是**进程内同步**（Spring `@EventListener`，与发布者同一事务）；不是跨进程 integration event，不做重试。
- 不做分布式 Saga 补偿；同一个 H2 数据源里用本地事务。
- MyBatis 的 `*Mapper`/Row 是 infrastructure 细节；domain 只看到 `*Repository` 端口，换持久化实现不影响 domain/app。
- 数据库默认 H2 内存 + seed `SKU-1`；`SchemaOwnershipTest` 会在 H2 与 SQLite 上加载 schema 验证表归属/外键边界，运行时仍是 H2。生产/面试教练要切 SQLite、MySQL 或 PostgreSQL 时，改数据源、驱动、`schema.sql` 和 `data.sql`，未做运行期数据库兼容验证。
- MyBatis 仓储的 `save` 先 update 再 insert，不处理并发写冲突（代码里有 `shortcut:` 注释）。
- 一个订单只对应一个 SKU 的一张预占；金额由请求传入，不接价格目录；不做超时释放。
- 没有鉴权、没有分页；这是骨架，不是成品业务系统。
- 数据库允许**同上下文**外键，禁止跨上下文外键；表归属由 `db/table-owners.properties` 声明（当前 `stock_reservation.sku → stock.sku` 是库存上下文内的外键）。跨上下文的关联仍只通过 ID 在应用层维护。
- PITest 不覆盖 `infrastructure` / `adapter` / `start`；这些层只有行覆盖或端到端测试。
- 集成层 SDK 白名单只控制 import 边界；SDK 的运行时配置/凭据管理不在骨架内，迁移 LangChain4j 时再补端口与体检。
- `DocumentationTest` 只能检查 Javadoc/文档是否存在、可达、业务映射是否覆盖；注释是否有信息量、业务文档是否准确，仍由代码审阅与业务评审负责。
- **规则挡代码，不挡人绕过流程**：删测试、改 `ArchitectureTest`、改模块 POM 仍可能绕过本地检查。要成为强制闸门，必须把 CI 的 verify 设为分支保护的 required check，并对这些文件启用 CODEOWNERS 审阅；本仓库不能替你证明远端设置。

文档入口与 MUST 阅读触发以 [AGENTS.md](AGENTS.md) 为准；规则说明见 [docs/architecture.md](docs/architecture.md)，代码写法见 [docs/coding-guide.md](docs/coding-guide.md)，任务步骤见 [docs/change-playbooks.md](docs/change-playbooks.md)，跨模块交互见 [docs/interaction-patterns.md](docs/interaction-patterns.md)，业务与代码映射见 [docs/business-code-map.md](docs/business-code-map.md)。