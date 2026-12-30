# 编码与注释指南（按层）

> 这份文档回答“代码具体写成什么样”；规则为何存在、由什么检查见 [architecture.md](architecture.md)，任务步骤见 [change-playbooks.md](change-playbooks.md)，当前示例业务与代码的对应关系见 [business/business-code-map.md](business/business-code-map.md)（业务文档，可替换）。
>
> **本文件的类型名与代码片段均为占位符（`Example*`），与当前示例业务无关；具体示例业务代码路径见 `business/`。**

## 约束词

- **MUST（必须）**：违反就是缺陷。能自动检查的由 `mvnw clean verify` 拒绝；不能自动检查的由代码审阅拒绝。偏离 MUST 只能由用户明确批准，并同步修改规则与文档。
- **SHOULD（应当）**：默认做法。偏离要在代码或提交说明里写清理由，不需要改规则。
- **MAY（可以）**：可选做法，按场景取舍。

`DocumentationTest` 自动检查：文档可达性、文档分类分离（业务文档只在 `docs/business/`，顶层架构/工程文档、`AGENTS.md`、`README.md` 不出现业务类型名/上下文名）、业务映射覆盖率、关键类型与方法的 Javadoc **是否存在**。Javadoc 写得是否准确、是否有信息量仍由审阅负责。

## 通用编码约定

- Java 17+；不用 Lombok（`@Data`、`@Slf4j` 等）。值对象、Command、View、领域事件用 `record`；需要身份或可变状态的实体/聚合用 `final class`。
- 不可变优先：字段能 `final` 就 `final`；聚合只能通过行为方法改状态，不提供 setter；不要在领域对象里放其他聚合的实例。
- 构造器注入，字段 `private final`；不使用字段注入，不在业务代码里读取静态全局状态。
- 命名：

| 角色 | 命名 | 示例 |
|---|---|---|
| 聚合 / 实体 | 业务名词单数 | `ExampleAggregate` |
| 标识 / 值对象 | 语义名 | `ExampleId`、`ExampleValue` |
| 领域事件 | 过去式事实或 `<聚合><已发生>` | `ExampleChanged` |
| 仓储端口 | `<聚合>Repository` | `ExampleRepository` |
| 应用服务 | `<上下文>AppService` 或 `<用例>AppService` | `ExampleAppService` |
| 长流程 | `<用例>Workflow` | `ExampleWorkflow` |
| Command / View | `<用例>Command`、`<名词>View` | `ExampleCommand`、`ExampleView` |
| 端口 | 调用方语言里的能力名 | `ExampleGateway` |
| 集成适配器 | `<端口名>Adapter` | `ExampleGatewayAdapter` |
| Mapper / Row / XML | `<聚合>Mapper`、`<聚合>Row`、`<聚合>Mapper.xml` | `ExampleMapper`、`ExampleRow`、`ExampleMapper.xml` |
| 控制器 | `<资源>Controller` | `ExampleController` |
| 测试 | 被测类型 + `Test`；跨层流程用 `*FlowTest` | `ExampleTest`、`ExampleFlowTest` |

- 异常：参数格式/外部输入非法用 `IllegalArgumentException`（adapter 映射 400）；业务规则不满足用 `DomainException`（409）；查不到资源用 `*NotFoundException`（adapter 的 `ApiExceptionHandler` 映射 404）。新增 NotFound 类型时 MUST 同步异常映射与 HTTP 测试。
- 不为“以后可能需要”增加抽象、配置项或接口；沿用本仓库现有的最小结构。

## 注释约定

**MUST**（`DocumentationTest` 检查存在性，阈值为下）：

1. `domain.*` 与 `app.*` 中每个顶层类型（聚合、值对象、端口、事件、Command、View 等）都有非空 Javadoc。
2. `domain.*` 的公共接口方法、`app.*` 的公共接口方法（端口契约）都有 Javadoc。
3. `*AppService`、`*Workflow`、`*Controller`、`*EventListener` 的每个 public 方法都有 Javadoc；`adapter` 中 `*Controller` 类本身也有 Javadoc。
4. `domain` 聚合/值对象里除 `@Override` 和单语句返回/委托以外的 public 方法（即含分支、校验、状态变化的业务方法）都有 Javadoc。

