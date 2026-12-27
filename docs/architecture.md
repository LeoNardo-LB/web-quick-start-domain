# 架构与可执行规则

## 上下文

| 上下文 | 拥有 | 说明 |
|---|---|---|
| `order` | `Order` 聚合、`OrderRepository`、`OrderPaid`/`OrderCancelled` 事件 | 订单生命周期；不知道 inventory |
| `inventory` | `Stock`、`StockReservation`、`StockRepository`、`StockReservationRepository` | 库存数量与预占状态机；不依赖 order 领域类型 |
| `checkout` | 仅 app 层的 `CheckoutAppService` + `InventoryGateway` 端口 + adapter | 用例协调者，没有自己的领域模型 |

`domain.order`、`domain.inventory` 是边界上下文；`checkout` 是应用层编排单元。上下文间只传 ID / 基本类型 / 各自版本的 DTO，不共享领域对象；没有跨上下文外键。

## 依赖方向

```mermaid
flowchart TB
    ADAPTER["adapter<br/>checkout · order(只读) REST"] --> APP["app<br/>checkout · order · inventory"]
    APP --> DOMAIN["domain<br/>order · inventory · ports"]
    INFRA["infrastructure<br/>JDBC repos · InventoryGatewayAdapter"] --> DOMAIN
    INFRA --> APP
    START["start<br/>Spring Boot 装配"] --> ADAPTER
    START --> INFRA
```

Maven 依赖：`adapter → app → domain`、`infrastructure → domain`、`infrastructure → app`（只为实现调用方端口，如 `InventoryGatewayAdapter`）、`start → adapter + infrastructure`。
没有 `app → infrastructure`，没有 `adapter → infrastructure`，也没有 `domain → 其他上下文`。

### 各层职责

| 层 | 负责 | 不负责 |
|---|---|---|
| `domain` | 不变量、状态迁移、值对象、端口接口、事件契约 | Spring、SQL、HTTP、日志实现、事务 |
| `app` | 用例编排、Command/View DTO、事务边界、Gateway 端口 | SQL、HTTP 细节、其他上下文的领域规则 |
| `infrastructure` | 端口实现（JDBC、外部网关适配） | 业务规则、事务 |
| `adapter` | HTTP 入站、DTO、异常翻译 | 业务规则、直接调 infrastructure |
| `start` | `@SpringBootApplication`、`application.yaml`、Bean 装配 | 业务逻辑 |

### 依赖倒置与端口

- domain 定义仓储端口：`OrderRepository`、`StockRepository`、`StockReservationRepository`；JDBC 实现放 infrastructure。
- `OrderAppService` 构造器只接收 `OrderRepository`；`InventoryAppService` 只接收两个 inventory 仓储端口。Spring 按类型注入。
- checkout 需要的 inventory 能力，由**调用方**在 `app.checkout.InventoryGateway` 定义：`checkAvailability`、`reserve`、`findReservation`。
- `infrastructure.checkout.InventoryGatewayAdapter` 实现它，调用 `app.inventory.InventoryAppService`，把 `StockView`/`ReservationView` 翻译成 checkout 的 `StockAvailability`/`ReservationSnapshot`（ACL）。checkout 不 import inventory 的 DTO。
- 事务：`CheckoutAppService.checkout/pay/cancel`、`OrderAppService.*`、`InventoryAppService.*` 上的 `@Transactional` 默认 REQUIRED；从 checkout 调用时加入同一个本地事务。
- **编译期方向不是 Spring 保证的**：Spring 只保证运行时注入。方向由 Maven Enforcer + ArchUnit 强制。

## 跨上下文交互：三种模板

| 模板 | 谁主导 | 什么时候用 | 代码入口 |
|---|---|---|---|
| Gateway / caller-owned Port + ACL | 调用方 | 只缺一个同步能力/数据，想隔离对方模型 | `app.checkout.InventoryGateway` + `infrastructure.checkout.InventoryGatewayAdapter` |
| Orchestration | 应用层协调者 | 一个用例必须按顺序协调多个上下文并统一回滚 | `CheckoutAppService.checkout` |
| Domain events / choreography | 发布者 | 状态已改变，需要让不定的订阅者自行反应 | `OrderAppService.pay/cancel` → `InventoryOrderEventListener` |

调研来源、Mermaid 时序图、更多适用/不适用范围见 [interaction-patterns.md](interaction-patterns.md)。简化版：

- 模板 A（Gateway）：`GET /api/checkouts/availability` → `CheckoutAppService.availability` → `InventoryGateway` → adapter → `InventoryAppService.getStock`。
- 模板 B（编排）：`POST /api/checkouts` → `CheckoutAppService.checkout`（一个 `@Transactional`）→ `OrderAppService.create` → `InventoryGateway.reserve` → `InventoryAppService.reserve`；库存不足回滚全部。
- 模板 C（领域事件）：`OrderAppService.pay()` 保存后发布 `OrderPaid`；inventory 的 `@EventListener` 同步调用 `InventoryAppService.confirm`；`cancel` 对应 `OrderCancelled` → `release`。同事务，监听器失败会让订单回滚。

## 约束 → 检查 对照表

