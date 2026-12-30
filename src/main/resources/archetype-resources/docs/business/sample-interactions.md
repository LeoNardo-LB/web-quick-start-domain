# 示例业务交互模板（Order × Inventory）

> **本文件属于业务文档区，是模板自带的示例业务，不是架构/工程约束。** 生成真实项目后 MUST 替换或删除本文件内容。通用的跨上下文交互选型规则见 [interaction-patterns.md](../interaction-patterns.md)；包角色与强制规则见 [architecture.md](../architecture.md)；示例业务规则与代码路径见 [business-code-map.md](business-code-map.md)。

本文件保留示例业务如何用 Gateway + ACL、应用层编排、领域事件三种方式实现订单×库存交互，仅作为可运行样例；架构规则本身不依赖这些名称。

## 模板 A：Gateway（调用方定义的端口 + ACL）

入口：`GET /api/checkouts/availability?sku=SKU-1&quantity=2`。

```mermaid
sequenceDiagram
    participant C as CheckoutController
    participant CS as CheckoutAppService
    participant G as InventoryGateway (port)
    participant A as InventoryGatewayAdapter
    participant IS as InventoryAppService
    participant DB as SQLite

    C->>CS: availability(sku, quantity)
    CS->>G: checkAvailability(sku, quantity)
    Note over G: 接口在 app.workflow.checkout；实现由 Spring 注入
    G->>A: 实现 / 适配
    A->>IS: getStock(sku)
    IS->>DB: SELECT stock
    DB-->>IS: row
    IS-->>A: StockView（inventory 的语言）
    A-->>CS: StockAvailability（checkout 的语言）
    CS-->>C: 200 {sku, requested, available, enough}
```

代码路径：
- `app/workflow/checkout/InventoryGateway.java`：`checkAvailability`、`reserve`、`findReservation`——checkout 只声明它需要的三项能力。
- `infrastructure/integration/checkout/InventoryGatewayAdapter.java`：调用 `InventoryAppService`，把 `StockView` / `ReservationView` 映射成 `StockAvailability` / `ReservationSnapshot`。
- `app/workflow/checkout/CheckoutAppService.availability` 只依赖 Gateway 接口。

这层边界做什么：
- 对话由调用方（checkout）的术语表达，不把对方的整个 API 原样透传。
- 对方 DTO/领域对象不会进入 checkout 代码。
- 对方实现/模型变化时只改 adapter。

失败路径：未知 SKU 抛 `DomainException`（409）；非法 quantity 在适配器入口抛 `IllegalArgumentException`（400）。需要更细的状态码时在这里分异常。

不适合：需要在一个用例里串多个步骤并统一回滚——那是编排（模板 B）。

## 模板 B：Orchestration（应用层协调一个用例）

入口：`POST /api/checkouts`，body `{customerId, sku, quantity, amount, currency}`。

```mermaid
sequenceDiagram
    participant C as CheckoutController
    participant CS as CheckoutAppService
    participant OS as OrderAppService
    participant G as InventoryGateway
    participant IS as InventoryAppService
    participant DB as SQLite

    C->>CS: checkout(command)
    Note over CS: @Transactional 从这里开始
    CS->>OS: create(CreateOrderCommand)
    OS->>DB: INSERT orders (CREATED)
    CS->>G: reserve(orderId, sku, quantity)
    G->>IS: reserve(ReserveStockCommand)
    IS->>DB: stock.reserve + INSERT stock_reservation
    IS-->>G: ReservationView
    G-->>CS: ReservationSnapshot
    CS-->>C: 201 {order, reservation}
    Note over CS: 任意一步 DomainException → 整个事务回滚（无订单）
```

代码路径：
- `app/workflow/checkout/CheckoutAppService.checkout`：`@Transactional`，先 `OrderAppService.create`，再 `InventoryGateway.reserve`。
- `app/inventory/InventoryAppService.reserve`：`stock.reserve(quantity)` + 新建 RESERVED 的 StockReservation + 保存两个聚合。
- 同一个 SQLite 数据源 → 本地 ACID 事务；库存不足（`insufficientStockRollsBackTheWholeOrchestration`）时订单不会留下。

为什么不是 Saga：单进程、单数据源，不需要补偿事务。若未来库存变远程服务，再把这段升级成 Saga（编排式，补偿 release/cancel），并加 outbox。

不适合：只是查一次数据就不要请一个中心协调者；需要发布者不知道订阅者的场景用事件。

## 模板 C：Domain events / choreography

入口：`POST /api/checkouts/{orderId}/pay` 与 `/cancel`（`GET` 用于回读）。

