# 跨上下文交互：调研结论与三个可运行模板

配合 [architecture.md](architecture.md) 阅读。本仓库用同一个 Order × Inventory 故事，给出 Gateway、编排、领域事件三个最小模板。

## 1. 先回答：DDD 模块之间到底有几种交互

你说的 Gateway、编排、领域消息都成立，但它们不是同一层概念：

| 方式 | 谁控制流程 | 本质 | 适用场景 |
|---|---|---|---|
| **Gateway / caller-owned Port + ACL** | 调用方 | 同步请求/响应；调用方定义自己想要的接口，infrastructure 实现并翻译对方模型 | 只需要一个同步能力/数据；想隔离对方模型 |
| **Orchestration / 应用层编排 / Process Manager** | 中心协调者 | 一个 AppService 按固定顺序调用多个上下文，决定事务与回滚 | 一个用例跨多个上下文，需要顺序和一致结果 |
| **Domain events / choreography** | 发布者（订阅者被动） | 状态变化后发布事实，订阅者自行反应；发布者不知道订阅者 | 后续副作用、多个消费者、异步/最终一致 |
| Shared Kernel | 双向协商 | 共享一小块极稳定模型/代码 | 极小、极稳定、强耦合部分；不建议当默认 |

更准确地说：**Gateway 是“怎么调”，编排和领域事件是“谁控制流程”**；三者可以组合（本仓库的编排就调用了 Gateway）。

### 1.1 不要和 Context Mapping 关系(pattern)混淆

DDD Crew 总结的 9 个 context map pattern（Partnership、Shared Kernel、Customer/Supplier、Conformist、Anticorruption Layer、Open Host Service、Published Language、Separate Ways、Big Ball of Mud）描述的是团队/模型边界和治理关系，不是每次调用的代码写法。

本仓库实际用到的关系词：
- **Anticorruption Layer**：`InventoryGatewayAdapter` 把 Inventory 的 StockView/ReservationView 翻译成 checkout 的 StockAvailability/ReservationSnapshot。
- **Open Host Service + Published Language**：inventory 的 `InventoryAppService` 是对外公开的入口；`OrderPaid`/`OrderCancelled` 是公开事件契约，载荷只用 String orderId，不带领域对象。
- 不写模板：Shared Kernel / Conformist / Partnership / Customer/Supplier / Separate Ways——它们是关系选择，不是运行时机制。

### 1.2 常见的误导

- **Domain event 不等于 integration event**：前者进程内通知（本仓库用 Spring `@EventListener`）；后者跨上下文/进程、提交后可靠送达，需要 outbox/消息基础设施。[Microsoft 的区分](https://learn.microsoft.com/en-us/dotnet/architecture/microservices/microservice-ddd-cqrs-patterns/domain-events-design-implementation) 把两者分开。
- 跨服务 Saga 的编排 ≠ 单体本地事务：同一数据源时 `@Transactional` 就够；跨服务才需要补偿事务。
- 直接 import 别的上下文的 domain service / Repository、直接读写别人的表、跨上下文外键，都是反模式，不是“第四种方式”。

### 1.3 选型速查

| 你的问题 | 选哪种 |
|---|---|
| 只缺一个同步能力/数据，想隔离对方模型 | Gateway + ACL |
| 一个用例要按顺序协调多个上下文，并统一回滚 | 编排（本地事务）；跨服务才 Saga |
| 已经发生的事实要让不定多个订阅者反应，发布者不应知道他们 | Domain events（进程内）；跨进程用 integration event + outbox |
| 有一个极小极稳定的共享模型 | Shared Kernel；慎用 |

## 2. 模板 A：Gateway（调用方定义的端口 + ACL）

入口：`GET /api/checkouts/availability?sku=SKU-1&quantity=2`。

```mermaid
sequenceDiagram
    participant C as CheckoutController
    participant CS as CheckoutAppService
    participant G as InventoryGateway (port)
    participant A as InventoryGatewayAdapter
    participant IS as InventoryAppService
    participant DB as H2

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

## 3. 模板 B：Orchestration（应用层协调一个用例）

入口：`POST /api/checkouts`，body `{customerId, sku, quantity, amount, currency}`。

```mermaid
sequenceDiagram
    participant C as CheckoutController
    participant CS as CheckoutAppService
    participant OS as OrderAppService
    participant G as InventoryGateway
    participant IS as InventoryAppService
    participant DB as H2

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
- 同一个 H2 数据源 → 本地 ACID 事务；库存不足（`insufficientStockRollsBackTheWholeOrchestration`）时订单不会留下。

为什么不是 Saga：单进程、单数据源，不需要补偿事务。若未来库存变远程服务，再把这段升级成 Saga（编排式，补偿 release/cancel），并加 outbox。

不适合：只是查一次数据就不要请一个中心协调者；需要发布者不知道订阅者的场景用事件。

## 4. 模板 C：Domain events / choreography

入口：`POST /api/checkouts/{orderId}/pay` 与 `/cancel`（`GET` 用于回读）。

```mermaid
sequenceDiagram
    participant C as CheckoutController
    participant CS as CheckoutAppService
    participant OS as OrderAppService
    participant EV as Spring ApplicationEvent
    participant L as InventoryOrderEventListener
    participant IS as InventoryAppService
    participant DB as H2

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

## 5. 约束与测试（怎么知道模板没退化成乱调）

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

单元测试：`StockTest` / `StockReservationTest`（domain）；`InventoryAppServiceTest`（库存用例）；`OrderAppServiceTest`（事件只在该发时发）；`CheckoutAppServiceTest`（编排顺序/事件/availability）；`MyBatisInventoryRepositoryTest`（MyBatis + H2）；`CheckoutControllerTest`（HTTP 状态与 JSON）。

## 6. 参考

- [Martin Fowler — Gateway (PoEAA)](https://martinfowler.com/eaaCatalog/gateway.html)
- [Martin Fowler — Bounded Context](https://martinfowler.com/bliki/BoundedContext.html)
- [DDD Crew — Context Mapping](https://github.com/ddd-crew/context-mapping)
- [Microsoft — Domain events: design and implementation](https://learn.microsoft.com/en-us/dotnet/architecture/microservices/microservice-ddd-cqrs-patterns/domain-events-design-implementation)
- [Microsoft — Anti-corruption layer pattern](https://learn.microsoft.com/en-us/azure/architecture/patterns/anti-corruption-layer)
- [microservices.io — Saga](https://microservices.io/patterns/data/saga.html)
- [microservices.io — Domain event](https://microservices.io/patterns/data/domain-event.html)
- [microservices.io — Transactional outbox](https://microservices.io/patterns/data/transactional-outbox.html)
- [Spring Modulith — Working with Application Events](https://docs.spring.io/spring-modulith/reference/events.html)