# 严格约束与 Maven Archetype 系统分析（2026-12-27）

> **2026-12-28 更新**：持久化已改为 MyBatis-only，新增 integration SDK 白名单、按表归属的同上下文外键、H2/SQLite schema 验证和非事务 `*Workflow`。本文中“Spring JDBC”“禁止一切外键”“85 tests/16 ArchUnit”等旧数字/旧规则以 [mybatis-integration-upgrade-2026-12-28.md](mybatis-integration-upgrade-2026-12-28.md) 为准。

> 本报告记录在旧评审 [constraint-review-2026-12-27.md](constraint-review-2026-12-27.md) 之后实施的重构。旧评审针对提交 `ea6dc67` 及之前的状态；本报告以本次重构后的工作树为准。

## 0. 结论

1. **本地可执行约束已改为严格且与业务无关。** 规则只认包角色/上下文，不出现 `order`、`inventory`、`checkout`、`payment` 等名称。旧 P0/P1 中“新增上下文不受保护、adapter 可直连 domain、导入下限过松、事务位置无规则、app/infrastructure 可越权”等问题都已被可执行检查替代。
2. **项目现在是标准 Maven Archetype 工程**：`packaging=maven-archetype`、标准元数据、`archetype-resources`、官方 `archetype:integration-test`。仓库本身不再直接运行示例的 `spring-boot:run`；先 `mvn install`，再按标准命令生成新项目后运行。
3. **生成与运行已实测**：从本机已安装的 archetype 在完全空目录生成 `com.acme.orders:acme-orders:0.0.1-SNAPSHOT`，JDK 17 下用 Maven 3.9.9 构建通过，JDK 25 下用生成项目自带 wrapper 构建通过；两次都是 85 个测试，并通过 JaCoCo、PITest、外键检查；生成项目 JAR 的 HTTP 冒烟通过。
4. **“任意 Maven + Java 环境”不能诚实承诺。** 当前支持基线是 **JDK 17–27、Maven 3.9+**。已验证 JDK 17 与 25、Maven 3.9.9；没有验证 JDK 18–24、26–27、Maven 3.6.3 或其它 Maven 版本。低于 JDK 17 或 Maven 3.9 不保证构建。
5. **远端闸门已配置，但不能称为绝对不可绕过**：`main` 已启用 branch protection（required checks `verify (17)`、`verify (25)`，strict；要求 PR；线性历史；禁止强推/删除；required conversation resolution；`enforce_admins=true`），直接 push 会被拒绝。CODEOWNERS 已提交，但由于仓库只有唯一维护者，强制 code owner 审批会锁死自己的 PR，`require_code_owner_reviews` 仍为 false；持有管理员令牌的人也能通过 API 修改保护设置。

## 1. 旧评审的问题 → 本次处理

