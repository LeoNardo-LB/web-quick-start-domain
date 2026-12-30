# 业务与代码映射（Order × Inventory 示例）

> **本文件属于业务文档区，是模板自带的示例业务，不是架构/工程约束。** 生成真实项目后 MUST 替换或删除本文件内容。架构约束见 [architecture.md](../architecture.md)、[coding-guide.md](../coding-guide.md)、[change-playbooks.md](../change-playbooks.md)、[interaction-patterns.md](../interaction-patterns.md)；示例业务交互模板见 [sample-interactions.md](sample-interactions.md)。

> 这份文档回答“业务在代码里到底落在哪、改一条规则会波及什么”。**MUST 在修改业务规则、用例、领域模型、API 或表之前阅读对应章节；任何业务变化 MUST 在同一次改动同步本文档。** 任务步骤见 [change-playbooks.md](../change-playbooks.md)，代码写法见 [coding-guide.md](../coding-guide.md)。

`DocumentationTest` 会检查本文档的覆盖：每个 `domain.<ctx>` 有 `## 上下文：<ctx>`；每个 `app.workflow.<name>` 有 `## 工作流：<name>`；`domain` 下每个顶层类型名、每个 `*AppService` 与 `*Workflow` 类名都出现在本文档。新增类型而不同步本文档会让构建失败。

## 业务全貌

这是一个**教学型订单/库存示例**：客户查询某 SKU 的可预占数量；下单时创建订单并在同一本地事务里预占库存；支付时订单发布 `OrderPaid`，库存上下文订阅并确认预占（扣减 on-hand）；取消时发布 `OrderCancelled`，库存释放预占。没有价格目录、支付网关、鉴权、超时释放或跨服务补偿。

业务流程（文字版）：

1. 下单 `POST /api/checkouts` → 创建 `CREATED` 订单 + 库存 `RESERVED` 预占；任一步失败整笔回滚。
2. 支付 `POST /api/checkouts/{id}/pay` → 订单变 `PAID`，发布事件 → 库存确认预占，`reserved` 减少、`on_hand` 减少。
3. 取消 `POST /api/checkouts/{id}/cancel` → 订单变 `CANCELLED`，发布事件 → 库存释放预占，`reserved` 减少、`on_hand` 不变。
4. 读：`GET /api/checkouts/{id}`（订单 + 预占快照）、`GET /api/orders/{id}`、`GET /api/checkouts/availability`。

## 示例 API 与快速体验

默认启动后是 `http://localhost:8080`、本地 SQLite 文件库 `./data/<artifactId>.db`（WAL，连接池 4），启动时 seed `SKU-1` 库存 10 件（运行时配置见 [architecture.md](../architecture.md)）。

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

## 术语表（各上下文自己的语言）

| 术语 | 含义 | 代码载体 |
|---|---|---|
| Order | 客户购买意图的聚合，有状态机与总金额 | `domain.order.Order` |
| OrderId / CustomerId | 订单/客户标识；订单使用 UUID | `OrderId`、`CustomerId` |
| Money | 金额与币种值对象；金额必须为正（下单时）且最多两位小数 | `Money` |
| OrderStatus | 订单状态：CREATED / PAID / CANCELLED | `OrderStatus` |
| Stock | 某 SKU 的库存聚合：共有多少、已预占多少 | `domain.inventory.Stock` |
| StockReservation | 一个订单对一个 SKU 的预占记录 | `StockReservation` |
| Sku / Quantity | SKU 值对象 / 正整数数量 | `Sku`、`Quantity` |
| OrderRef | 库存上下文自己的订单引用（不是订单上下文的 `OrderId`） | `OrderRef` |
| ReservationStatus | 预占状态：RESERVED / CONFIRMED / RELEASED | `ReservationStatus` |
| 可用量 | `onHand - reserved`，即还能预占的数量 | `Stock.available()` |

## 上下文：order

**职责**：拥有订单状态机、订单金额规则和订单事件契约；不关心库存是否存在、怎么扣减。

