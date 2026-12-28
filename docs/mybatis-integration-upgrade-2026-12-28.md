# MyBatis、SDK 隔离、SQL 归属与长流程升级（2026-12-28）

> 2026-12-28 后续补记：已完成 AI 文档/注释闸门升级与文档分类分离，生成项目当前为 97 个测试（`DocumentationTest` 7 条）；本文中的 90 个测试与相关数字是本次 MyBatis 升级时的快照，最新状态见 [documentation-separation-2026-12-28.md](documentation-separation-2026-12-28.md)。

> 范围：只修改 `web-quick-start-domain` archetype；**没有修改或迁移 `interview-coach`**。本报告补充 2026-12-27 的系统分析中关于持久化、第三方 SDK、数据库外键和事务工作流的部分。

## 0. 结论

- 生成项目现在**只支持 MyBatis + XML mapper 作为业务持久化方式**；移除 `JdbcClient` 仓储，业务代码不使用 JDBC/JPA。
- `infrastructure.integration` 支持**第三方 SDK 白名单**：public 适配器实现 app 端口，SDK 包由 `integration-sdk-allowlist.txt` 授权；app/domain 仍不能 import SDK。
- 数据库外键从“一律禁止”改成**按表归属只允许同上下文外键**；新增 `table-owners.properties`，测试在 **H2 和 SQLite** 上验证表归属与已导入外键。
- 增加一个真正不带事务的 `CheckoutInspectionWorkflow`：GET 由它跨两个短事务/端口组合，作为 AI 长流程的模板；`*AppService` 的事务规则保持严格。
- 这些改动仍受现有 JaCoCo/PITest/Enforcer 和远端 branch protection 约束；当前生成项目 **90 个测试、17 条 ArchUnit**，JDK 17 与 JDK 25 均通过。

## 1. 持久化：MyBatis 唯一入口

- `infrastructure/pom.xml` 从 `spring-boot-starter-jdbc` 切到 `mybatis-spring-boot-starter:4.1.0`；测试使用 `mybatis-spring-boot-starter-test:4.1.0`（JDK 17/25 均验证）。
- 每个仓储端口由 `MyBatis*Repository` 适配：
  - `OrderRepository` → `MyBatisOrderRepository` + `OrderMapper` + `OrderRow` + `mapper/OrderMapper.xml`
  - `StockRepository` → `MyBatisStockRepository` + `StockMapper` + `StockRow` + `mapper/StockMapper.xml`
  - `StockReservationRepository` → `MyBatisStockReservationRepository` + `StockReservationMapper` + `StockReservationRow` + `mapper/StockReservationMapper.xml`
- domain 端口保持原样；Mapper/Row 类型只在 infrastructure 中出现。XML 使用显式 `resultMap`，application.yaml 明确配置 `mybatis.mapper-locations=classpath:mapper/*.xml`。
- `ArchitectureTest` 的 `infrastructureCoreDependsOnlyOnTheJdkAndDomainAndMyBatis` 只允许 Spring stereotype + MyBatis；`org.springframework.jdbc..` 不再在核心 infrastructure 白名单。
- MyBatis 测试使用 `@MybatisTest` 和测试专用 `MyBatisTestApplication`；仓库实现通过 `@Import` 进入切片。XML 位置通过 `@TestPropertySource` 显式设置，避免依赖默认路径猜测。

## 2. 第三方 SDK 与集成端口

- 资源文件：`src/main/resources/archetype-resources/start/src/test/resources/architecture/integration-sdk-allowlist.txt`（生成后在 `start/src/test/resources/architecture/integration-sdk-allowlist.txt`）。当前预置：
  - `dev.langchain4j..`
  - `tools.jackson..`
- `ArchitectureTest.integrationAdaptersDependOnlyOnApplicationAndAllowlistedSdks` 只对 `infrastructure.integration` 读取这份 allowlist；核心 infrastructure 的规则不允许这些 SDK。
- integration 的 **public** 类必须实现一个 app 端口；同包非 public helper 可复用 SDK 类型（`integrationAdaptersImplementAnApplicationPort` 已调整）。`dependenciesFollowTheLayerAndContextPolicy` 允许同 integration 子包内部 helper 依赖。
- app/domain 的外部依赖白名单没有 LangChain4j/Jackson；SDK 类型不能进入 app 端口、Command/View 或 domain 事件。
- **当前边界**：archetype 尚未引入 LangChain4j 依赖，也没有真实的 AI 适配器；这里交付的是端口/白名单机制与规则。InterviewCoach 迁移时再新增 `ChatModel` 端口 + LangChain4j 适配器和 Jackson 解析适配器。

## 3. SQL：按表归属检查，而不是一律禁外键