**SHOULD**：Javadoc 写“为什么 / 约束 / 事务与失败语义”，不要复述签名。例如聚合方法写清允许的状态与抛什么异常；AppService 方法写清它拥有的事务边界、是否发布事件；端口方法写清返回 `Optional.empty()` 的条件。单行 getter/record 访问器不必写。

**SHOULD**：注释语言跟随仓库（中文），标识符、配置键、协议字段保持英文。长方法优先拆成小方法；确需顺序说明时在方法体内用单层 `// 1.` `// 2.` 从 1 起编号，不复用上一层编号。

**SHOULD**：端口放 `app.<ctx>`；实现含第三方 SDK 的放 `infrastructure.integration.<name>`，不含 SDK 的放 `infrastructure.<ctx>`；包名与端口所在上下文同名。

**已知限制**用独立一行注释，格式固定为 `// shortcut: <限制>, <何时升级>`（示例见 MyBatis 仓储适配器的 `save`）。禁止用注释保留死代码；不要写 `TODO` 而不留可执行的退出条件。

## kernel

- 只放跨上下文、无框架依赖的最小共享类型（当前只有 `DomainException`）。
- MUST NOT 引入 Spring、MyBatis、业务上下文或 JDK 基础设施 API；MUST NOT 把“以后可能共享”的业务规则提前塞进来。

## domain.<ctx>

**放什么**：聚合、实体、值对象、不变量、领域行为、仓储端口、领域事件。**不放什么**：Spring 注解、事务、SQL、MyBatis、DTO 转换、HTTP。

### 聚合 / 实体

- 状态只能通过行为方法修改；每个行为先检查前置条件，再修改状态，不合法时抛 `DomainException`。
- 提供表达业务意图的工厂方法（如占位示例 `ExampleAggregate.create`）；为持久化重建提供 `restore(...)`；不要提供公共 setter 或“万能更新”方法。
- 不变量在聚合内兜底，即使 application 已检查过；表结构的 CHECK 不是领域校验的替代品。
- 一个聚合只引用自己的子对象和值对象；不要持有别的聚合/别的上下文的类型。

```java
/** 示例聚合（占位名）：状态只能经行为方法迁移，不变量在聚合内兜底。 */
public final class ExampleAggregate {
    private final ExampleId id;
    private ExampleStatus status;

    /** 创建初始状态；不变量不满足时抛 DomainException。 */
    public static ExampleAggregate create(ExampleId id) {
        return new ExampleAggregate(id, ExampleStatus.ACTIVE);
    }

    /** 状态迁移；前置状态不满足时抛 DomainException。 */
    public void deactivate() {
        if (status != ExampleStatus.ACTIVE) {
            throw new DomainException("aggregate cannot be deactivated in status " + status);
        }
        status = ExampleStatus.INACTIVE;
    }
    // restore(...) 与只读访问器省略
}
```

### 值对象

- 用 `record`，在紧凑构造器里校验并规范化（去空白、刻度等）；非法值抛 `DomainException`。
- 一个值对象只表达一个概念；不要拿 `String` 直接在领域方法间传递业务标识。

```java
/** 示例值对象（占位名）：在紧凑构造器中校验并规范化。 */
public record ExampleValue(int value) {
    public ExampleValue {
        if (value <= 0) {
            throw new DomainException("value must be positive");
        }
    }
}
```

### 仓储端口与领域事件

- 仓储端口是 `domain.<ctx>` 的接口，只声明业务需要的读写（如 `findById`、`save`），返回领域类型或 `Optional`；实现见 infrastructure。每个方法一行 Javadoc 说明契约。
- 领域事件是 `domain.<ctx>.event` 的 public record，字段只用 `String`/基本类型/时间值等不依赖领域对象的类型；名字是已发生的事实，不写“请去做某事”的命令。
- 需要同步调用或订阅其他上下文：见 [interaction-patterns.md](interaction-patterns.md)；当前示例业务的实现见 [business/sample-interactions.md](business/sample-interactions.md)，不要在 domain 里找别的上下文。