| 旧问题 | 本次处理 | 结果 |
|---|---|---|
| P0-1 新上下文无通用规则，`order`/`inventory` 硬编码 | 删除所有业务特判；改为 `Role + context` 依赖策略，规则测试源码中不再出现业务名 | 新 `domain.payment` 与 `domain.order` 互相引用会触发角色策略和 context 无环规则 |
| P0-2 adapter 白名单含 `..domain..`，可绕过 app | 新增纯 JDK 的 `kernel` 模块承载 `DomainException`；adapter 移除 domain 依赖并禁止 import；`app.*` 使用白名单 Spring API | adapter 直连 `Order` 实测失败 |
| P0-3 远端没有强制 | 本地 CI 已加；提交 `40f3364` 已 push；main 已配置 branch protection、两个 required checks 和 CODEOWNERS | 自动闸门已生效；CODEOWNERS 强制审批仍受单维护者限制，见 §6 |
| P1-1 导入下限 30、sentinel 4 个、根包外类不导入 | 从根 POM 读所有模块，直接扫描并 `importPaths` 每个模块 `target/classes`；与文件系统 class 名做精确集合相等；根包外/未声明角色失败 | 合成 `com.other.Outside` 实测失败 |
| P1-2 事务只拦 domain 类级注解 | 16 条规则中含：全局无类级 `@Transactional`、只在 app/workflow、public、`*AppService` 的 public 实例方法必须有；App 只放行 `transaction.annotation` Spring 包 | 合成公共方法漏注解实测失败 |
| P1-3 app.checkout 可碰 domain.order；app.inventory 可碰非事件 order 类型；infrastructure 跨上下文无约束 | 普通 `app.<ctx>` 只允许自己的 domain/event；跨上下文编排只能放 `app.workflow`，且其不能 import domain；普通 infra 只能碰自己的上下文；`infrastructure.integration` 才可跨 app，且必须实现 app 端口 | 合成 infra.order → app.inventory、app.order → domain.inventory 均失败 |
| 文档误称“app.inventory 只依赖 domain.order.event” | 事件契约改为 public record + String orderId；订阅方只依赖 event 包；规则规定 event 只能是 public record，且不能依赖领域对象所在包 | 文档与代码一致 |
| P2 domain 的 `java..` 白名单过宽 | 增加 `domainDoesNotUseInfrastructureJdkApis`，禁止 SQL/网络/文件/日志/JMX/RMI/security 等 JDK 包 | 规则可执行 |
| P2 没有覆盖率/变异门槛、数据库外键无自动检查 | 追加 JaCoCo 行覆盖阈值、domain/app 的 PITest 变异门槛、`SchemaForeignKeysTest`（禁止一切外键）并验证失败路径 | 已成为本地 `verify` 闸门；细节见 §6 |

## 2. 新约束模型

### 2.1 角色表

根包由生成参数 `package` 决定。规则只看相对根包的角色：

| 角色 | 包 | 核心规则 |
|---|---|---|
| bootstrap | 根包 | 只能有 1 个类且必须是 `@SpringBootApplication`；不能直接 import app/domain |
| kernel | `kernel` | 只依赖 JDK + kernel |
| domain | `domain.<ctx>` | 只依赖 JDK、kernel、同上下文 domain/event；不得依赖 JDK 基础设施 API |
| event | `domain.<ctx>.event` | public record；只依赖 JDK、kernel、同上下文 event；不能带领域对象 |
| app | `app.<ctx>` | 只能依赖同上下文 app/domain、任意 event、kernel、有限的 Spring API |
| workflow | `app.workflow.<name>` | 可以跨 app 编排、使用 event；不能 import domain |
| infrastructure | `infrastructure.<ctx>` | 只能依赖同上下文 infra/domain/app、kernel、Spring stereotype + JDBC |
| integration | `infrastructure.integration.<name>` | 可依赖任意 app；必须实现 app 端口；不能 import domain |
| adapter | `adapter` | 只能依赖 app、adapter、kernel、Spring Web/HTTP/stereotype；不能依赖 domain 或 infrastructure |
| start | `start.<ctx>` | 只允许装配依赖；不直接 import app/domain |

这是业务无关的：`payment`、`shipping`、`billing` 只要使用同样的包角色就自动纳入。真正需要改规则的只有新增一个**新角色**（例如引入新的出站机制），不是新增一个业务上下文。

### 2.2 16 条 ArchUnit 规则

`start` 模块的 `ArchitectureTest`：

1. `kernelDependsOnlyOnTheJdkAndKernel`
2. `domainDependsOnlyOnTheJdkKernelAndDomain`
3. `domainDoesNotUseInfrastructureJdkApis`
4. `appDependsOnlyOnTheJdkKernelDomainAndApplicationSpringApis`
5. `adapterDependsOnlyOnTheJdkKernelApplicationAdapterAndSpringWeb`
6. `infrastructureDependsOnlyOnTheJdkKernelDomainApplicationInfrastructureAndSpringJdbc`
7. `bootstrapClassDependsOnlyOnTheJdkSpringBootAndCompositionRoot`
8. `applicationAndAdapterNeverDependOnInfrastructure`
9. `dependenciesFollowTheLayerAndContextPolicy`
10. `allMainClassesUseDeclaredLayerAndContextPackages`
11. `rootPackageHasExactlyOneSpringBootEntryPoint`
12. `publishedEventContractsAreImmutablePublicRecords`
13. `integrationAdaptersImplementAnApplicationPort`
14. `transactionsLiveOnlyOnPublicAppServiceMethodsThatNeedOne`
15. `modulesHaveNoCycles`
16. `contextGraphsHaveNoCycles`

