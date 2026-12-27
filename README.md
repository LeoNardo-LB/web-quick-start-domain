# web-quick-start-domain

> 一个 Java 25 + Spring Boot 4.2 的 DDD-lite Maven 脚手架。
> 重点不是把类名叫 AggregateRoot / ValueObject，而是**让依赖规则真的会让构建失败**。

旧版（7ddf793）有 6 个模块、很多 DDD 词汇，但真实用例为 0；ArchUnit 1.4.0 在 JDK 25 下静默跳过了 213/247 个类。
这一版完全重写：只保留一个能端到端跑通的 **Order** 纵切，以及一套可验证的约束。

## 快速开始

要求：**JDK 25**。仓库自带 `mvnw`（首次会下载 Maven 3.10.2），也可以使用本机 Maven 3.9+。

```bash
./mvnw verify          # 编译 + 单测 + 集成测试 + ArchUnit + Maven Enforcer
./mvnw -DskipTests install
./mvnw -pl start spring-boot:run
```

然后（默认 `http://localhost:8080`，H2 内存库，开箱即用）：

```bash
curl -sX POST http://localhost:8080/api/orders \
  -H 'Content-Type: application/json' \
  -d '{"customerId":"customer-1","amount":100.00,"currency":"CNY"}'

curl -sX POST http://localhost:8080/api/orders/<id>/pay
curl -s http://localhost:8080/api/orders/<id>
```

接口：`POST /api/orders`、`GET /api/orders/{id}`、`POST /api/orders/{id}/pay`、`POST /api/orders/{id}/cancel`。
规则冲突返回 409 `application/problem+json`；找不到 404；非法 id 400；订单号是 UUID。

## 模块与依赖方向

```mermaid
flowchart TB
    ADAPTER["adapter<br/>REST Controller / 入站适配"]
    APP["app<br/>OrderAppService / 用例 · @Transactional"]
    DOMAIN["domain<br/>Order · Money · OrderRepository(port)"]
    INFRA["infrastructure<br/>JdbcOrderRepository / Spring JDBC"]
    START["start<br/>ArchetypeApplication · 组装"]

    ADAPTER --> APP
    APP --> DOMAIN
    INFRA --> DOMAIN
    START --> ADAPTER
    START --> INFRA
```

| 模块 | 放什么 | 不允许依赖 |
|---|---|---|
| `domain` | 聚合、实体、值对象、领域规则、端口接口 | Spring / JDBC / Jackson / slf4j / Lombok，以及任何其他项目模块 |
| `app` | 用例编排、Command、View DTO、事务边界（`@Transactional`） | infrastructure、adapter |
| `infrastructure` | 端口实现：Spring JDBC、外部网关等 | app、adapter |
| `adapter` | Controller、请求/响应对象、异常到 HTTP 的翻译 | infrastructure |
| `start` | 启动类与配置，唯一的“装配点” | — |

`domain` 的 `OrderRepository` 是端口；`infrastructure.JdbcOrderRepository` 实现它；
`app.OrderAppService` 的构造器只看到 `OrderRepository`，运行时由 Spring 注入实现。
**Spring DI 只解决运行时的替换；编译期的依赖方向靠 Maven Enforcer + ArchUnit 守住。**

## 这些约束不是写在文档里就算数的

| 约束 | 谁在强制执行 |
|---|---|
| domain 只能依赖 JDK 与自身 | `domain/pom.xml` 的 `bannedDependencies` + `ArchitectureTest.domainDependsOnlyOnTheJdkAndItself` |
| app 不依赖 infrastructure / adapter | `app/pom.xml` Enforcer + `applicationAndAdapterNeverDependOnInfrastructure` |
| adapter 不依赖 infrastructure | `adapter/pom.xml` Enforcer + 同一规则 |
| 分层白名单（app 只能 domain+Spring 注释；infra 只能 domain+Spring JDBC；adapter 只能 app+domain+Spring Web） | `ArchitectureTest` 的 `onlyDependOnClassesThat` |
| 模块无循环依赖 | `ArchitectureTest.modulesHaveNoCycles` |
| domain 不用 `@Transactional` | `ArchitectureTest.domainIsNotTransactional` |
| 禁止 Lombok（`@Data` / `@Slf4j`） | 根 POM Enforcer 的 `bannedDependencies`（`org.projectlombok:*`） |
| Java 25 + Maven 3.9+ | 根 POM Enforcer 的 `requireJavaVersion` / `requireMavenVersion` |
| 不允许“空规则”或“只导入几十个类还 PASS” | `ArchitectureTest` 没有 `allowEmptyShould(true)`；先断言导入类数 ≥ 15 和两个 sentinel 类 |