| 规则 | 检查位置 |
|---|---|
| domain 只用 JDK 和自身 | `domain/pom.xml` → `bannedDependencies`；`ArchitectureTest.domainDependsOnlyOnTheJdkAndItself` |
| order / inventory domain 互不依赖 | `domainContextsDoNotDependOnEachOther` |
| app.order 不依赖 inventory；app.inventory 不依赖 app.order；app.checkout 不直接依赖 app.inventory | `orderAndInventoryDoNotCallEachOtherDirectly`、`checkoutIsTheOnlyCrossContextOrchestrator` |
| app 只依赖 domain + Spring | `ArchitectureTest.appDependsOnlyOnDomainAndSpringAnnotations` |
| adapter 只依赖 app + domain + Spring Web | `adapterDependsOnlyOnApplicationAndSpringWeb` |
| infrastructure 只依赖 domain + app + Spring JDBC | `ArchitectureTest.infrastructureDependsOnlyOnDomainAppAndSpringJdbc` |
| app/adapter 不得依赖 infrastructure | `applicationAndAdapterNeverDependOnInfrastructure` + 模块 POM Enforcer |
| 模块之间无循环 | `modulesHaveNoCycles` |
| domain 不使用 `@Transactional` | `domainIsNotTransactional` |
| 禁用 Lombok（`@Data` 等） | 根 POM Enforcer：`bannedDependencies` 排除 `org.projectlombok:*` |
| 不允许“空规则 / 导入为空”仍 PASS | 没有 `allowEmptyShould(true)`；`ArchitectureTest` 对导入类数（≥30）与 4 个 sentinel 做断言 |
| Java 25、Maven 3.9+ | 根 POM Enforcer `requireJavaVersion` / `requireMavenVersion` |

为什么不要 `allowEmptyShould(true)`：默认情况下，ArchUnit 的 should 部分为空会失败；设成 true 后，包名写错、import 类为空也会绿。
为什么还要断言导入数量：ArchUnit 1.5.1 遇到无法读取的 class 文件仍只是 `WARN` 并继续；不能假设“运行了 10 个测试”等于“检查了所有类”。

为什么不用 Lombok：`@Data`/`@Slf4j` 是 SOURCE retention，不进 class 文件，ArchUnit 规则永远看不到（上一版就是如此）。这里用 Maven Enforcer 直接禁止 Lombok 依赖，值对象/DTO 用 `record`。

## 代码级不变量

- `Order.place` 要求金额 > 0；`pay`/`cancel` 仅在 CREATED 状态允许。
- `Money` 只收非负、最多两位小数、3 位大写币种；`OrderId` 只收 UUID。
- `Stock.reserve` 只允许 available 足够的数量；`confirm` 扣 onHand 并减 reserved；`release` 只减 reserved；都检查边界。
- `StockReservation` 只能 RESERVED → CONFIRMED 或 RESERVED → RELEASED。
- 非法状态抛 `DomainException` → adapter 的 `ApiExceptionHandler` 翻译为 409；非法 id → 400；找不到 → 404。

## 数据一致性

- checkout 的下单 + 预占：同一 `@Transactional`，回滚即整个回滚（本地 ACID）。
- pay/cancel 的库存副作用：`@EventListener` 同步在同事务里；监听器抛 `DomainException` 整个事务回滚（测试 `listenerFailureRollsBackOrderPayment`）。
- 不是跨进程消息；没有 outbox、重试、after-commit 投递。要跨进程时用 integration event + outbox，不要把 `@EventListener` 当消息总线。

## 测试策略

1. domain：纯 Java 单测（无 Spring 上下文）。
2. app：内存 fake 仓储 / fake Gateway 单测。
3. infrastructure：H2 上跑真 SQL + `db/schema.sql`，验证映射与 upsert。
4. adapter：`MockMvcBuilders.standaloneSetup`，验证 HTTP 状态/JSON/错误映射。
5. start：`@SpringBootTest` + MockMvc 全链路（`CheckoutFlowTest`）；`ArchitectureTest` 做架构规则。

## 已做的取舍（不是遗漏）

- 没有 CQRS / outbox / 事件总线；领域事件是进程内同步。
- 没有 MapStruct；手写 `OrderView.from` 等几行，更直观，且没有注解处理器问题。
- 没有 MyBatis；Spring JDBC 的 `JdbcClient` 足够，端口隔离使得换 ORM 只改 infrastructure。
- 没有 Lombok；record + 手写行为。
- 数据库默认 H2 内存，`data.sql` seed `SKU-1` 10 件；生产换 MySQL/PostgreSQL 时改 `application.yaml` 与 `schema.sql`，未验证。
- `JdbcOrderRepository.save` / `JdbcStockRepository.save` / `JdbcStockReservationRepository.save` 先 update 再 insert，不处理并发写冲突（代码里有 `shortcut:` 标记）。
- 一个订单对应一张 `stock_reservation`（单 SKU）；金额由请求传入，不接价格目录；不做超时释放、部分预占。
- `OrderController` 只保留 `GET /api/orders/{id}`；写操作统一走 `/api/checkouts`。

## 如何证明约束真的会拦人

1. 在 `domain` 里临时写 `import org.springframework...`：先编译失败；把 Spring 加进 domain/pom 则 Enforcer 与 ArchUnit 会拦。
2. 在 `app.checkout` 里 import `app.inventory`：ArchUnit `checkoutIsTheOnlyCrossContextOrchestrator` 失败（应走 `InventoryGateway`）。
3. 在 `app.order` 里 import `domain.inventory`：`orderAndInventoryDoNotCallEachOtherDirectly` 失败。
4. 在根 POM 加 `org.projectlombok:lombok`：Enforcer 失败。
5. 删测试 / 加 `allowEmptyShould(true)`：导入断言与空规则默认失败会拦住；CI（`.github/workflows/ci.yml`）把红结果留在 PR 上。

## 新增约束的正确做法

在 `ArchitectureTest`（字节码/依赖）或 `docs/architecture.md` 里加一条，并在“约束 → 检查”表里登记：
没有对应检查的规则只能算建议。改 rule 时必须同时改检查，并说明为什么旧规则不够。