```mermaid
sequenceDiagram
    participant C as CheckoutController
    participant CS as CheckoutAppService
    participant OS as OrderAppService
    participant EV as Spring ApplicationEvent
    participant L as InventoryOrderEventListener
    participant IS as InventoryAppService
    participant DB as SQLite

    C->>CS: pay(orderId)
    CS->>OS: pay(orderId)  [@Transactional]
    OS->>DB: order.pay + UPDATE orders
    OS->>EV: publishEvent(OrderPaid(orderId: String))
    EV->>L: @EventListener (sync, same transaction)
    L->>IS: confirm(orderId)
    IS->>DB: stock.confirm + reservation CONFIRMED
    OS-->>CS: OrderView(PAID)
    CS->>CS: inventoryGateway.findReservation(orderId)
    CS-->>C: 200 {order: PAID, reservation: CONFIRMED}
    Note over L,IS: confirm 抛异常 → 监听器异常向外传播 → 订单 pay 也一起回滚
```

代码路径：
- `domain/order/event/OrderPaid.java`、`OrderCancelled.java`：public record 事实契约，只带 String orderId。
- `app/order/OrderAppService.pay/cancel`：`order.pay()`/`cancel()` 保存后 `events.publishEvent(...)`。
- `app/inventory/InventoryOrderEventListener`：`@EventListener`，`OrderPaid` → `InventoryAppService.confirm`；`OrderCancelled` → `release`。
- `CheckoutAppService.pay/cancel`：**只调 OrderAppService**；之后从 Gateway 读 reservation 快照。它不直接调 inventory 的写方法。

要点：
- 订单模块不知道库存模块；库存只订阅一个事件契约。
- 发布者在同一线程、同一事务内触发监听器（Spring 默认同步）。监听器抛异常 → 事务回滚，订单不会留在 PAID（测试 `listenerFailureRollsBackOrderPayment`）。
- 没有 Kafka、没有 outbox、没有 async/after-commit。跨进程或 AFTER_COMMIT 需要 integration event + outbox（[microservices.io — Transactional outbox](https://microservices.io/patterns/data/transactional-outbox.html)）。

## 示例测试与约束覆盖

`start` 模块的 `ArchitectureTest` 使用**通用包角色**策略（不列业务名）：
- `domain.<ctx>` 彼此隔离，只能通过 `domain.<ctx>.event` 的 public record 事件契约；事件字段只放 String 等 JDK 类型。
- 普通 `app.<ctx>` 不依赖其他 app/domain 上下文；只有 `app.workflow.<name>` 能编排多个 app，且它不能 import domain。
- 非事务长流程用 `app.workflow.<name>.*Workflow`（示例 `CheckoutInspectionWorkflow`），每一步数据库状态走 `*AppService` 的短事务，外部 SDK 调用在事务外；SDK 只能出现在 `infrastructure.integration` 并写入 allowlist。
- `infrastructure.integration.<name>` 是唯一允许同步跨上下文调用的适配层，必须实现 app 端口；普通 `infrastructure.<ctx>` 只能碰自己的上下文。
- adapter 不能 import domain/infrastructure。
- 所有模块的 main class 精确导入；无 `allowEmptyShould`；模块图与 context 图无环。
- 新增 `payment` / `shipping` 等上下文会自动覆盖，不需要改规则中的业务名单。

`CheckoutFlowTest`（全链路，6 个）：
- `gatewayAvailabilityTranslatesStockIntoCheckoutView`
- `orchestrationCreatesOrderAndReservesStock`
- `insufficientStockRollsBackTheWholeOrchestration`
- `payPublishesOrderPaidAndListenerConfirmsReservation`
- `cancelPublishesOrderCancelledAndListenerReleasesReservation`
- `listenerFailureRollsBackOrderPayment`

单元测试：`StockTest` / `StockReservationTest`（domain）；`InventoryAppServiceTest`（库存用例）；`OrderAppServiceTest`（事件只在该发时发）；`CheckoutAppServiceTest`（编排顺序/事件/availability）；`MyBatisInventoryRepositoryTest`（MyBatis + SQLite）；`CheckoutControllerTest`（HTTP 状态与 JSON）。

## 参考

- [Martin Fowler — Gateway (PoEAA)](https://martinfowler.com/eaaCatalog/gateway.html)
- [Martin Fowler — Bounded Context](https://martinfowler.com/bliki/BoundedContext.html)
- [DDD Crew — Context Mapping](https://github.com/ddd-crew/context-mapping)
- [Microsoft — Domain events: design and implementation](https://learn.microsoft.com/en-us/dotnet/architecture/microservices/microservice-ddd-cqrs-patterns/domain-events-design-implementation)
- [Microsoft — Anti-corruption layer pattern](https://learn.microsoft.com/en-us/azure/architecture/patterns/anti-corruption-layer)
- [microservices.io — Saga](https://microservices.io/patterns/data/saga.html)
- [microservices.io — Domain event](https://microservices.io/patterns/data/domain-event.html)
- [microservices.io — Transactional outbox](https://microservices.io/patterns/data/transactional-outbox.html)
- [Spring Modulith — Working with Application Events](https://docs.spring.io/spring-modulith/reference/events.html)