**模型与不变量**

- 聚合根 `Order`：由 `Order.place` 创建为 `CREATED`；`pay()` 只能从 `CREATED` 到 `PAID`；`cancel()` 只能从 `CREATED` 到 `CANCELLED`；其它迁移抛 `DomainException`。
- 值对象：`OrderId`（UUID 格式，非法输入抛 `IllegalArgumentException`）、`CustomerId`（非空、trim、≤64）、`Money`（非负、最多两位小数、币种三位大写）、`OrderStatus` 枚举。
- 金额必须为正的规则在 `Order.place`（`Money` 自身允许 0，见 `MoneyTest`）。

**代码地图**

| 文件 | 责任 |
|---|---|
| `domain/order/Order.java` | 聚合、状态迁移、正金额校验 |
| `domain/order/OrderId.java`、`CustomerId.java`、`Money.java`、`OrderStatus.java` | 值对象与状态枚举 |
| `domain/order/OrderRepository.java` | 仓储端口：`findById`、`save`；实现是 `MyBatisOrderRepository` |
| `domain/order/event/OrderPaid.java`、`OrderCancelled.java` | 已发生事实，字段只有 `String orderId` |
| `app/order/OrderAppService.java` | 用例：`create`、`pay`、`cancel`、`get`；`pay`/`cancel` 保存后发布事件 |
| `app/order/CreateOrderCommand.java`、`OrderView.java`、`OrderNotFoundException.java` | Command/View/404 异常 |
| `infrastructure/order/MyBatisOrderRepository.java`、`OrderMapper.java`、`OrderRow.java` | MyBatis 适配 |
| `infrastructure/src/main/resources/mapper/OrderMapper.xml` | `selectById` / update-then-insert SQL |
| `adapter/order/OrderController.java` | 只读 `GET /api/orders/{id}` |
| 测试：`OrderTest`、`MoneyTest`、`OrderAppServiceTest`、`MyBatisOrderRepositoryTest`、`OrderControllerTest`、`CheckoutFlowTest` 相关用例 | 行为/流程/映射/HTTP 证据 |

**改变这里会波及**：`Order` 状态/金额规则 → `OrderAppService` 用例与测试 → `CheckoutAppService.pay/cancel` 的返回值与快照 → 监听器确认/释放 → `CheckoutFlowTest`；`OrderPaid`/`OrderCancelled` 字段变更属于契约变更 → 同步 `InventoryOrderEventListener` 与其测试；`OrderView`/HTTP 响应字段变更 → `adapter/order` 与 `adapter/checkout` 的 DTO/测试。

## 上下文：inventory

**职责**：拥有库存数量不变量、预占生命周期和库存事件消费；不决定订单能否创建、是否可支付。

**模型与不变量**

- 聚合根 `Stock`：`onHand` 现有量、`reserved` 已预占量，始终 `reserved <= onHand`；`reserve(quantity)` 要求可用量足够；`confirm(quantity)` 要求不超过已预占，并把数量从 `reserved` 和 `onHand` 同时扣掉；`release(quantity)` 只减少 `reserved`。
- 聚合根 `StockReservation`：一个订单对一个 SKU 一条预占；`confirm()`/`release()` 只能从 `RESERVED` 迁移，各只能发生一次。
- 值对象：`Sku`（非空、trim、≤64）、`Quantity`（>0）、`OrderRef`（非空、trim、≤64；库存自己的订单引用）、`ReservationStatus`。
- 应用服务拒绝同一订单重复预占；未知 SKU/未知预占抛 `DomainException`。

**代码地图**