## app.<ctx>

**放什么**：用例、Command/View DTO、事务边界、事件订阅。**不放什么**：业务不变量（留给 domain）、SQL/HTTP/第三方 SDK、其他上下文的 app/domain 类型。

- 一个 public 方法是一个用例；所有 public 实例方法 MUST 带 `@Transactional`（读方法可 `readOnly = true`），类级 `@Transactional` 禁止。
- 流程：把 Command 转成值对象 → 加载聚合（缺失抛 `*NotFoundException`）→ 调用领域行为 → 通过仓储保存 → 需要时发布领域事件 → 返回 `View.from(...)`。
- 事件在状态保存后发布，仍在当前事务里；不要在 AppService 里直接调用其他上下文的 AppService，也不要直接调用 `infrastructure.integration`（那由 workflow 编排）。
- 普通 `app.<ctx>` 不能依赖其他上下文；跨上下文协调只放 `app.workflow.<name>`。

```java
/** 示例用例（占位名）；每个 public 方法一个本地事务。 */
@Service
public class ExampleAppService {
    /** 创建并保存初始聚合；不发布事件。 */
    @Transactional
    public ExampleView create(ExampleCommand command) {
        ExampleAggregate aggregate = ExampleAggregate.create(new ExampleId(command.id()));
        exampleRepository.save(aggregate);
        return ExampleView.from(aggregate);
    }

    /** 执行状态迁移并发布领域事件；不存在或状态非法时失败。 */
    @Transactional
    public ExampleView advance(String id) {
        ExampleAggregate aggregate = load(id);
        aggregate.deactivate();
        exampleRepository.save(aggregate);
        events.publishEvent(new ExampleChanged(aggregate.id().toString()));
        return ExampleView.from(aggregate);
    }
}
```

- 测试：domain 规则在 domain 测试；AppService 用内存 fake 仓储和伪造的事件收集器测流程、事件与异常，不起 Spring 容器。

## app.workflow.<name>

**放什么**：跨上下文编排、调用方端口、Command/View、长流程。**不放什么**：任何 domain 类型。

| 类型 | 何时用 | 事务 |
|---|---|---|
| `<用例>AppService` | 单个用例需要在一个本地事务里组合多个 app 调用 | 每个 public 实例方法 `@Transactional` |
| `<用例>Workflow` | 长流程：外部/AI/SDK 调用、需要多个短事务、不能整段包在一个事务里 | MUST 不加 `@Transactional` |

- Workflow MUST 命名为 `*Workflow`，并且不叫 `*AppService`；每一步数据库状态变更调用 `*AppService` 的短事务，外部端口调用放在这些步骤之间（事务外）。
- Workflow 只依赖 app 的 View/Command、AppService 和 app 端口；不 import domain，也不自己写 SQL。
- 跨上下文同步能力在调用方（普通 app 或 workflow）定义端口，由 `infrastructure.integration.<name>` 实现；见 [interaction-patterns.md](interaction-patterns.md) 的选型和失败路径。
- 没有分布式事务/补偿框架：Workflow 中途失败不会自动回滚已经提交的前序短事务。需要补偿或幂等时，把补偿写成显式的用例步骤并用测试覆盖；不要假设有 Saga。

```java
/** 示例非事务长流程（占位名）：每个 AppService 调用自己开短事务，外部端口调用在事务外。 */
@Component
public class ExampleWorkflow {
    /** 先读应用视图，再读外部端口快照；两步各自完成，不共享事务。 */
    public ExampleResult get(String id) {
        ExampleView view = exampleAppService.get(id);
        ExampleSnapshot snapshot = exampleGateway.findSnapshot(id);
        return new ExampleResult(view, snapshot);
    }
}
```

## infrastructure.<ctx>

**放什么**：domain 端口实现、Mapper 接口、Row、MyBatis XML、表结构/seed。**不放什么**：业务规则、跨上下文调用、Spring Web。

