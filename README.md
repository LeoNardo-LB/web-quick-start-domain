# web-quick-start-domain

> 一个 Java 25 + Spring Boot 4.2 的 DDD-lite Maven 脚手架。
> 重点不是把类名叫 AggregateRoot / ValueObject，而是**让依赖规则真的会让构建失败**。

旧版（7ddf793）有 6 个模块、很多 DDD 词汇，但真实用例为 0；ArchUnit 1.4.0 在 JDK 25 下静默跳过了 213/247 个类。
这一版完全重写后，再扩展了两个真实上下文 **inventory** 与 **checkout**，用同一个业务故事展示三种跨模块交互：**Gateway + ACL、应用层编排、领域事件**。

## 快速开始

要求：**JDK 25**。仓库自带 `mvnw`（首次会下载 Maven 3.10.2），也可以使用本机 Maven 3.9+。

```bash
./mvnw clean verify     # 编译 + 61 个测试（含 10 条 ArchUnit）+ Maven Enforcer
./mvnw -DskipTests install
./mvnw -pl start spring-boot:run
```

默认 `http://localhost:8080`，H2 内存库，开箱即用。启动时会 seed `SKU-1` 库存 10 件。

```bash
# 1) Gateway 模板：查库存（返回 {sku, requested, available, enough}）
curl -s 'http://localhost:8080/api/checkouts/availability?sku=SKU-1&quantity=2'

# 2) Orchestration 模板：下单并预占库存（一个本地事务）
curl -sX POST http://localhost:8080/api/checkouts \
  -H 'Content-Type: application/json' \
  -d '{"customerId":"customer-1","sku":"SKU-1","quantity":3,"amount":300.00,"currency":"CNY"}'

# 3) Domain events 模板：支付 / 取消（库存通过事件确认 / 释放）
curl -s -X POST http://localhost:8080/api/checkouts/<orderId>/pay
curl -s -X POST http://localhost:8080/api/checkouts/<orderId>/cancel
curl -s http://localhost:8080/api/checkouts/<orderId>
curl -s http://localhost:8080/api/orders/<orderId>          # 只读
```

写操作**只**走 `/api/checkouts`；旧的 `/api/orders` POST / pay / cancel 已删除，不能绕过库存直接改订单状态。
订单冲突返回 409 `application/problem+json`；找不到 404；非法 id 或参数 400；订单号是 UUID。

## 三种交互模板（同一个 Order × Inventory 业务）

| 模板 | 入口 | 机制 | 代码入口 | 关键测试 |
|---|---|---|---|---|
| Gateway（调用方定义的端口 + ACL） | `GET /api/checkouts/availability` | checkout 定义 `InventoryGateway`；infrastructure 实现并翻译 Inventory 的模型 | `app/checkout/InventoryGateway.java`、`infrastructure/checkout/InventoryGatewayAdapter.java` | `CheckoutFlowTest.gatewayAvailability...` |
| Orchestration（应用层编排） | `POST /api/checkouts` | `CheckoutAppService.checkout` 在同一个 `@Transactional` 里调用 Order 与 Inventory | `app/checkout/CheckoutAppService.java` | `CheckoutFlowTest.orchestration...` / `insufficientStockRollsBack...` |
| Domain events（choreography） | `POST /api/checkouts/{id}/pay` 或 `/cancel` | 订单发布 `OrderPaid` / `OrderCancelled`；inventory listener 自行确认 / 释放 | `domain/order/event/*`、`app/inventory/InventoryOrderEventListener.java` | `CheckoutFlowTest.payPublishes...` / `cancelPublishes...` |

每种方式的来源、适用场景、Mermaid 时序图、失败路径和不适用场景都写在 [docs/interaction-patterns.md](docs/interaction-patterns.md)。

## 模块与依赖方向

```mermaid
flowchart TB
    ADAPTER["adapter<br/>checkout · order(只读) REST"]
    APP["app<br/>checkout 编排 · order · inventory"]
    DOMAIN["domain<br/>order · inventory · ports"]
    INFRA["infrastructure<br/>JDBC repos · InventoryGatewayAdapter"]
    START["start<br/>ArchetypeApplication · 组装"]

    ADAPTER --> APP
    APP --> DOMAIN
    INFRA --> DOMAIN
    INFRA --> APP
    START --> ADAPTER
    START --> INFRA
```