| 文件 | 责任 |
|---|---|
| `domain/inventory/Stock.java` | `reserve` / `confirm` / `release` 与数量不变量 |
| `domain/inventory/StockReservation.java` | 预占状态迁移 |
| `domain/inventory/Sku.java`、`Quantity.java`、`OrderRef.java`、`ReservationStatus.java` | 值对象/枚举 |
| `domain/inventory/StockRepository.java`、`StockReservationRepository.java` | 仓储端口（实现见 `MyBatisStockRepository`、`MyBatisStockReservationRepository`） |
| `app/inventory/InventoryAppService.java` | `reserve` / `confirm` / `release` / `getReservation` / `getStock` 用例 |
| `app/inventory/InventoryOrderEventListener.java` | 订阅 `OrderPaid` / `OrderCancelled`，分别调用 `confirm` / `release` |
| `app/inventory/ReserveStockCommand.java`、`ReservationView.java`、`StockView.java` | Command/View |
| `infrastructure/inventory/MyBatisStockRepository.java`、`MyBatisStockReservationRepository.java` + `StockMapper` / `StockReservationMapper` + Row | MyBatis 适配 |
| `infrastructure/src/main/resources/mapper/StockMapper.xml`、`StockReservationMapper.xml` | 库存 SQL |
| `app/workflow/checkout/InventoryGateway.java`、`infrastructure/integration/checkout/InventoryGatewayAdapter.java` | checkout 调 inventory 的端口与 ACL |
| 测试：`StockTest`、`StockReservationTest`、`InventoryAppServiceTest`、`MyBatisInventoryRepositoryTest`、`CheckoutFlowTest` 相关用例 | 行为/流程/映射证据 |

**改变这里会波及**：数量规则 → `InventoryAppService` 与事件监听器/回滚行为 → `CheckoutFlowTest`；`ReservationView`/`StockView` 字段 → `InventoryGatewayAdapter` 的翻译与 `CheckoutAppService` 返回的快照 → `adapter/checkout` 响应与测试；表结构/状态枚举 → `schema.sql`、`table-owners.properties`、Mapper XML/Row 与 `MyBatis*Test`、`SchemaOwnershipTest`。

## 工作流：checkout

`app.workflow.checkout` 是**唯一**能组合多个 app 的包；它不 import domain，只依赖 app 的 View/Command、AppService 和 app 端口。

| 类型 | 作用 | 事务 |
|---|---|---|
| `CheckoutAppService` | 短事务用例：`checkout`（创建订单 + 预占库存）、`pay` / `cancel`（调订单并读库存快照）、`availability`（读） | 每个 public 方法 `@Transactional`；同一数据源下订单/库存步骤共享本地事务 |
| `CheckoutInspectionWorkflow` | 非事务长流程示例：`get(orderId)` 先读订单，再通过 Gateway 读预占快照 | 无 `@Transactional`；每步由被调 AppService 自己的短事务完成 |
| `InventoryGateway` | checkout 自己的同步能力端口（查可用量/预占/读预占） | 由 integration 适配器实现 |
| `CheckoutCommand`、`CheckoutView`、`StockAvailability`、`ReservationSnapshot` | 编排层 Command/View | — |

- 交易语义：`checkout` 中 `OrderAppService.create` 与 `InventoryGateway.reserve` 在同一本地事务；库存不足抛 `DomainException` → 订单插入回滚（`CheckoutFlowTest#insufficientStockRollsBackTheWholeOrchestration`）。
- `pay`/`cancel` 只直接调 `OrderAppService`，库存变更由领域事件触发；随后只读预占快照。监听器失败会使订单支付一起回滚（`CheckoutFlowTest#listenerFailureRollsBackOrderPayment`）。
- 注意：事务通过 Spring 代理生效，`CheckoutAppService` 的方法必须从 Controller 等外部调用；类内自调用不会开新事务。

## 跨上下文契约

| 契约 | 生产者 | 消费者 | 约束 |
|---|---|---|---|
| `OrderPaid(String orderId)` | `OrderAppService.pay`（保存后） | `InventoryOrderEventListener.on` → `InventoryAppService.confirm` | 同步、同事务；监听器异常回滚支付；仅 String 字段 |
| `OrderCancelled(String orderId)` | `OrderAppService.cancel`（保存后） | `InventoryOrderEventListener.on` → `InventoryAppService.release` | 同上 |
| `InventoryGateway.checkAvailability` / `reserve` / `findReservation` | checkout app 定义端口 | `InventoryGatewayAdapter` 实现、调 `InventoryAppService` | 同步调用；返回 checkout 自己的 DTO；不暴露 inventory 模型/domain |

