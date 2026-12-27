# AGENTS.md

这个项目是 Java 17+ + Spring Boot 4.2 的 DDD-lite 多模块骨架。动手前先读 [docs/architecture.md](docs/architecture.md)；跨上下文交互先读 [docs/interaction-patterns.md](docs/interaction-patterns.md)。

## 硬规矩

1. 改完运行 `./mvnw clean verify`（Windows：`.\mvnw.cmd clean verify`）。必须绿；失败就改代码，**不要**改测试、删规则、加 `allowEmptyShould(true)` 或跳过 Enforcer。
2. 不用 Lombok（`@Data`、`@Slf4j` 等都禁止）。值对象、DTO 用 Java `record`；实体用显式 getter/行为方法。
3. 包角色就是约束：`kernel`、`domain.<ctx>`、`domain.<ctx>.event`、`app.<ctx>`、`app.workflow.<name>`、`infrastructure.<ctx>`、`infrastructure.integration.<name>`、`adapter`、`start`。根包只放唯一的 Spring Boot 入口。
4. 普通 `app.<ctx>` 不能依赖其他 app 上下文或其他 domain 上下文；只有 `app.workflow.<name>` 可以编排多个 app；它不能 import domain。
5. 应用上下文需要跨上下文同步能力时，只能在自己或 workflow 的 app 层定义端口，由 `infrastructure.integration.<name>` 实现；实现类必须实现 app 端口，且不能 import domain。
6. Adapter 只依赖 app/kernel/Spring Web，永远不能 import domain 或 infrastructure。`app.*` 不能 import infrastructure。
7. `domain.<ctx>.event` 里是 public record，只放 String/基本类型，不能带领域对象。普通 `app.<ctx>` 可以订阅任意事件；事件发布者不知道订阅者。
8. `@Transactional` 只加在 `app.*` / `app.workflow.*` 的 `*AppService` 的 public 实例方法；所有 public 的 `*AppService` 方法都必须有它；全局禁止类级注解。
9. `domain` 只依赖 JDK、kernel 和自己的 domain；禁止 JDBC、网络、文件、日志等 JDK 基础设施 API。
10. 不新增无法自动验证的“规范”。能写成 Enforcer / ArchUnit / 测试的就写成检查；不能机器的，只能明确写“建议”，不要写成硬约束。
11. 不要为新业务上下文往 `ArchitectureTest` 加 `order`、`inventory` 这类业务名单。规则是通用的，按包角色自动覆盖。

## 分层速查

- `kernel`：`DomainException`（最底层，无框架依赖）。
- `domain.order`：`Order` 聚合、`OrderId` / `CustomerId` / `Money` / `OrderStatus`、`OrderRepository`、`event/OrderPaid`、`event/OrderCancelled`。
- `domain.inventory`：`Stock`、`StockReservation`、`Sku` / `Quantity` / `OrderRef` / `ReservationStatus`、`StockRepository`、`StockReservationRepository`。
- `app.order`：`OrderAppService`（create / pay / cancel / get，事务边界，pay/cancel 发布事件）、Command/View DTO、`OrderNotFoundException`。
- `app.inventory`：`InventoryAppService`（reserve / confirm / release / getStock / getReservation）、`InventoryOrderEventListener`。
- `app.workflow.checkout`：`CheckoutAppService`（编排）、`InventoryGateway` 端口、`CheckoutCommand` / `CheckoutView` / `StockAvailability` / `ReservationSnapshot`。
- `infrastructure.order|inventory`：JDBC 仓储；`infrastructure.integration.checkout`：`InventoryGatewayAdapter`；`db/schema.sql`、`db/data.sql`。
- `adapter.checkout`：`CheckoutController`；`adapter.order`：`OrderController`（只读）；`adapter.common`：`ApiExceptionHandler`。
- `start`：`ArchetypeApplication`（根包唯一入口）、`application.yaml`、`ArchitectureTest`、`CheckoutFlowTest`。

## 加一个用例的固定套路

1. 先在 domain 里加不变量/行为/端口；2. 在 app 里加或改 `*AppService`（Command → View，`@Transactional` 只在这层的 public 方法）；3. infrastructure 实现端口；4. adapter 加入口与响应；5. 补同层测试；6. `./mvnw clean verify`。

跨上下文时先选模板：Gateway（同步调一个上下文，调用方定义端口）/ 编排（`app.workflow.<name>` 串用例）/ 领域事件（`domain.<ctx>.event` 发布事实）。包角色会强制这些边界；不要通过新增业务特判来绕开。

测试命名：`*Test`（Surefire 默认会跑；跨层集成测试也一样命名）。不要用 `*IT`，否则默认 `mvn test` 不跑它。

## 边界（不要擅自加）

没有 CQRS 框架、outbox、Kafka/事件总线、MapStruct、MyBatis、搜索 DSL、AOP 日志、Security。领域事件目前是进程内同步 `@EventListener`；要跨进程先确认，再补 integration event + outbox。

## 本地强制与远端限制

本地 `mvn clean verify` 只是开发反馈。要让它成为不可绕过的合入闸门，远端还要配置分支保护、required check（CI 的 verify）和 CODEOWNERS 保护 `ArchitectureTest`、模块 POM、CI 配置。仅在文档里写“必须遵守”不构成强制。