没有 `allowEmptyShould(true)`。可选角色（事件、integration 适配器）的规则实现为“遍历全部类、只对目标角色执行”的 ArchCondition，因此不会因为当前没有事件/适配器而让规则空转或报空should。未知角色、根包外类由导入与角色测试捕获。

### 2.3 导入完整性

- 从根 POM 的 `<modules>` 读取模块；要求每个模块 `target/classes` 存在且至少有一个 main class。
- 直接 `importPaths` 这些目录（不依赖测试 classpath 扫描），并与文件系统 `/target/classes/*.class` 名称集合做精确相等。
- 这样在 Archetype integration test 的嵌套 `target/test-classes/...` 路径下仍然能检查所有模块。
- 旧方案只在 `importPackages` 后断言数量下限；现在漏读、包外类、模块遗漏都会失败。

### 2.4 Maven Enforcer 与模块边界

- `kernel` 不允许 Spring / SLF4J / Jackson / MyBatis / Commons / Guava / Hutool / 其它模块。
- `domain` 同上，且不允许 app/infrastructure/adapter/start。
- `app` 不允许 infrastructure/adapter/start；`adapter` 不允许 infrastructure/start；`infrastructure` 不允许 adapter/start。
- 根 POM 禁止 Lombok，要求 JDK 17–27、Maven 3.9+。
- 依赖边界在 POM 预检，源码级越权由 ArchUnit 检查；**不是**只靠文档或 code review。

## 3. 验证证据

### 3.1 构建矩阵

| 场景 | JDK | Maven | 结果 |
|---|---|---|---|
| Archetype 源仓库 `clean verify` + 官方 archetype IT | 25.0.5.1 | 3.9.9 | BUILD SUCCESS；IT 生成的 `com.example.demo:demo` 通过全部 85 测试（含质量门） |
| Archetype 源仓库 `clean verify` + 官方 archetype IT | 17.0.21.1 | 3.9.9 | BUILD SUCCESS；同上 |
| `clean install` 到本机仓库 | 17.0.21.1 | 3.9.9 | BUILD SUCCESS；安装 `org.smm.archetype:web-quick-start-domain-archetype:1.0.0` |
| 空目录生成 `com.acme.orders:acme-orders:0.0.1-SNAPSHOT` | 17.0.21.1 | 3.9.9 | BUILD SUCCESS；无旧坐标/旧包名/未替换占位符；85 测试通过（含质量门） |
| 同一生成项目用自带 wrapper 构建 | 25.0.5.1 | wrapper（3.10.2 分发） | BUILD SUCCESS；85 测试通过（含质量门） |
| 生成项目可执行 JAR HTTP 冒烟 | 17.0.21.1 | — | availability → checkout → pay → 重复 pay 409 全部符合 |

生成项目测试分布：kernel 1、domain 25、app 19、infrastructure 9（含 2 个外键检查）、adapter 9、start 22（16 条架构 + 6 条端到端），合计 85。

本机生成实测量：生成命令在完全空目录运行，不需要先有 POM；`-DarchetypeCatalog=local` 不是必需（显式 GAV 即可），只是减少远程 catalog 警告。

### 3.2 反向验证（证明规则会拦）

在最终生成项目 `acme-orders` 的临时副本里故意加入绕过代码（未提交）：