- 新资源 `db/table-owners.properties`：每张生产表必须声明所属上下文；当前为 `orders=order`、`stock=inventory`、`stock_reservation=inventory`。
- `SchemaOwnershipTest` 替换原 `SchemaForeignKeysTest`：在 **H2 与 SQLite** 内存库上执行 `db/schema.sql`，用 JDBC `DatabaseMetaData.getTables/getImportedKeys` 读取真实表/外键，要求：
  - 每张表精确在归属清单中，无遗漏、无多余；
  - 外键源表与目标表属于同一 owner；
  - 样例覆盖“同上下文外键允许”和“跨上下文外键拒绝”。
- 示例 schema 加入一个真实同上下文外键：`stock_reservation.sku → stock.sku`。跨上下文如库存表引用订单表会被拒。
- 运行时仍是 H2；SQLite 目前只用于 schema 边界测试，尚未切换运行时数据源，也未把 `data.sql` 的 H2 `MERGE` 改成 SQLite 语法。切换 SQLite 需改驱动、配置、seed，并在 SQLite 上跑完整应用测试。

## 4. 非事务长流程

- 新增 `app.workflow.checkout.CheckoutInspectionWorkflow`：没有 `@Transactional`，调用 `OrderAppService.get` 与 `InventoryGateway.findReservation` 两个短事务/端口步骤；controller 的 GET `/api/checkouts/{id}` 改走它。
- 该类的存在和测试证明：`app.workflow` 可以承载不共享事务的跨上下文组合。AI 长流程将采用同样结构：`*Workflow` 在事务外调用 AI 集成端口，前后用 `*AppService` 的短事务写状态。
- `transactionsLiveOnlyOnPublicAppServiceMethodsThatNeedOne` 继续要求 `*AppService` 的 public 实例方法必须 `@Transactional`，且任意非 AppService 类不能有 @Transactional；因此不要把长流程命名为 `*AppService`。
- 当前示例的 workflow 是只读组合，没有真实 AI/SDK 调用；AI 调用留给 `interview-coach` 迁移时实现。

## 5. 验证

### 5.1 完整构建

| 场景 | JDK | 结果 |
|---|---|---|
| Archetype `clean verify`（生成项目 `com.example.demo:demo`） | 17.0.21.1 | BUILD SUCCESS |
| Archetype `clean verify`（同上） | 25.0.5.1 | BUILD SUCCESS |

生成项目测试分布：kernel 1、domain 25、app 19、infrastructure 13（MyBatis 7 + schema 6）、adapter 9、start 23（Architecture 17 + CheckoutFlow 6），**合计 90**。

最新覆盖率：kernel 100%、domain 95.5%、app 93.8%、infrastructure 87.1%、adapter 94.3%。PITest：domain 67/67、app 42/42 全部 killed（100%）；也包含新增 workflow 类。

### 5.2 反向验证

- 核心 infrastructure 增加 import `JdbcTemplate` 的类 → `ArchitectureTest` 失败（JDBC 不在核心白名单）。
- integration 增加 import `JdbcTemplate` 的 public 类 → 白名单未登记时失败；把 `org.springframework.jdbc..` 临时加入 allowlist 后通过；核心 infrastructure 的 JDBC 类仍然失败。这证明 SDK 白名单是真正被读取/应用的，只是未把 Spring JDBC 作为默认允许项。
- 给 schema 加 `stock_reservation.order_id → orders.id` 的跨上下文 FK → `SchemaOwnershipTest` 失败；同上下文 FK 测试与生产 `stock_reservation → stock` 通过。
- 在 MyBatis 测试切片下 JDK 17/25 均通过；未配置 `mybatis.mapper-locations` 的实验会报 `Invalid bound statement`，所以模板显式保留该配置。

## 6. 仍为边界的部分

- `integration-sdk-allowlist.txt` 只授权 import；真正新增 SDK 仍要改 POM、写端口/适配器、补测试。白名单不是依赖管理。
- LangChain4j/Jackson 适配器尚未落地，也没有 AI workflow 样例；它们是迁移 interview-coach 的下一步，不应被本次“机制已具备”掩盖。
- SQLite 只完成了 schema 边界测试；运行时默认 H2；`data.sql` 仍为 H2 语法。
- `SchemaOwnershipTest` 的归属声明仍可被人修改；远端 CODEOWNERS/branch protection 是约束设置本身的防线。
- PITest 仍只覆盖 domain/app；infrastructure 的 MyBatis Row/映射/仓储由线覆盖 + MyBatis 集成测试负责；adapter 仍只有行覆盖。
- 未修改 `interview-coach`；是否迁移见下一步决策。