| 模块 | 放什么 | 上下文/依赖约束 |
|---|---|---|
| `domain` | order / inventory 两个边界上下文：聚合、值对象、领域规则、端口、发布的事件契约 | 只允许 JDK 和 domain；**两个上下文互不依赖** |
| `app` | 各自用例 + `app.checkout` 应用编排；Command / View DTO；事务边界 | 不依赖 infrastructure / adapter；checkout 不直接依赖 inventory，只依赖自己的 Gateway |
| `infrastructure` | 端口实现（Spring JDBC）、`InventoryGatewayAdapter` | 不依赖 adapter/start；为 gateway adapter 可依赖 app |
| `adapter` | Controller、请求/响应、异常翻译（`adapter.common.ApiExceptionHandler`） | 不依赖 infrastructure |
| `start` | 启动类与配置，唯一装配点 | — |

依赖倒置：`domain` 的 `OrderRepository` / `StockRepository` 是端口；`infrastructure` 的 JDBC 实现注入给 app。
**Spring DI 只解决运行时的替换；编译期的依赖方向靠 Maven Enforcer + ArchUnit 守住。**

## 这些约束不是写在文档里就算数的

| 约束 | 谁在强制执行 |
|---|---|
| domain 只能依赖 JDK 与自身 | `domain/pom.xml` 的 `bannedDependencies` + `ArchitectureTest.domainDependsOnlyOnTheJdkAndItself` |
| order / inventory 两个 domain 上下文互不依赖 | `ArchitectureTest.domainContextsDoNotDependOnEachOther` |
| app.order 不依赖 inventory；app.inventory 只通过事件听 order；app.checkout 不直接依赖 inventory | `orderAndInventoryDoNotCallEachOtherDirectly`、`checkoutIsTheOnlyCrossContextOrchestrator` |
| app 不依赖 infrastructure / adapter | `app/pom.xml` Enforcer + `applicationAndAdapterNeverDependOnInfrastructure` |
| adapter 不依赖 infrastructure | `adapter/pom.xml` Enforcer + 同一规则 |
| infrastructure 允许 domain + app + Spring JDBC（gateway adapter 需要 app） | `ArchitectureTest.infrastructureDependsOnlyOnDomainAppAndSpringJdbc` |
| 分层白名单、模块无循环依赖 | `ArchitectureTest` 各 `onlyDependOnClassesThat`、`modulesHaveNoCycles` |
| domain 不用 `@Transactional` | `ArchitectureTest.domainIsNotTransactional` |
| 禁用 Lombok（`@Data` / `@Slf4j`） | 根 POM Enforcer 的 `bannedDependencies`（`org.projectlombok:*`） |
| Java 25 + Maven 3.9+ | 根 POM Enforcer 的 `requireJavaVersion` / `requireMavenVersion` |
| 不允许“空规则”或“只导入几十个类还 PASS” | 无 `allowEmptyShould(true)`；导入类数 ≥ 30 + 4 个 sentinel |

为什么不用 Lombok：`@Data`、`@Slf4j` 是 SOURCE retention，ArchUnit 读字节码看不到；上一版写了“禁止 @Data”的 ArchUnit 规则却永远 PASS。这里直接不引入 Lombok，值对象和 DTO 用 `record`。

## 代码地图

```text
domain/
  DomainException.java
  order/       Order 聚合 + OrderId / CustomerId / Money / OrderStatus + OrderRepository
    event/     OrderPaid / OrderCancelled（in-process domain events）
  inventory/   Stock / StockReservation / Sku / Quantity / OrderRef / ReservationStatus
                StockRepository / StockReservationRepository
app/
  order/       OrderAppService（create / pay / cancel / get；pay/cancel 发布事件）
  inventory/   InventoryAppService（reserve / confirm / release / getStock / getReservation）
               InventoryOrderEventListener（@EventListener，同步同事务）
  checkout/    CheckoutAppService（编排）、InventoryGateway（端口）
               CheckoutCommand / CheckoutView / StockAvailability / ReservationSnapshot
infrastructure/
  order/JdbcOrderRepository.java
  inventory/JdbcStockRepository.java, JdbcStockReservationRepository.java
  checkout/InventoryGatewayAdapter.java  ← ACL：StockView/ReservationView → checkout 自己的类型
  resources/db/schema.sql, db/data.sql
adapter/
  common/ApiExceptionHandler.java
  order/OrderController.java（只 GET /api/orders/{id}）
  checkout/CheckoutController.java + CheckoutRequest / CheckoutResponse / ReservationResponse / AvailabilityResponse
start/
  ArchetypeApplication.java
  src/test/.../ArchitectureTest.java   可执行的架构规则
  src/test/.../CheckoutFlowTest.java    HTTP → app → 领域 → JDBC → H2 端到端
```