- `domain.payment.Payment` 引用 `domain.order.OrderId`，`domain.order.OrderPaymentBridge` 反向引用 `Payment` → context 无环与角色策略失败。
- `app.order.CrossContextLeak` 引用 `domain.inventory.Stock` → 角色策略失败。
- `adapter.order.DomainLeakController` 引用 `domain.order.Order` → adapter 白名单与角色策略失败。
- `app.order.SneakyAppService.execute()` 为 public 实例方法但无 `@Transactional` → 事务规则失败。
- `infrastructure.order.CrossAppInfrastructure` 引用 `app.inventory.InventoryAppService` → 普通 infrastructure 的上下文策略失败。
- 另一个副本加入 `com.other.Outside`（不在根包） → 未声明角色断言失败。

该次运行：`ArchitectureTest` 16 条中 4 条失败，角色策略报告 11 处违规；其余模块不因这些合成类而跳过检查。

## 4. Maven Archetype 符合性

### 4.1 标准结构（已满足）

- 根工程 `packaging=maven-archetype`，artifactId 为 `web-quick-start-domain-archetype`。
- `src/main/resources/META-INF/maven/archetype-metadata.xml` 声明 6 个模块和文件集。
- `src/main/resources/archetype-resources/` 保存模板；`src/test/resources/projects/basic/` 是官方 Archetype IT（`goal.txt=verify` + `verify.groovy`）。
- 生成项目从模板获得完整多模块结构，而不是复制本机目录。

### 4.2 多模块实测要点

这些是子代理在独立临时目录实测出的结论，已用于模板：

- Java 包路径 token 必须是 **`__packageInPathFormat__`**，不是 `__package__`；后者只会生成一个带点的单层目录。
- 在模块上下文中，`${artifactId}` 会变成模块 id；子模块的 parent 必须写 `${rootArtifactId}`，否则生成出错误父坐标。
- 根 fileset 必须用 `<directory></directory>`，写 `.` 不匹配根文件。
- `.gitignore` 之类的文件即使已复制到 `target/classes`，`archetype:jar` 仍默认排除；必须给 `maven-archetype-plugin` 配 `useDefaultExcludes=false`。
- `mvnw`、`.github`、`.gitignore` 必须走 `filtered=false` 文件集，避免 `${JAVA_HOME-}`、`${{ github.workspace }}` 被 Velocity 改写。
- 官方 `create-from-project` 在本仓库当前的“自有多个模块名”形状下生成的模板把子模块 artifactId 都写成 `${artifactId}`，并会带入 `.openidea`；因此没有直接使用它，而是手写标准元数据并做生成实测。

### 4.3 仓库形态的取舍

仓库本体现在是 Archetype 源，不再直接 `./mvnw -pl start spring-boot:run`。示例 app 与 85 个测试位于 `archetype-resources`，通过 IT 或生成后的项目验证。这是标准 archetype 仓库的形态；代价是不能在仓库根直接运行示例，收益是生成物与测试使用同一份模板，不会产生“模板/示例”双份漂移。

## 5. 环境可移植性

- 模板中不含 `D:\...`、本机 `.m2` 路径、settings/mirror、用户名或临时目录。
- 根包、groupId、artifactId、version、模块 parent、Java 路径全部参数化；生成到 `com.acme.orders` 后检索旧坐标/占位符为 0。
- 生成项目自带 wrapper、`.gitignore`、CI、模块 POM；`mvnw.cmd` 在 JDK 25 下实际运行成功。
- 生成命令要求本机有 Maven 与 JDK 17+；生成后的构建只要求 JDK 17+ 与网络（或已有依赖缓存）。
- 本机安装只在当前用户的 `~/.m2/repository/org/smm/archetype/web-quick-start-domain-archetype/1.0.0/`；别的机器需从本仓库 `mvn install`，或把该 artifact 发布到 Maven 仓库（未做）。
- 支持域是 JDK 17–27、Maven 3.9+；这不是“任意 Java”。没有验证的版本不应对外承诺。

## 6. 质量门与治理状态

### 6.1 已落地的本地质量门（2026-12-27 追加）

| 模块 | JaCoCo 行覆盖下限 | PITest |
|---|---|---|
| kernel | 100% | — |
| domain | 90% | 变异分数 ≥90%，测试覆盖 ≥90% |
| app | 90% | 变异分数 ≥90%，测试覆盖 ≥90% |
| infrastructure | 85% | — |
| adapter | 90% | — |
| start | 不设（启动/测试层） | — |