**选型边界**：只需要同步能力/数据 → Gateway + ACL；一个用例跨上下文且需要统一本地事务 → workflow 里的 `*AppService`；已经发生的事实由多方响应 → 领域事件（进程内同步）。不要直接 import 其他上下文、跨上下文共享表或加跨上下文外键。新交互先看 [interaction-patterns.md](../interaction-patterns.md)。

## 用例 → 代码路径

| 入口 | adapter | 业务编排 | domain 行为 / 端口 | 持久化 / 事件 | 主要测试 |
|---|---|---|---|---|---|
| `GET /api/checkouts/availability?sku=&quantity=` | `CheckoutController.availability` | `CheckoutAppService.availability` → `InventoryGateway.checkAvailability` → `InventoryGatewayAdapter` → `InventoryAppService.getStock` | `Stock.available` 由 `StockView` 暴露；`quantity <= 0` 在适配器抛 `IllegalArgumentException` | `StockRepository.findById` → `StockMapper.xml`；不写库 | `CheckoutControllerTest#availabilityReturnsGatewayTranslation`、`CheckoutAppServiceTest#availabilityDelegatesToGateway`、`CheckoutFlowTest#gatewayAvailabilityTranslatesStockIntoCheckoutView` |
| `POST /api/checkouts` | `CheckoutController.checkout` | `CheckoutAppService.checkout`（事务）→ `OrderAppService.create` → `InventoryGateway.reserve` | `Order.place`、`Stock.reserve`、`StockReservation.reserve`；库存不足抛 `DomainException` | `OrderRepository.save`、`StockRepository.save`、`StockReservationRepository.save`；失败整笔回滚 | `CheckoutControllerTest#createsCheckoutAndReturnsOrderWithReservation`、`CheckoutAppServiceTest#checkoutCreatesOrderThenReservesStock`、`CheckoutFlowTest#orchestrationCreatesOrderAndReservesStock` / `insufficientStockRollsBackTheWholeOrchestration` |
| `GET /api/checkouts/{orderId}` | `CheckoutController.get` | `CheckoutInspectionWorkflow.get`（无事务）→ `OrderAppService.get` → `InventoryGateway.findReservation` | 只读；`OrderId.parse` 非法 → 400；订单不存在 → 404 | `OrderRepository.findById`、`StockReservationRepository.findByOrderRef` | `CheckoutControllerTest#returns404ForMissingCheckout` / `returns400ForMalformedOrderId`、`CheckoutAppServiceTest#inspectionWorkflowReadsOrderAndReservationWithoutPublishing` |
| `POST /api/checkouts/{orderId}/pay` | `CheckoutController.pay` | `CheckoutAppService.pay`（事务）→ `OrderAppService.pay` → `OrderPaid` → `InventoryOrderEventListener` → `InventoryAppService.confirm` | `Order.pay`、`Stock.confirm`、`StockReservation.confirm`；重复支付/无预占 → `DomainException` | 更新 `orders.status`、`stock.on_hand/reserved`、`stock_reservation.status`；事件在同事务发布 | `CheckoutFlowTest#payPublishesOrderPaidAndListenerConfirmsReservation`、`listenerFailureRollsBackOrderPayment`、`CheckoutControllerTest#paysOrderAndRejectsSecondPayment`、`OrderAppServiceTest#paysOrderAndPublishesOrderPaid`、`InventoryAppServiceTest#confirmTakesStockFromOnHand` |
| `POST /api/checkouts/{orderId}/cancel` | `CheckoutController.cancel` | `CheckoutAppService.cancel`（事务）→ `OrderAppService.cancel` → `OrderCancelled` → 监听器 → `InventoryAppService.release` | `Order.cancel`、`Stock.release`、`StockReservation.release` | 更新订单与预占状态；on_hand 不变 | `CheckoutFlowTest#cancelPublishesOrderCancelledAndListenerReleasesReservation`、`OrderAppServiceTest#cancelsOrderAndPublishesOrderCancelled`、`InventoryAppServiceTest#releaseReturnsReservedStock` |
| `GET /api/orders/{id}` | `OrderController.get` | `OrderAppService.get`（只读事务） | `OrderId.parse`；不存在 → `OrderNotFoundException` | `OrderRepository.findById` → `OrderMapper.xml` | `OrderControllerTest#getsOrderById` / `returns404ForMissingOrder` / `returns400ForMalformedOrderId` |

