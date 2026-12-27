# AGENTS.md

这个仓库是 DDD-lite 的 Java 25 + Spring Boot 4.2 多模块脚手架。动手前先读 [docs/architecture.md](docs/architecture.md)。

## 硬规矩

1. 改完运行 `./mvnw -q verify`（Windows：`.\mvnw.cmd -q verify`）。必须绿；失败就改代码，**不要**改测试、删规则、加 `allowEmptyShould(true)` 或跳过 Enforcer。
2. 不用 Lombok（`@Data`、`@Slf4j` 等都禁止）。值对象、DTO 用 Java `record`；实体用显式 getter/行为方法。
3. `domain` 只允许 JDK 和 `domain` 自己的东西；不要 import Spring / JDBC / Jackson / slf4j。
4. `app` 不 import `infrastructure`；`adapter` 不 import `infrastructure`；`adapter` 只调 `app` 的 AppService。
5. `@Transactional` 只加在 `app` 的 public 用例方法上；domain 里不写事务、不发日志。
6. 加业务逻辑先想领域：不变量放聚合/值对象；端口接口放 `domain`；实现放 `infrastructure`；不要在 Controller 或 Repository 里写规则。
7. 不新增无法自动验证的“规范”；要么写成 Enforcer/ArchUnit/测试，要么只写“建议”。

## 分层速查

- `domain`：`Order` 聚合、`OrderId` / `CustomerId` / `Money` 值对象、`OrderRepository` 端口、`DomainException`。
- `app`：`OrderAppService`（create/pay/cancel/get，事务边界）、Command / View DTO、`OrderNotFoundException`。
- `infrastructure`：`JdbcOrderRepository`、`db/schema.sql`。
- `adapter`：`OrderController`、`CreateOrderRequest`、`OrderResponse`、`ApiExceptionHandler`。
- `start`：`ArchetypeApplication`、`application.yaml`、架构测试与端到端测试。

## 加一个用例的固定套路

1. domain 里加行为或端口；2. app 里加 AppService 用例（Command → View，`@Transactional` 在这里）；
3. infrastructure 实现端口；4. adapter 加入口与响应；5. 补同层测试；6. `./mvnw -q verify`。

测试命名：`*Test`（Surefire 默认会跑；跨层集成测试也一样命名）。不要用 `*IT`，否则默认 `mvn test` 不跑它。

## 边界（不要擅自加）

没有 CQRS 框架、领域事件、outbox、MapStruct、MyBatis、搜索 DSL、AOP 日志、Security。需要时先和用户确认再引入，并同时补上可执行的约束。