- 持久化只用 MyBatis + XML；MUST NOT 使用 `JdbcClient`、`JdbcTemplate`、JPA/Hibernate 或注解 SQL 替代 XML mapper。
- 适配器命名 `MyBatis<聚合>Repository`，实现 domain 端口；Mapper 接口是 `@Mapper`，XML 在 `infrastructure/src/main/resources/mapper/<聚合>Mapper.xml`，resource namespace 必须是 Mapper 全限定名。
- XML MUST 使用显式 `resultMap`，列名到 Row 属性一一映射；Row 是 infrastructure 内部可变 POJO，不进入 app/domain。
- `save` 当前采用 update-then-insert；并发写冲突未处理，保留 `shortcut:` 注释。需要并发安全时先加乐观锁/版本号并补并发测试，不要静默改语义。
- 新表 MUST 在同一次改动中改 `db/schema.sql`、`mapper/*.xml`、Mapper/Row/适配器、`db/table-owners.properties` 和测试。表归属只允许同上下文外键；跨上下文关联只能在应用层通过 ID，并在 `schema.sql` 用注释标明指向：`-- <table>.<col>, cross-context: no foreign key`。引擎生成的影子表（如 SQLite FTS5 影子表）也必须登记归属。
- 运行时与测试统一使用 SQLite（`spring.datasource.url=jdbc:sqlite:...`，每个连接 `foreign_keys=on`、`busy_timeout=5000`、`journal_mode=WAL`）；`SchemaOwnershipTest` 在 SQLite 内存库上验证表归属与外键。切换其它数据库不在骨架内自动验证，改了数据源必须补真实运行测试。
- 测试：`@MybatisTest` + `@AutoConfigureTestDatabase(replace = NONE)` + `@Import(...)`；在 `@TestPropertySource` 中设置 SQLite 临时库 URL、`spring.datasource.driver-class-name=org.sqlite.JDBC`、`mybatis.mapper-locations=classpath:mapper/*.xml`；用 `@Sql(scripts = {"classpath:db/schema.sql", "classpath:db/test-reset.sql"})` 建表并清表。不要用 `@Nested` 包 MyBatis 测试（Spring Boot 4.2 下的已知问题）。

## infrastructure.integration.<name>

**放什么**：调用方 app 端口的实现、跨上下文翻译、第三方 SDK 适配。**不放什么**：domain 类型、MyBatis、业务决策、SDK 类型泄漏到 app 端口。

- public 适配器 MUST 实现一个 app 端口；同包的 helper 可以是 package-private。
- integration 的 Spring 导入白名单只有 stereotype 和 `org.springframework.beans.factory.annotation`（`@Value` 配置注入）；其它 Spring 包（例如 `Environment`）仍被禁止。
- 第三方 SDK 包 MUST 先写进 `start/src/test/resources/architecture/integration-sdk-allowlist.txt`，并显式加 POM 依赖；app/domain 永远不能 import SDK。
- 只把对方上下文的应用 View/DTO 翻译成调用方语言；不要把对方 domain 对象、SDK 请求/响应对象透传出去。参数校验失败抛 `IllegalArgumentException`，找不到资源由调用方 app 处理/映射。
- 同步跨上下文调用的唯一入口；普通 `infrastructure.<ctx>` 不能碰其他上下文。

## infrastructure.config.<name>

**放什么**：只读 `@Value` 配置适配器——把一个 app 端口需要的配置值（阈值、开关、外部地址以外的纯配置）翻译成端口类型。**不放什么**：第三方 SDK、进程内缓存、跨上下文调用、domain 类型。

- public 类实现一个 app 端口；只允许 stereotype、`@Value` 与 `org.springframework.context.annotation`（`@Configuration`/`@Bean`）；其它 Spring 包与任何 SDK 都不允许。
- 需要 Caffeine 之类第三方库的缓存适配器属于 `infrastructure.integration.<name>`，并按 SDK 规则登记 allowlist。

```java
/** 示例配置适配器（占位名）：只把 @Value 读到的配置翻译成 app 端口类型，不含 SDK。 */
@Component
public class ExampleSettingsAdapter implements ExampleSettings {
    private final int budget;

    public ExampleSettingsAdapter(@Value("${example.budget:10}") int budget) {
        this.budget = budget;
    }

    @Override
    public int budget() {
        return budget;
    }
}
```

## adapter.<ctx>