## 数据表与归属

| 表 | 归属上下文 | 写入口 | 关键约束 |
|---|---|---|---|
| `orders` | order | `MyBatisOrderRepository.save`（经 `OrderAppService`） | `amount > 0`；`status IN (CREATED, PAID, CANCELLED)`；无跨上下文外键 |
| `stock` | inventory | `MyBatisStockRepository.save` | `on_hand >= 0`、`reserved >= 0`、`reserved <= on_hand` |
| `stock_reservation` | inventory | `MyBatisStockReservationRepository.save` | 同上下文外键 `sku -> stock(sku)`；`status IN (RESERVED, CONFIRMED, RELEASED)`；无指向 `orders` 的外键 |

表归属清单在 `infrastructure/src/main/resources/db/table-owners.properties`；`SchemaOwnershipTest` 在 SQLite 内存库上验证表归属和已导入外键。所有表 MUST 登记（引擎生成的影子表也要登记）；同上下文外键允许，跨上下文外键失败。运行期与测试都用 SQLite，`data.sql` seed `SKU-1` 库存 10 件（`INSERT OR IGNORE`，重启不重复）。

## 业务规则索引

| 规则 | 规则内容 | 代码兜底 | 主要测试 |
|---|---|---|---|
| BR-01 金额 | 订单总金额必须为正；`Money` 拒绝负数、超过两位小数、非法币种 | `Order.place`、`Money` 紧凑构造器 | `MoneyTest`、`OrderTest#rejectsZeroTotalAndBlankCustomer` / `placeRequiresCustomerAndTotal` |
| BR-02 标识 | OrderId 必须是合法 UUID（非法输入 400）；CustomerId/Sku/OrderRef 非空、trim 且 ≤64；Quantity > 0 | `OrderId.parse`、`CustomerId`、`Sku`、`OrderRef`、`Quantity` 构造器 | `OrderTest` 边界用例、`StockReservationTest#identifiersAndQuantityAreValidated` / `identifierBoundariesAreEnforced` |
| BR-03 订单状态机 | 只有 CREATED 可支付/取消；支付后 PAID、取消后 CANCELLED；非法迁移抛 `DomainException` | `Order.pay` / `Order.cancel` | `OrderTest#payMovesCreatedOrderToPaid` / `cancelMovesCreatedOrderToCancelled` / `rejectsIllegalTransitions`、`CheckoutControllerTest#paysOrderAndRejectsSecondPayment` |
| BR-04 库存数量 | `reserved <= on_hand`；预占不能超过可用量；确认消耗 on_hand；释放只减 reserved；非法确认/释放失败 | `Stock` 方法 | `StockTest#reserveThenConfirmMovesOnHand` / `releaseReturnsReservedQuantity` / `rejectsOverReservationAndInvalidOperations` / `rejectsInvalidRestoredState` / `reserveAndConfirmAcceptExactBoundaries` |
| BR-05 预占生命周期 | 每个订单每个 SKU 只能有一条 RESERVED 预占；同一订单重复预占失败；确认/释放各只能一次 | `StockReservation.confirm/release`、`InventoryAppService.reserve/confirm/release` | `StockReservationTest`、`InventoryAppServiceTest#rejectsASecondReservationForTheSameOrder` / `unknownOrderCannotBeConfirmed` |
| BR-06 下单原子性 | 创建订单与预占库存在同一本地事务；库存不足或任何 `DomainException` 使整笔回滚 | `CheckoutAppService.checkout` 的 `@Transactional` + Spring 代理 | `CheckoutFlowTest#orchestrationCreatesOrderAndReservesStock` / `insufficientStockRollsBackTheWholeOrchestration`、`CheckoutAppServiceTest#checkoutCreatesOrderThenReservesStock` |
| BR-07 事件编排 | 只有订单成功保存后才发布对应事件；库存 listener 同步确认/释放；listener 失败使订单支付回滚；创建/读取不发布事件 | `OrderAppService.pay/cancel`、`InventoryOrderEventListener` | `OrderAppServiceTest#createsOrderAndPersistsItWithoutPublishingAnEvent` / `paysOrderAndPublishesOrderPaid`、`CheckoutFlowTest#listenerFailureRollsBackOrderPayment` |
| BR-08 HTTP 映射 | 非法参数/ID → 400；资源不存在 → 404；`DomainException` → 409；响应为 RFC 7807 | `ApiExceptionHandler`、`OrderNotFoundException` | `CheckoutControllerTest`、`OrderControllerTest`（400/404/409 用例） |