## 测试

| 测试 | 层 | 验证什么 |
|---|---|---|
| `domain/**/OrderTest`、`MoneyTest`、`StockTest`、`StockReservationTest` | domain（纯 Java） | 状态迁移、值对象校验、库存不变量、预占状态机 |
| `app/**/OrderAppServiceTest` | app | 订单用例、pay/cancel 发布事件、失败不发布 |
| `app/**/InventoryAppServiceTest` | app | 预占、超卖、重复预占、确认、释放 |
| `app/**/CheckoutAppServiceTest` | app | 编排顺序、Gateway 调用、availability 委托 |
| `infrastructure/**/JdbcOrderRepositoryTest`、`JdbcInventoryRepositoryTest` | infrastructure（H2） | 插入、更新、查不到、状态转换 |
| `adapter/**/OrderControllerTest`、`CheckoutControllerTest` | adapter（MockMvc standalone） | HTTP 状态码、JSON、异常映射 |
| `start/**/CheckoutFlowTest` | 全链路（6 个用例） | Gateway 翻译、下单预占、库存不足回滚、pay 确认、cancel 释放、监听器失败回滚 |
| `start/**/ArchitectureTest` | 架构（10 条规则） | 分层白名单、上下文边界、无循环、无事务 domain、导入断言 |

## 怎么加一个新用例

1. `domain`：改聚合行为 / 加值对象校验，需要访问数据库时在 domain 加**端口接口**；不跨上下文引用对方领域类型。
2. `app`：加 `XxxAppService` 与 Command/View record；`@Transactional` 只放这一层的 public 用例方法上。
3. `infrastructure`：实现 domain 端口或实现某个调用方定义的 Gateway 端口；不要写业务规则。
4. `adapter`：加 Controller / Request / Response；用 `ProblemDetail` 做错误响应。
5. 跨上下文时先选 [docs/interaction-patterns.md](docs/interaction-patterns.md) 里的方式：Gateway / 编排 / 领域事件。
6. 补同层测试；最后 `./mvnw verify`。规则失败就修代码，不要删规则。

## 明确不做 / 留白

- 不做 CQRS 框架、outbox、Kafka/事件总线、MapStruct、搜索 DSL、AOP 日志、Spring Security、Actuator。
- 领域事件目前是**进程内同步**（Spring `@EventListener`，与发布者同一事务）；不是跨进程 integration event，不做重试。
- 不做分布式 Saga 补偿；同一个 H2 数据源里用本地事务。
- 不用 MyBatis：持久化是 Spring JDBC 的 `JdbcClient`；要 MyBatis 时只换 infrastructure，端口不动。
- 数据库默认 H2 内存 + seed `SKU-1` 10 件；生产换 MySQL/PostgreSQL 时改 `application.yaml` / `schema.sql`，未验证。
- `JdbcOrderRepository.save` / `JdbcStockRepository.save` 是 update-then-insert，不是并发安全的（代码有 `shortcut:` 注释）。
- 一个订单只对应一个 SKU 的一张预占；金额由请求传入，不接价格目录；不做超时释放。
- 没有鉴权、没有分页；这是骨架，不是成品业务系统。

## 作为模板使用

把仓库当 GitHub Template / 直接复制，改 `groupId`、`artifactId`、根包 `org.smm.archetype` 与 `start` 的 datasource 即可。
规则和测试会跟着新名字一起走；不要只改文档不改代码。

更详细的规则说明与验证方式见 [docs/architecture.md](docs/architecture.md)；跨模块交互调研见 [docs/interaction-patterns.md](docs/interaction-patterns.md)；约束是否足够（2026-12-27 独立评审）见 [docs/constraint-review-2026-12-27.md](docs/constraint-review-2026-12-27.md)。