**放什么**：Controller、请求/响应 record、HTTP 状态与异常映射。**不放什么**：domain 类型、仓储/MyBatis、业务规则、事务。

- Controller 只负责转换入参、调用 app 的 AppService 或 Workflow、转换出参；不在 Controller 里拼业务条件或直接调多个 AppService。
- Request/Response 用 record + 静态 `from(...)`/`toCommand()`；新增错误类型时同步 `ApiExceptionHandler` 与 MockMvc 测试。
- 只有 adapter 可以决定 HTTP 状态码与对外 JSON；领域异常不应直接变成 500。

## start

- 根包只有一个 `@SpringBootApplication` 入口；其余装配代码若需放 `start.<ctx>` 也只能依赖 kernel/adapter/infrastructure/start，不能直接 import app/domain。
- `application.yaml` 保留 `mybatis.mapper-locations=classpath:mapper/*.xml`；schema/seed 位置在 `spring.sql.init`；SQLite 数据源默认落 `./data/<artifactId>.db`，测试用 `application-test.yaml` 指向 `target/`。
- `ArchitectureTest` 验证结构规则，`DocumentationTest` 验证文档、分类分离与注释，start 中的 `*FlowTest` 是跨层流程测试；不要在 start 里堆业务单测。
- `web/` 前端由 `frontend-maven-plugin` 在 `start` 的 `generate-resources` 阶段构建到 `start/target/classes/static`；约定见 [frontend-workspace.md](frontend-workspace.md)。

## 测试怎么写

- 测试类命名 `*Test`；Surefire 默认只跑 `*Test`/`Test*`/`*Tests`，不要用 `*IT`（默认 `mvn test` 不会跑）。
- 先写/补失败用例，再改生产代码；至少覆盖成功、边界和失败路径。测试名描述业务行为，不写 `test1`。
- domain 测试测不变量与状态迁移；app 测试用 fake 仓储与事件收集器，不起容器；infrastructure 用 `@MybatisTest` 验证真实 XML/SQL；adapter 用 MockMvc 验证 HTTP 映射；start 的 `*FlowTest` 覆盖跨层事务/事件回滚。当前示例业务的测试清单见 [business/business-code-map.md](business/business-code-map.md)。
- 不删除/弱化既有断言、不跳过失败测试、不改阈值。`./mvnw clean verify` 必须绿（含 JaCoCo/PITest/Enforcer/架构/文档）。
- 需要外部服务的测试 MUST 打 `@Tag("needs-external")`，默认被 surefire 排除；本地运行用 `-Pexternal`，缺失环境变量时用 `ExternalRequired.assertEnvPresent(...)` 快速失败。模板不带空壳外部测试。
- 质量门槛：kernel 行覆盖 ≥100%，domain/app ≥90%，infrastructure ≥85%，adapter ≥90%；domain/app 变异分数与测试覆盖 ≥90%。PITest 不覆盖 infrastructure/adapter/start，别因此省掉这些层的真实行为测试。

## 改动完成前（DoD）

- [ ] 业务规则变化已更新 domain 行为与 domain 测试。
- [ ] 新用例的 AppService、端口实现、adapter、持久化与测试齐全；跨上下文走 Gateway/编排/事件之一，没有新增越权依赖。
- [ ] 新增/修改的 domain 类型、AppService、Workflow 已写入 [business/business-code-map.md](business/business-code-map.md)，业务规则索引已同步。
- [ ] 关键类型/方法有 Javadoc，已知限制用 `shortcut:` 标记。
- [ ] 新增/调整的文档已从 [AGENTS.md](../AGENTS.md) 直接链接，并放入正确分类（架构/工程约束放 `docs/` 顶层，业务文档放 `docs/business/`）。
- [ ] `mvnw clean verify` 通过（Windows：`mvnw.cmd clean verify`）。

## 明确边界

不做：CQRS 框架、outbox、Kafka/事件总线、MapStruct、搜索 DSL、AOP 日志、Security、Actuator、JPA/Hibernate、直接 JDBC。领域事件是进程内同步 `@EventListener`，不是 integration event。跨上下文禁止共享表、跨上下文外键、直接 import 对方 domain/app。