## 示例测试

| 层 | 测试与职责 |
|---|---|
| kernel | `DomainExceptionTest` |
| domain | `OrderTest`、`MoneyTest`、`StockTest`、`StockReservationTest`（不变量与状态迁移） |
| app | `OrderAppServiceTest`、`InventoryAppServiceTest`、`CheckoutAppServiceTest`（fake 仓储/事件） |
| infrastructure | `MyBatisOrderRepositoryTest`、`MyBatisInventoryRepositoryTest`（真实 XML/SQLite，`db/test-reset.sql` 清表）、`SchemaOwnershipTest`（SQLite 表归属/外键） |
| adapter | `OrderControllerTest`、`CheckoutControllerTest`（MockMvc 状态码/JSON） |
| start | `CheckoutFlowTest`（全链路，`test` profile 的 SQLite 临时库）、`ArchitectureTest`（19 条结构规则）、`DocumentationTest`（文档、分类分离与注释） |

测试数量随业务代码演进，**以每次 `verify` 输出和 `<module>/target/surefire-reports` 为准，不要在本文档维护会过期的数字**。`mvn verify` 之前先 `clean`，避免删除/移动源文件后的历史 class 留在 `target/classes`。

## 修改前的阅读路线

- 改一条订单/库存规则：本文档对应“上下文” + “业务规则索引” + [coding-guide.md](../coding-guide.md) 的 domain 章节 → 按 [change-playbooks.md](../change-playbooks.md) 的 P1。
- 加一个新用例：本文档“用例 → 代码路径” + [coding-guide.md](../coding-guide.md) 的 app/adapter 章节 → P2。
- 加一个上下文/跨上下文调用/事件：本文档“跨上下文契约” + [interaction-patterns.md](../interaction-patterns.md) → P3/P4/P6。
- 改表或映射：本文档“数据表与归属” + [coding-guide.md](../coding-guide.md) 的 infrastructure 章节 → P5。

## 已知边界（不要误写成已有能力）

- 当前是单进程、单个本地 SQLite 文件库（运行时与测试同一个方言）；数据保存在 `./data/<artifactId>.db`，跨重启保留，删库即重置。
- 没有 Flyway/Liquibase 迁移；`schema.sql` 是全量 `CREATE TABLE IF NOT EXISTS` 脚本，seed 用 `INSERT OR IGNORE`；结构变更需手工处理已有库。
- 没有价格目录、支付渠道、鉴权、分页、超时释放、并发写锁/版本号；一个订单只对应一个 SKU 的一条预占。`MyBatis*Repository.save` 是 update-then-insert，并发行为未保证。
- 领域事件是进程内同步 `@EventListener`，与发布者同一事务；不是跨进程 integration event，没有 outbox/重试/补偿。
- 自适应/外部 AI 调用尚未接入；SDK 白名单只定义了边界机制。