为什么不用 Lombok：`@Data`、`@Slf4j` 是 SOURCE retention，ArchUnit 读字节码根本看不到；
上一版写了“禁止 @Data”的 ArchUnit 规则却永远 PASS。这里直接不引入 Lombok，值对象和 DTO 用 `record`。

## 代码地图

```text
domain/
  DomainException.java
  order/Order.java           聚合：place / pay / cancel，非法状态抛异常
        OrderId.java         值对象（UUID）
        CustomerId.java      值对象（非空、≤64 字符）
        Money.java           值对象（≥0、最多两位小数、3 位大写币种）
        OrderStatus.java     CREATED / PAID / CANCELLED
        OrderRepository.java 端口
app/
  order/OrderAppService.java  create / pay / cancel / get + @Transactional
        CreateOrderCommand.java / OrderView.java
infrastructure/
  order/JdbcOrderRepository.java   implements OrderRepository
  resources/db/schema.sql
adapter/
  order/OrderController.java      /api/orders
        CreateOrderRequest.java / OrderResponse.java
        ApiExceptionHandler.java  DomainException→409, NotFound→404, bad id→400
start/
  ArchetypeApplication.java
  src/test/.../ArchitectureTest.java   可执行的架构规则
  src/test/.../OrderFlowTest.java      HTTP → app → 领域 → JDBC → H2 端到端
```

## 测试

| 测试 | 层 | 验证什么 |
|---|---|---|
| `domain/**/OrderTest`、`MoneyTest` | domain（纯 Java，无 Spring） | 状态迁移、值对象校验、按值相等 |
| `app/**/OrderAppServiceTest` | app（手写内存 Repository） | 用例流程、找不到、非法 id |
| `infrastructure/**/JdbcOrderRepositoryTest` | infrastructure（H2） | 插入、更新、查不到 |
| `adapter/**/OrderControllerTest` | adapter（MockMvc standalone） | HTTP 状态码、JSON、异常映射 |
| `start/**/OrderFlowTest` | 全链路 | POST 创建 → pay → GET → 重复 pay 409 |
| `start/**/ArchitectureTest` | 架构 | 依赖白名单、无循环、domain 无事务、导入断言 |

## 怎么加一个新用例

1. `domain`：改聚合行为 / 加值对象校验，需要访问数据库时在 domain 加**端口接口**。
2. `app`：加 `XxxAppService` 与 Command/View record；`@Transactional` 只放这一层的 public 用例方法上。
3. `infrastructure`：实现 domain 端口（Spring JDBC / HTTP 适配器均可），不要写业务规则。
4. `adapter`：加 Controller / Request / Response；用 `ProblemDetail` 做错误响应。
5. 补同层测试；最后 `./mvnw verify`。规则失败就修代码，不要删规则。

## 明确不做 / 留白

- 不做 CQRS 框架、领域事件/outbox、事件总线、MapStruct、搜索 DSL、AOP 日志、Spring Security、Actuator。
- 不用 MyBatis：持久化是 Spring JDBC 的 `JdbcClient`，类少、无魔法；要 MyBatis 时只换 `infrastructure`，domain 端口不动。
- 数据库默认 H2 内存；生产换 MySQL/PostgreSQL 时改 `start/src/main/resources/application.yaml` 的 datasource 并调整 `db/schema.sql` 方言。
- `JdbcOrderRepository.save` 是 update-then-insert，不是并发安全的（代码里有 `shortcut:` 注释）；并发写入前加乐观锁或 upsert。
- 没有鉴权、没有分页；这是骨架，不是成品业务系统。

## 作为模板使用

把仓库当 GitHub Template / 直接复制，改 `groupId`、`artifactId`、根包 `org.smm.archetype` 与 `start` 的 datasource 即可。
规则和测试会跟着新名字一起走；不要只改文档不改代码。

更详细的规则说明与验证方式见 [docs/architecture.md](docs/architecture.md)。
