# 架构与可执行规则

## 依赖方向

```mermaid
flowchart TB
    ADAPTER["adapter<br/>Controller / Request / Response"] --> APP["app<br/>UseCase / @Transactional"]
    APP --> DOMAIN["domain<br/>Aggregate · Value Object · Port"]
    INFRA["infrastructure<br/>RepositoryImpl · JDBC"] --> DOMAIN
    START["start<br/>Spring Boot 装配"] --> ADAPTER
    START --> INFRA
```

Maven 依赖：`adapter → app → domain`、`infrastructure → domain`、`start → adapter + infrastructure`。
没有 `app → infrastructure`，也没有 `domain → 任何模块`。

### 各层职责

| 层 | 负责 | 不负责 |
|---|---|---|
| `domain` | 不变量、状态迁移、值对象、端口接口 | Spring、SQL、HTTP、日志实现、事务 |
| `app` | 用例编排、Command/View DTO、事务边界 | SQL、HTTP 细节、领域规则 |
| `infrastructure` | 端口实现（JDBC、外部网关） | 业务规则、事务 |
| `adapter` | HTTP 入站、DTO、异常翻译 | 业务规则、直接调 infrastructure |
| `start` | `@SpringBootApplication`、`application.yaml`、Bean 装配 | 业务逻辑 |

### 依赖倒置怎么发生

- domain 定义 `OrderRepository` 接口（端口），并为领域对象提供纯 Java 行为。
- `JdbcOrderRepository` 在 infrastructure 实现这个接口（`@Repository`）。
- `OrderAppService` 构造器只接收 `OrderRepository`；Spring 按类型注入实现。
- `OrderController` 只依赖 `OrderAppService`（以及异常类型）。
- 事务：`OrderAppService` 的 `create/pay/cancel` 标 `@Transactional`；domain 完全不感知事务。
- **编译期方向不是 Spring 保证的**：Spring 只保证运行时注入。方向由 Maven Enforcer + ArchUnit 强制。

## 约束 → 检查 对照表

| 规则 | 检查位置 |
|---|---|
| domain 只用 JDK 和自身 | `domain/pom.xml` → `bannedDependencies`；`ArchitectureTest.domainDependsOnlyOnTheJdkAndItself` |
| app 只依赖 domain + Spring | `ArchitectureTest.appDependsOnlyOnDomainAndSpringAnnotations` |
| adapter 只依赖 app + domain + Spring Web | `ArchitectureTest.adapterDependsOnlyOnApplicationAndSpringWeb` |
| infrastructure 只依赖 domain + Spring JDBC | `ArchitectureTest.infrastructureDependsOnlyOnDomainAndSpringJdbc` |
| app/adapter 不得依赖 infrastructure | `applicationAndAdapterNeverDependOnInfrastructure` + 模块 POM Enforcer |
| 模块之间无循环 | `modulesHaveNoCycles` |
| domain 不使用 `@Transactional` | `domainIsNotTransactional` |
| 禁用 Lombok（`@Data` 等） | 根 POM Enforcer：`bannedDependencies` 排除 `org.projectlombok:*` |
| 不允许“空规则 / 导入为空”仍 PASS | 没有 `allowEmptyShould(true)`；`ArchitectureTest` 对导入类数与 sentinel 做断言 |
| Java 25、Maven 3.9+ | 根 POM Enforcer `requireJavaVersion` / `requireMavenVersion` |

为什么不要 `allowEmptyShould(true)`：默认情况下，ArchUnit 的 should 部分为空会失败；
设成 true 后，包名写错、import 类为空也会绿。这是上一版“假绿”的一部分原因。
为什么还要断言导入数量：ArchUnit 1.5.1 遇到无法读取的 class 文件仍只是 `WARN` 并继续；
我们不能假设“运行了 10 个测试”等于“检查了所有类”。

为什么不用 Lombok：`@Data`/`@Slf4j` 是 SOURCE retention，不进 class 文件，ArchUnit 规则永远看不到（上一版就是如此）。
这里用 Maven Enforcer 直接禁止 Lombok 依赖，值对象/DTO 用 `record`，实体写显式构造器与行为方法。

## 代码级不变量示例

- `Order.place` 要求金额 > 0；`pay`/`cancel` 仅在 CREATED 状态允许。
- `Money` 只收非负、最多两位小数、3 位大写币种；`OrderId` 只收 UUID。
- 非法状态抛 `DomainException`，adapter 的 `ApiExceptionHandler` 翻译为 409；非法 id → 400；找不到 → 404。

## 测试策略

1. domain：纯 Java 单测（无 Spring 上下文）。
2. app：用内存 fake 实现 `OrderRepository`，直接 new `OrderAppService`，验证用例。
3. infrastructure：H2 上跑真 SQL + `db/schema.sql`，验证映射与 upsert。
4. adapter：`MockMvcBuilders.standaloneSetup`，验证 HTTP 状态/JSON/错误映射。
5. start：`@SpringBootTest` + MockMvc 端到端；`ArchitectureTest` 做架构规则。

## 已做的取舍（不是遗漏）

- 没有 CQRS/领域事件/outbox/事件总线；等真有跨聚合事件再引入，并写 outbox 集成测试。
- 没有 MapStruct；手写 `OrderView.from` / `OrderResponse.from` 等几行，更直观，且没有注解处理器问题。
- 没有 MyBatis；Spring JDBC 的 `JdbcClient` 足够，端口隔离使得换 ORM 只改 infrastructure。
- 没有 Lombok；record + 手写行为。缺乏 builder 时手写静态工厂或构造器。
- 数据库默认 H2 内存，用于一键跑起来；生产换 MySQL/PostgreSQL 时改 `application.yaml` 与 `schema.sql`。
- `JdbcOrderRepository.save` 先 update 再 insert，不处理并发写冲突（代码里有 `shortcut:` 标记）；并发前加乐观锁/upsert。

## 如何证明约束真的会拦人

1. 在 `domain` 里临时写 `import org.springframework...`：先因为 domain 的 classpath 里没有 Spring 而**编译失败**；如果有人把 Spring 加进 `domain/pom.xml`，Enforcer 与 ArchUnit 会拦住。
2. 在 `app` 里临时 import `infrastructure` 类：先编译失败（app 没有这个依赖）；如果给它加上依赖，Enforcer 与 `applicationAndAdapterNeverDependOnInfrastructure` 会失败。
3. 在根 POM 里加 `org.projectlombok:lombok`：Enforcer 失败。
4. 删测试 / 加 `allowEmptyShould(true)`：导入断言与空规则默认失败会拦住；CI（`.github/workflows/ci.yml`）会把红结果留在 PR 上，建议同时保护 main 分支。

## 新增约束的正确做法

在 `ArchitectureTest`（字节码/依赖）或 `docs/architecture.md` 里加一条，并在 “约束 → 检查” 表里登记：
没有对应检查的规则只能算建议。改 rule 时必须同时改检查，且说明为什么旧规则不够。
