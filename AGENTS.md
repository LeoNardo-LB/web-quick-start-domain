# AGENTS.md

这个仓库是 DDD-lite 的 Java 25 + Spring Boot 4.2 多模块脚手架。动手前先读 [docs/architecture.md](docs/architecture.md)；跨上下文交互先读 [docs/interaction-patterns.md](docs/interaction-patterns.md)。

## 硬规矩

1. 改完运行 `./mvnw -q verify`（Windows：`.\mvnw.cmd -q verify`）。必须绿；失败就改代码，**不要**改测试、删规则、加 `allowEmptyShould(true)` 或跳过 Enforcer。
2. 不用 Lombok（`@Data`、`@Slf4j` 等都禁止）。值对象、DTO 用 Java `record`；实体用显式 getter/行为方法。
3. `domain` 只允许 JDK 和 `domain` 自己的东西；`domain.order` 与 `domain.inventory` 互不依赖。
4. 跨上下文只允许三种方式：**调用方定义的 Gateway 端口**、**app 层编排**、**领域事件**。不 import 别人的 domain 对象、不直接点别人的 Repository、不共享数据库外键。
5. `app.order` 不依赖 `app.inventory` / `domain.inventory`；`app.inventory` 只依赖 `domain.order.event` 的事件契约；`app.checkout` 不直接依赖 `app.inventory`（只走自己的 `InventoryGateway`）；`app.order` / `app.inventory` 不依赖 `app.checkout`。
6. `app` 不 import `infrastructure`；`adapter` 不 import `infrastructure`；`adapter` 只调 `app` 的 AppService。infrastructure 可以依赖 app，仅用于实现调用方端口（如 `InventoryGatewayAdapter`）。
7. `@Transactional` 只加在 `app` 的 public 用例方法上；domain 里不写事务、不发日志。
8. 加业务逻辑先想领域：不变量放聚合/值对象；端口接口放 `domain` 或调用方的 app；实现放 `infrastructure`；不要在 Controller 或 Repository 里写规则。
9. 不新增无法自动验证的“规范”；要么写成 Enforcer/ArchUnit/测试，要么只写“建议”。

## 分层速查

- `domain.order`：`Order` 聚合、`OrderId` / `CustomerId` / `Money` / `OrderStatus`、`OrderRepository`、`event/OrderPaid`、`event/OrderCancelled`。
- `domain.inventory`：`Stock`、`StockReservation`、`Sku` / `Quantity` / `OrderRef` / `ReservationStatus`、`StockRepository`、`StockReservationRepository`。
- `app.order`：`OrderAppService`（create / pay / cancel / get，事务边界，pay/cancel 发布事件）、Command/View DTO、`OrderNotFoundException`。
- `app.inventory`：`InventoryAppService`（reserve / confirm / release / getStock / getReservation）、`InventoryOrderEventListener`。
- `app.checkout`：`CheckoutAppService`（编排）、`InventoryGateway` 端口、`CheckoutCommand` / `CheckoutView` / `StockAvailability` / `ReservationSnapshot`。
- `infrastructure`：`JdbcOrderRepository`、`JdbcStockRepository`、`JdbcStockReservationRepository`、`InventoryGatewayAdapter`、`db/schema.sql`、`db/data.sql`。
- `adapter`：`adapter.checkout.CheckoutController`、`adapter.order.OrderController`（只读）、`adapter.common.ApiExceptionHandler`。
- `start`：`ArchetypeApplication`、`application.yaml`、架构测试与端到端测试。

## 加一个用例的固定套路

1. domain 里加行为或端口；2. app 里加 AppService 用例（Command → View，`@Transactional` 在这里）；
3. infrastructure 实现端口；4. adapter 加入口与响应；5. 补同层测试；6. `./mvnw -q verify`。

跨上下文时先选模板：Gateway（同步调一个模块）/ 编排（一个用例串多个模块）/ 领域事件（事实已发生时通知别人）。新加的跨上下文依赖要同时更新 `ArchitectureTest` 的上下文规则。

测试命名：`*Test`（Surefire 默认会跑；跨层集成测试也一样命名）。不要用 `*IT`，否则默认 `mvn test` 不跑它。

## 边界（不要擅自加）

没有 CQRS 框架、outbox、Kafka/事件总线、MapStruct、MyBatis、搜索 DSL、AOP 日志、Security。领域事件目前是进程内同步 `@EventListener`；要跨进程先确认，再补 integration event + outbox。