- 质量门绑定在 `verify`：各模块 JaCoCo `prepare-agent` + `report` + `check`；domain/app 的 PITest（JUnit 5 插件）最后运行。生成项目 JDK 17 与 25 均通过（domain 67/67 mutations、app 42/42 mutations，均 100%；行覆盖 kernel 100%、domain 95.5%、app 93.4%、infrastructure 85.1%、adapter 94.1%，均为追加测试后的测量值）。
- 反证 1：生成副本删除 `OrderTest` 后，JaCoCo 报 `lines covered ratio is 0.66, but expected minimum is 0.90`，`BUILD FAILURE`。
- 反证 2：同一副本把 JaCoCo 阈值临时降为 0 后，PITest 报 `Mutation score of 76 is below threshold of 90`，`BUILD FAILURE`。
- 反证 3：在生成副本的 `db/schema.sql` 末尾加一个外键后，`SchemaForeignKeysTest` 失败；它的样例外键测试同时证明检测器能识别约束。
- SQL 规则是**禁止一切外键**，不是按上下文识别后只禁跨上下文外键；上下文关系必须通过应用层 ID 维护。
- PITest 只变异 `domain` 与 `app`；infrastructure/adapter 由行覆盖 + H2/MockMvc 行为测试负责，start 不计入行覆盖。

### 6.2 仍然不能算已解决的问题

1. **CODEOWNERS 审阅尚未强制**：分支保护已要求 PR、CI 和线性历史，`enforce_admins=true`；但 `require_code_owner_reviews=false`，因为唯一维护者无法批准自己的 PR。增加第二维护者后，应把 `required_approving_review_count` 调到 1 并开启 code owner review。
2. **管理员/仓库所有者仍可改保护设置**：这不是技术规则能防的；需要组织级 owner 分离或更严格的人员权限。当前 GitHub 实测配置：required checks `verify (17)`、`verify (25)`，strict，PR required，required approvals 0，管理员也受保护，强推/删除禁止，linear history 与 conversation resolution 开启。
3. **skip 参数存在于本地**：`-DskipTests`、`-Djacoco.skip`、`-Dpitest.skip` 是 Maven 的合法参数；本地规则不能阻止使用。现在 `main` 要求 PR 和 `verify (17)/(25)` 成功，能挡住“带 skip 直接合入”的常规路径，但能改 CI/保护设置的人仍可绕过。
4. **数据库规则边界**：禁止 FK 是在 SQL 测试中加载生产 `schema.sql` 检查，不检查外部数据库/手工变更。
5. **没有验证所有 JDK/Maven 组合**：未测 JDK 18–24、26–27；未测 Maven 3.6.3 及其它版本。
6. **没有发布到共享 Maven 仓库**：目前只安装到本机。
7. **除上述阈值外，没有其他质量阈值**（例如分支付费、PIT 定时上限）；当前只落上述行覆盖 + mutation 分数。

因此，当前已达成的标准是：**本机可生成、可构建、本地质量门严格且业务无关；远端 main 要求 PR 和两个 CI 矩阵检查，管理员也受保护**。仍不能声称“对持有管理员令牌、可修改仓库设置的 AI 绝对不可绕过”，也不能声称“CODEOWNERS 审批已强制”；这两项需要第二个维护者/组织级人员权限治理。

## 7. 参考

- [Maven Archetype Plugin](https://maven.apache.org/archetype/maven-archetype-plugin/)
- [Guide to Testing Archetypes](https://maven.apache.org/guides/mini/guide-testing-archetypes.html)
- [Archetype Descriptor](https://maven.apache.org/archetype/archetype-models/archetype-descriptor/archetype-descriptor.html)
- [Guide to Working with Multiple Modules](https://maven.apache.org/guides/mini/guide-multiple-modules.html)
- [Spring Boot System Requirements](https://docs.spring.io/spring-boot/system-requirements.html)