# 约束是否足够：web-quick-start-domain 独立调研/评审报告

> 自包含说明：本报告只依赖仓库内真实文件与本次实测结果即可继续修改；所有 `file:line` 均以本地 `main` 的 `cfc39e1`（`cfc39e113bb549f38481d05005bb438061640c24`）工作树为准，本次评审没有修改任何 tracked 源码、测试、POM 或其它文档。

- **评审日期**：2026-12-27（Asia/Shanghai）
- **评审对象**：`D:\Users\Administrator\Documents\code\web-quick-start-domain`，本地 `main` = `cfc39e1`（`feat: add three DDD cross-context interaction templates`），上一提交 `cf401d1` 为脚手架重写。
- **本地验证环境**：JDK 25.0.5.1（Oracle）、Maven 3.9.9、Windows；`mvn -B verify` 结果见 §2.5。
- **仓库外状态**：GitHub 设置和远端分支是单独的时间点快照（§2.4、P0-3）；它们不在版本控制内，可能变化。

## 0. 一句话 verdict

**作为「有人审阅、以 `mvn verify` 为提交门槛」的 DDD-lite 起步骨架，这套约束够用且方向正确；作为「AI 主导开发、由 AI 自己维护约束」的地基，当前还不够——必须先补通用上下文规则、收紧 adapter/事务边界、把 CI 变成真正的服务端闸门，并修好导入完整性阈值。**

一句话展开：现有 10 条 ArchUnit、5 个模块的 POM Enforcer、61 个测试都是真实有效且当前全绿的；但其中多条规则只保护 `order`/`inventory` 这个已知点对，adapter 白名单允许整个 `domain`，导入下限 30 对 45 个实际类，且当前 `main` 尚未推到远端，远端没有分支保护、没有 ruleset、没有 required status check，新的 CI 文件在远端还不存在。

## 1. 结论摘要（压缩上下文后先看这里）

| 维度 | 现状判断 | 结论 |
|---|---|---|
| 模块方向与分层 | `verify` 全绿；domain 无 Spring 依赖；app/adapter 不能依赖 infrastructure；ArchUnit 白名单按层限制 | **强，已落地** |
| 跨上下文通用性 | 跨上下文规则基本写死 `order`/`inventory`；实测合成 `payment` 与 `order` 形成循环仍 10 条全绿 | **弱，P0** |
| Adapter / 事务边界 | adapter 白名单含 `..domain..`，可引用 `OrderRepository`；adapter 的编译类路径有 `spring-tx`；没有「@Transactional 只能在 app」的规则 | **弱，P0/P1** |
| 跨上下文实际绕过面 | `app.checkout` 可依赖 `domain.order`，`app.inventory` 可依赖非事件的 `domain.order`，`infrastructure.order/inventory` 可调用任意 app 服务 | **中弱，P1** |
| 导入完整性 | 实际 45 个顶层 main 类，断言 `>= 30`，留 15 个类的余量；只导入 `org.smm.archetype`；4 个 sentinel 不覆盖 app/infrastructure/start | **有缺口，P1** |
| 交付闸门 | 本地 `verify` 能跑；但当前本地 main 比 origin/main 领先 2 个提交；远端 main 上没有该 workflow，branch protection 未开启、rulesets 为空、无 CODEOWNERS | **最弱，P0（需要人工/外部设置）** |
| 行为测试 / 防退化 | 61 个测试全部通过，包含 H2 全链路、回滚、监听器失败回滚；没有覆盖率/变异门槛 | **良好但非量化，P2** |
| 文档规则 | README/AGENTS/architecture 写得清楚，但「adapter 只调 AppService」「@Transactional 只在 app」「写只走 /api/checkouts」「app.inventory 只依赖 domain.order.event」等未被机器完整执行 | **只能算建议/半强制，需按本文补齐或降级措辞** |

**总体判断**：作为起点可以放心让 AI 在**有人审阅 + 先修 P0** 的前提下开发；不建议把 AI 的自主提交直接合入 main，也不建议只靠 `AGENTS.md` 约束。修复优先级见 §4。

## 2. 当前约束清单（全量盘点）

### 2.1 Maven Enforcer（构建期，根 POM 与各模块 POM）

根 `pom.xml:90-95` 的 `requireJavaVersion [25,)`、`requireMavenVersion [3.9,)`，以及 `pom.xml:96-100` 的 `bannedDependencies`（Lombok）通过父 POM 插件执行被继承；本次 `mvn -pl domain help:effective-pom` 实测 domain 同时包含 `enforce-baseline` 与 `enforce-domain-purity` 两个 execution。

| 编号 | 约束 | 位置 | 实际能拦什么 | 拦不住什么 |
|---|---|---|---|---|
| E1 | JDK ≥ 25、Maven ≥ 3.9 | `pom.xml:33, 90-95` | 运行 Maven verify 时 JDK/Maven 版本不满足即失败（本次本机 25.0.5.1 / 3.9.9 通过） | 精确 JDK 补丁版本；绕过 Maven 直接提交/运行；`-Denforcer.skip` 等显式跳过 |
| E2 | 禁 Lombok 依赖 | 根 `pom.xml:96-100`（`org.projectlombok:*`） | 依赖图中有 Lombok（`bannedDependencies` 默认 `searchTransitive=true`，官方文档已核对）即失败；不依赖 ArchUnit 扫描 | 手工拷入源码/不经过 Maven 的类路径；被显式跳过的构建；无法识别源码级但未进字节码的其它注解处理器 |
| E3 | domain 禁用指定三方依赖 | `domain/pom.xml:43-55`：`org.springframework*`、`org.slf4j`、`com.fasterxml.jackson*`、`tools.jackson*`、`org.mybatis*`、`com.baomidou`、`org.apache.commons`、`com.google.guava`、`cn.hutool` | 这些 groupId 进入 domain 依赖图即失败；与 ArchUnit 的字节码白名单互补 | 列表之外的库（例如其它日志/JSON/HTTP 库）Maven 层不拦（但若进入 domain 主字节码，ArchUnit A1 会拦）；任何 JDK 包（见 P2-1） |
| E4 | app 不得依赖 infrastructure / adapter / start | `app/pom.xml:36-42` | Maven 依赖层面禁止 `org.smm.archetype:infrastructure/adapter/start` | 不约束 app 源码 import 的具体包（由 ArchUnit A2/A5 补）；不能拦新模块（P0-1） |
| E5 | adapter 不得依赖 infrastructure / start | `adapter/pom.xml:35-40` | 禁止 adapter 的 infra/start 构件依赖 | adapter 可以合法依赖 domain（`adapter/pom.xml:19`）和任意 app 模块，ArchUnit 又放行 `..domain..`，这是 P0-2 的根因之一 |
| E6 | infrastructure 不得依赖 adapter / start | `infrastructure/pom.xml:38-42` | 禁止 infra 的 adapter/start 构件依赖 | 允许依赖 app（为 InventoryGatewayAdapter 设计，`infrastructure/pom.xml:20`）；但规则没限制只有 `infrastructure.checkout` 能用 app（见 P1-3） |

> 结论：Enforcer 是有效的**构件级**防线，但它只看到依赖声明，不看到同构件/跨层源码里的具体引用；不能替代 ArchUnit 的包级规则，也不能自动阻止未覆盖的新上下文。

### 2.2 ArchUnit 的 10 条规则（`start/src/test/java/org/smm/archetype/ArchitectureTest.java`）

测试类：`ArchitectureTest.java:23-126`。`@BeforeAll importClasses()` 在 `ArchitectureTest.java:27-41`；10 个 `@Test` 方法如下。所有规则只检查 `imported`，而不是全仓库任意类（导入范围见 §2.3）。

| # | 规则（方法名） | 位置 | 实际能拦什么 | 拦不住什么 |
|---|---|---|---|---|
| A1 | `domainDependsOnlyOnTheJdkAndItself` | `ArchitectureTest.java:43-48` | domain 的类只能依赖 `java..` 和 `..domain..`；Spring/三方库进入 domain 主字节码即失败 | `java..` 里包括 `java.sql`、`java.net.http`、`java.nio.file`、`java.util.logging` 等基础设施型 JDK API（P2-1）；`..domain..` 匹配所有含 `domain` 段的包而不只是自身上下文 |
| A2 | `appDependsOnlyOnDomainAndSpringAnnotations` | `ArchitectureTest.java:50-56` | app 只能依赖 `java..`、`..app..`、`..domain..`、`org.springframework..` | 允许任意 Spring 子项目（web/jdbc 等）而不只是注解；不阻止 app 各上下文之间除显式点对外的依赖；`app.order → domain.inventory` 由 A8 单独管，`app.checkout → domain.order` 无规则（P1-3） |
| A3 | `adapterDependsOnlyOnApplicationAndSpringWeb` | `ArchitectureTest.java:58-65` | adapter 只能依赖 `java..`、`..adapter..`、`..app..`、`..domain..`、`org.springframework..`、`jakarta..` | **允许 `..domain..`**：adapter 可以直接引用/注入 `OrderRepository`、`Order` 等 domain 对象（P0-2，合成类已验证）；也允许任意 app 子包，不限制 adapter.order 调 app.inventory；不限制 `@Transactional` |
| A4 | `infrastructureDependsOnlyOnDomainAppAndSpringJdbc` | `ArchitectureTest.java:67-74` | infra 只能依赖 `java..`、`..infrastructure..`、`..domain..`、`..app..`、`org.springframework..` | 不能阻止 `infrastructure.order/inventory` 调用任意 app 服务（P1-3）；不能阻止 infra 使用事务管理器/HTTP（只由架构文档说「不负责」） |
| A5 | `applicationAndAdapterNeverDependOnInfrastructure` | `ArchitectureTest.java:76-81` | app/adapter 的类不得依赖 `..infrastructure..`；与 E4/E5 互补 | 只针对 infrastructure；对 adapter→domain/app 的绕过无作用 |
| A6 | `domainIsNotTransactional` | `ArchitectureTest.java:83-88` | domain 的**类级** `@Transactional` 注解会被拦（实际 domain 无 spring-tx 依赖，正常构建也编译不过） | 只检查类级注解，不检查方法级注解；不约束 adapter/infrastructure/app 的事务位置（P1-2）；不检查 `TransactionTemplate` 等编程式事务 |
| A7 | `domainContextsDoNotDependOnEachOther` | `ArchitectureTest.java:90-98` | 只针对 `domain.order` 与 `domain.inventory` 的**双向**依赖，各一条 `noClasses` | 对第三个上下文（如 `payment`）完全无效；对 `order ↔ payment` 的循环、单向依赖都无效；只查直接字节码依赖、不查上下文级循环（P0-1，合成类已验证） |
| A8 | `orderAndInventoryDoNotCallEachOtherDirectly` | `ArchitectureTest.java:100-108` | `app.order` 不得依赖 `app.inventory`/`domain.inventory`；`app.inventory` 不得依赖 `app.order` | `app.inventory → domain.order` 完全放行（除事件外可引用 `Order`/`OrderRepository`）；`app.order → app.order` 自身当然放行；新 app 上下文不受保护；`app.checkout → domain.order` 也不在这里（P1-3） |
| A9 | `checkoutIsTheOnlyCrossContextOrchestrator` | `ArchitectureTest.java:110-118` | `app.checkout` 不得依赖 `app.inventory`/`domain.inventory`；`app.order`/`app.inventory` 不得依赖 `app.checkout` | 名字比实际更强：**允许 `app.checkout → domain.order`（含 `OrderRepository`）**；不禁止 adapter.order 直接调 app.inventory 或写订单；对新增 payment 等无通用规则（合成 checkout→OrderRepository 已验证） |
| A10 | `modulesHaveNoCycles` | `ArchitectureTest.java:120-125` | `org.smm.archetype.(*)..` 仅按第一层段（`domain`/`app`/`adapter`/`infrastructure`）切片的**模块级**循环 | 只看顶级模块，看不到 `domain.order ↔ domain.payment` 或 `app.checkout ↔ app.payment` 这种上下文级循环；合成 `order ↔ payment` 通过本条（P0-1，已验证） |

### 2.3 导入、sentinel 与「防空规则」断言（`ArchitectureTest.java:27-41`）

实际代码：

```java
// ArchitectureTest.java:29-40（节选）
imported = new ClassFileImporter()
        .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
        .importPackages("org.smm.archetype");
assertThat(imported.size())
        .as("architecture classes imported (did a module drop off the classpath?)")
        .isGreaterThanOrEqualTo(30);
assertThat(imported.get(Order.class)).as("domain.order sentinel").isNotNull();
assertThat(imported.get(Stock.class)).as("domain.inventory sentinel").isNotNull();
assertThat(imported.get(OrderController.class)).as("adapter.order sentinel").isNotNull();
assertThat(imported.get(CheckoutController.class)).as("adapter.checkout sentinel").isNotNull();
```

| 检查 | 位置 | 实测 / 能拦什么 | 拦不住什么 |
|---|---|---|---|
| 只导入 `org.smm.archetype` 包、排除测试 | `ArchitectureTest.java:29-31` | 当前导入 45 个顶层 main 类（独立 ArchUnit 小实验 `imported.size=45`，与 `target/classes` 统计一致）；测试类不进入规则检查（测试里的 domain 引用不受 A1-A10 限制） | `com.acme.*` 等根包外的类**完全不被导入**（合成 `com.acme.outside.OutsideService` 编译后在 `imported` 中查不到）；新模块若不在 `start` 的测试类路径也不会被导入；根包改名时需人工同步 |
| 导入数量下限 `>= 30` | `ArchitectureTest.java:34-36` | 当前 45 类；即使漏 15 个顶层 main 类，数量断言仍会通过（但其它基于空 `should` 的规则或 sentinel 可能先失败） | 漏 15 个以内且不是 sentinel、不同时把某个规则目标包清空的类，10 条规则可全绿；类文件读取异常（ArchUnit 只 WARN）造成少导入几类也可能不触发数量失败；阈值不会随代码增长自动变紧 |
| 4 个 sentinel：`Order`、`Stock`、`OrderController`、`CheckoutController` | `ArchitectureTest.java:37-40` | 分别兜住 domain.order、domain.inventory、adapter.order、adapter.checkout 四处的类存在；它们缺失时测试失败 | 没有 app、infrastructure、start 的 sentinel；没有逐个上下文（如 InventoryAppService/JdbcOrderRepository/ArchetypeApplication）的锚点；只证明某个类被导入，不证明每个类都被每条规则检查 |
| 无 `allowEmptyShould(true)`、仓库无 `archunit.properties` | grep 结果只命中 README/AGENTS/docs 文字，无 Java/属性文件 | 当前 should 目标为空时 ArchUnit 默认失败（官方文档：默认失败，`allowEmptyShould(true)` 或全局 `archRule.failOnEmptyShould=false` 才放行）；当前确实没有关闭 | 任何能改测试资源的人可以新增 `archunit.properties`（ArchUnit 官方支持）全局关闭空 should 检查；也可直接改 `ArchitectureTest`、放宽阈值；这属于护栏文件自身缺少保护的问题 |
| ArchUnit 1.5.1 读类失败行为 | 版本见根 `pom.xml:32`；源码核对 `ClassFileProcessor.java:65-74`（ArchUnit v1.5.1 sources） | 读取/解析某个 class 抛异常时 catch 后 `LOG.warn("Couldn't import class from ...", e)` 并继续；不会让测试自动失败 | 读取失败类数不超过阈值余量时，数量断言仍可过；所以 `verify` 绿不等价于每个 class 都被检查。文档说「只 WARN」是对的，但拦它的唯一手段是导入数量/完整性断言，而当前阈值偏松 |

### 2.4 CI、服务端强制与当前远端状态

仓库内唯一 CI 文件 `.github/workflows/ci.yml`：

```yaml
# .github/workflows/ci.yml:1-18（全文）
name: ci
on:
  push:
  pull_request:
jobs:
  verify:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: 25
          cache: maven
      - name: Verify (tests + ArchUnit + Enforcer)
        run: bash ./mvnw -B verify
```

- **仓库内能确认的**：只有这个 workflow；无 CODEOWNERS、无生效的本地 git hook（`.git/hooks` 仅有 `*.sample`）、无 pre-commit 配置、无其它 CI 配置（文件枚举与 `.git/hooks` 核对）。workflow 在 push 和 PR 时触发，运行 `bash ./mvnw -B verify`；它本身不会阻止直接 push 到 main。
- **单从版本库不可判定的**：GitHub 上是否开启 branch protection / ruleset、是否把 `verify` 设为 required status check、是否有 CODEOWNERS 评审要求、是否有管理员绕过权限。这些是仓库外设置，仓库文件无法证明。
- **本次额外的只读实测（2026-12-27，通过已登录 `gh`，账号即仓库 owner；不是版本库内容，可能随后变化）**：
  - `git status -sb`：`## main...origin/main [ahead 2]`，即包含 `cfc39e1` 和 `cf401d1` 的两个本地提交尚未推到 `origin/main`；GitHub API 查询远端 `main` 为 `7ddf793aaf6117289c4e8e673250280e29ca0536`（`去除version版本控制`，2026-02-19）。
  - 远端 `main` 上没有 `.github/workflows/ci.yml`（`GET /contents/.github/workflows/ci.yml?ref=main` 返回 404）；Actions 处于启用（`actions/permissions.enabled=true`，`allowed_actions=all`，`sha_pinning_required=false`），但 workflow 列表和最近运行列表均为空。
  - `GET repos/LeoNardo-LB/web-quick-start-domain/branches/main` 返回 `protected=false`、`protection.enabled=false`、`required_status_checks.checks=[]`、`contexts=[]`、`enforcement_level="off"`；`GET .../branches/main/protection` 返回 404 `Branch not protected`。
  - `GET .../rulesets` 返回 `[]`；`GET .../rules/branches/main`（effective rules）为空。仓库里也不存在 `.github/CODEOWNERS`、根 `CODEOWNERS`、`docs/CODEOWNERS`（本地与远端 contents 查询均无）。
- **结论**：就评审当时的外部状态而言，当前仓库没有任何服务端强制；新的 CI 文件还不在远端 main 上，所以连「push 后 CI 自动跑」对当前 `cfc39e1` 都尚未发生。合并/推送后请重新运行 §6 的核对命令，不要把这个时间点快照当成永久事实。

### 2.5 自动测试（`mvn -B verify` 实测）

本次运行命令：`$env:JAVA_HOME='C:\Program Files\Java\jdk-25.0.5.1'; mvn -B verify`（工作目录为仓库根）。结果：`BUILD SUCCESS`，Maven Reactor 5 个模块全部 SUCCESS，surefire 合计 **61 tests, 0 failures, 0 errors, 0 skipped**（`start` 模块 16 个测试，含 ArchitectureTest 10 个、CheckoutFlowTest 6 个）。各模块计数：

| 模块 | 测试类（数量） | 小计 |
|---|---|---|
| domain | `OrderTest`(6)、`MoneyTest`(2)、`StockTest`(4)、`StockReservationTest`(3) | 15 |
| app | `OrderAppServiceTest`(5)、`InventoryAppServiceTest`(6)、`CheckoutAppServiceTest`(3) | 14 |
| infrastructure | `JdbcOrderRepositoryTest`(3)、`JdbcInventoryRepositoryTest`(4) | 7 |
| adapter | `OrderControllerTest`(3)、`CheckoutControllerTest`(6) | 9 |
| start | `ArchitectureTest`(10)、`CheckoutFlowTest`(6) | 16 |
| **合计** | | **61** |

这些测试实际保护了什么：domain 聚合/值对象不变量与状态机；app 用例；H2 + `schema.sql`/`data.sql` 真 SQL 映射；MockMvc HTTP 状态/JSON；`CheckoutFlowTest` 的 6 条全链路（Gateway 翻译、编排建单并预占、库存不足整单回滚、支付事件确认、取消事件释放、监听器失败回滚订单支付）。它们没有、也不能替代包级依赖约束；没有覆盖率或变异测试门槛（见 P2-2）。

### 2.6 文档中写明的规则（非机器强制的部分要单独看）

`AGENTS.md` 与 `docs/architecture.md` 里的规则并非都已被机器执行，逐条对照：

| 文档要求 | 位置 | 机器强制情况 |
|---|---|---|
| 改完必须 `./mvnw -q verify`，失败改代码不能删规则/跳过 Enforcer | `AGENTS.md:7` | 只是流程要求；本地无生效 hook（仅 `.sample`），CI 仅在推送后且当前远端未启用；`-Denforcer.skip`、手动改测试等都能绕过 |
| domain 只允许 JDK 和 domain 自己；order/inventory 互不依赖 | `AGENTS.md:9`、`docs/architecture.md:65-66` | E3 + A1、A7；但 A7 只覆盖 order/inventory 点对，A1 允许全部 `java..`（P0-1/P2-1） |
| 跨上下文只三种方式；不 import 别人 domain 对象、不直接点别人 Repository、不共享数据库外键 | `AGENTS.md:10`、`docs/architecture.md:11` | 部分强制：只靠 A7/A8/A9 的点对规则；无通用规则；adapter→domain、checkout→domain.order、inventory→domain.order(非事件)、infra→任意 app 都能通过（P0-2/P1-3）；数据库外键没有机器检查（当前 `schema.sql:10` 注释明示 No FK to orders，表定义也确无外键，但只是约定） |
| `app.inventory` 只依赖 `domain.order.event` 的事件契约 | `AGENTS.md:11` | **不准确/未强制**：事件 record 的访问器返回 `domain.order.OrderId`（`OrderPaid.java:4,7`、`OrderCancelled.java:4,7`），listener 调用 `orderId().toString()`，因此真实依赖包含 `domain.order.OrderId`；A8 只禁 `app.order`，不限制 `domain.order`。修复片段见 P1-3（必须允许 `OrderId`） |
| adapter 只调 app 的 AppService；app/adapter 不 import infrastructure | `AGENTS.md:12` | 后半有 A5 + E4/E5；前半（adapter 只调 AppService / 只能调 app）**没有**机器规则，A3 反而允许 domain（P0-2） |
| `@Transactional` 只加在 app 的 public 用例方法上；domain 无事务、无日志 | `AGENTS.md:13`、`docs/architecture.md:44,73` | A6 只拦 domain 类级 `@Transactional`；没有「只能在 app」「只能 public 方法」「app 用例必须有」规则；当前代码恰好全部在 app 方法上（14 处，见 P1-2） |
| 加业务逻辑先想领域；端口接口放 domain 或调用方 app；实现放 infrastructure；不要 Controller/Repository 写规则 | `AGENTS.md:14`、`docs/architecture.md:30-36` | 不能由依赖规则完全验证；A1-A4 只限制依赖方向，不限制「在哪里写业务规则」 |
| 写操作只走 `/api/checkouts`，`/api/orders` 只读 | `README.md:37`、`OrderController.java:9-11` | 当前 `OrderController` 确实只有 `@GetMapping`，但无 ArchUnit/契约测试禁止以后加 `POST`；给 `OrderController` 增加写方法调用 `OrderAppService.create` 仍可通过现有 10 条规则（静态分析结论，未运行该合成场景） |
| 新跨上下文依赖要同时更新 `ArchitectureTest` | `AGENTS.md:33`、`docs/architecture.md:124-127` | 依赖人的流程规则，不是自动约束；AI 可以只改代码不加规则，构建仍绿 |

## 3. 缺口清单（P0 / P1 / P2）

> 优先级定义：**P0** = 在让 AI 自主提交前必须补/确认；**P1** = 高价值，应在同一轮加固中完成；**P2** = 明确改进项，可在 P0/P1 后做。每条都给出真实证据、对 AI 主导开发的风险、以及可落地的补法。

### P0-1 新增上下文无通用依赖规则，上下文级循环无检查（order/inventory 硬编码）

**证据（file:line + 实测）**

- `ArchitectureTest.java:90-98` 的 domain 互斥只写死 `domain.order` 与 `domain.inventory`；`ArchitectureTest.java:100-118` 的 app 规则同样写死 `order`/`inventory`/`checkout`。唯一通用的是 `ArchitectureTest.java:120-125`，但切片是 `org.smm.archetype.(*)..`，只到 `domain`/`app` 这一层。
- 实测（临时目录合成类，未提交进仓库，加入 `ArchUnit` 导入类路径，用与 `ArchitectureTest` 相同的导入/规则语义执行）：新增 `domain.payment.Payment`（引用 `domain.order.OrderId` 和 `java.sql.Connection`）、`domain.order.OrderPaymentBridge`（引用 `Payment`，形成 `order ↔ payment` 域循环）、`app.checkout.SneakyCheckoutUsesOrderRepo`（引用 `OrderRepository`）、`app.inventory.SneakyInventoryUseCase`（引用 `Order`/`OrderRepository`）、`adapter.order.SneakyOrderWriteController`（引用 `OrderRepository` + `Transactional`）、`infrastructure.order.SneakyInfraOrchestrator`（引用 `InventoryAppService`/`OrderAppService`）后：`imported.size=51`（原 45 + 6 个包内合成类；另 1 个 `com.acme.outside.OutsideService` 不在导入范围），**当前 10 条规则的全部组成子句均 PASS**（含 A7、A8、A9、A10）；4 个 sentinel 仍在、`51 >= 30`，所以导入断言也满足。
- 对比：在同一合成集合上，建议规则 `slices().matching("org.smm.archetype.domain.(*)..").should().notDependOnEachOther()` FAIL（`Slice order depends on Slice payment` / 反向），`slices().matching("org.smm.archetype.(*).(*)..").should().beFreeOfCycles()` FAIL（`Cycle detected: Slice domain - order -> Slice domain - payment -> Slice domain - order`）。两条建议规则在未加合成类的当前 45 类上均 PASS。

**为什么对 AI 主导开发有风险**

- AI 最可能做的扩展就是加新上下文（payment/refund/shipping）。当前所有「不要跨上下文」的强规则都是对旧点对的特判：新上下文之间可以互相 import、形成循环、直接引用对方聚合/仓储，CI 照样绿。
- 即使新上下文只与 order/inventory 单向耦合，A7/A8 也不会拦住；AI 的局部重构（移动类、加网关捷径）可能被无意保留。
- 上下文级循环在 UML/DDD 上通常意味着边界失效，而 A10 只按顶层模块看，给不了提前告警。

**怎么补（已在当前类上实测 PASS，并已用合成循环类验证 FAIL）**

把 `ArchitectureTest.java:90-98` 的两条 `noClasses()` 替换为通用切片规则，并补一条上下文级无环规则：

```java
// 需要：import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

@Test
void domainContextsDoNotDependOnEachOther() {
    slices().matching("org.smm.archetype.domain.(*)..")
            .should().notDependOnEachOther()
            .check(imported);
}

@Test
void contextSlicesMustBeFreeOfCycles() {
    slices().matching("org.smm.archetype.(*).(*)..")
            .should().beFreeOfCycles()
            .check(imported);
}
```

- 第一条对当前/未来每个 `domain.<上下文>` 都生效；比 A7 更严格（也禁单向依赖），与 `AGENTS.md:10`「不 import 别人的 domain 对象」一致；当前 `order`/`inventory` 实测通过。
- 第二条覆盖 `domain.order`、`app.order`、`adapter.order`、`infrastructure.order` 这类「层 + 上下文」切片之间的环；当前 45 类通过，合成 `order ↔ payment` 被拦。它只拦**环**，不拦单向的 app 上下文依赖——`app.checkout → app.order` 是合法编排，所以不能把 `app.(*)..notDependOnEachOther()` 直接套上；如果要强制 app 上下文白名单，需要维护允许列表或自定义 `ArchCondition`（可后续按需加）。
- 新增 app 上下文仍建议在 `AGENTS.md` 模板里要求显式补点对规则（或实现白名单机制）；至少 domain 层现在不再是点对保护。

### P0-2 Adapter 可绕过 app 直连 domain/Repository，且 adapter 的上下文/事务边界无规则

**证据（file:line + 实测）**

- `ArchitectureTest.java:58-65`：`adapterDependsOnlyOnApplicationAndSpringWeb` 的允许包包含 `"..domain.."`；`adapter/pom.xml:18-20` 显式依赖 `app`、`domain`、`spring-boot-starter-webmvc`。因此 adapter 的 main 代码可以 import `domain.order.OrderRepository`、`Order`、`Stock` 等，直接注入仓储或调用领域对象，完全绕过 app 用例层。
- `adapter/src/main/java/org/smm/archetype/adapter/common/ApiExceptionHandler.java:4` 目前是 adapter main 代码里唯一使用 `domain` 的地方（`DomainException`），说明收紧到 `org.smm.archetype.domain` 根包或单个异常类是可行的；`grep` 显示 adapter main 只有这一处 `org.smm.archetype.domain` import。
- 实测合成类 `org.smm.archetype.adapter.order.SneakyOrderWriteController`（`OrderRepository`/`Order` 字段 + 类级 `@Transactional`）可编译（adapter 的 compile classpath 上通过 app 传递到 `org.springframework:spring-tx:7.1.1:compile`，`mvn -pl adapter dependency:tree -Dincludes=org.springframework:spring-tx` 已核对），并且**当前 10 条规则仍全部 PASS**。应用收紧后的 adapter 规则则 FAIL（`Field ... has type ... OrderRepository`）。
- A3 还允许任意 `..app..`。因此 `adapter.order` 直接调用 `app.inventory.InventoryAppService` 或 `app.checkout.CheckoutAppService` 也不会被现有 10 条规则拦住；`OrderController` 目前只有 `@GetMapping`，但加一个写端点调用 `OrderAppService.create` 也能过现有依赖规则（无 HTTP 方法/路由层面的约束）。

**为什么对 AI 主导开发有风险**

- Controller 里直接注入 Repository 并用 `@Transactional` 是最常见的「AI 快速修 bug」捷径；编译、单元测试和现有 ArchUnit 全绿，但 app 层的用例事务、领域事件发布（如 `OrderAppService.pay/cancel` 发布 `OrderPaid`/`OrderCancelled` 后库存监听器才确认/释放）、编排规则都会被绕过，测试可能只覆盖 HTTP 参数校验而漏掉一致性。
- A3 的规则名 `...ApplicationAndSpringWeb` 给人「只依赖 app」的错觉，实际包含 `domain`；单看 `AGENTS.md:12` 的「adapter 只调 app 的 AppService」也不能替代机器检查。

**怎么补（已在当前 45 类上实测 PASS；合成 adapter 写法实测被 C3 拦下）**

把 adapter 白名单里的 `..domain..` 去掉，只留 domain 根包（当前只需要 `DomainException`）；再加 adapter 各上下文的调用限制：

```java
// 需要：import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
// 当前可只放行 org.smm.archetype.domain 根包的 DomainException（精确包名，不含子包）
classes().that().resideInAPackage("..adapter..")
        .should().onlyDependOnClassesThat().resideInAnyPackage(
                "java..", "..adapter..", "..app..", "org.springframework..",
                "jakarta..", "org.smm.archetype.domain")
        .check(imported);

noClasses().that().resideInAPackage("..adapter.order..")
        .should().dependOnClassesThat()
        .resideInAnyPackage("..app.inventory..", "..app.checkout..")
        .check(imported);

noClasses().that().resideInAPackage("..adapter.checkout..")
        .should().dependOnClassesThat().resideInAPackage("..app.inventory..")
        .check(imported);
```

- 第一条已实测：当前通过（adapter main 只依赖 `DomainException` 这一处 domain），合成 adapter 类 FAIL。若未来 adapter 确实需要领域只读 DTO，应逐个显式放行，而不是重新放开 `..domain..`。
- 后两条当前通过（未另造 adapter→app.inventory 合成类，但规则会按依赖匹配）；不要加「adapter.checkout 不得依赖 app.order」：当前 `CheckoutController.java:28` 调用 `view.order().id()`，真实依赖 `app.order.OrderView`，该规则在干净代码上就会失败（实测 C9b FAIL），所以只能按需限制 `app.inventory` 等真正的越界调用。
- 仍缺的：README 的「写操作只走 `/api/checkouts`」不是依赖规则可覆盖的（见 P1-3 末尾/§6 建议的单测）；如果团队坚持 `OrderController` 只读，应补 MockMvc/ArchUnit 注解检查，避免 AI 在 `adapter.order` 新增写端点。

### P0-3 约束的下游闸门目前未生效：当前 main 未推送，远端无 protection / rulesets / required checks

**证据（file:line + 仓库外实测，详见 §2.4）**

- `.github/workflows/ci.yml:1-18` 只在 push/PR 上触发 `bash ./mvnw -B verify`，没有让分支必须经过它；仓库里无 CODEOWNERS；`.git/hooks` 只有 `*.sample`，无生效 hook。
- 仓库文件本身无法判定 GitHub 设置；但本次只读查询（2026-12-27，`gh` 已登录仓库 owner）显示：本地 `## main...origin/main [ahead 2]`；远端 `main=7ddf793`；远端 main 没有 `.github/workflows/ci.yml`；`protected=false`；`rulesets=[]`；`rules/branches/main=[]`；Actions enabled 但 workflow/runs 列表为空。
- 也就是说，当前 `cfc39e1` 的 61 个测试与 10 条 ArchUnit 只在本次本地运行中证明过；远端既未运行该 workflow，也没有任何服务端规则阻止直接 push/force-push。

**为什么对 AI 主导开发有风险**

- 没有服务端 required check / 分支保护时，AI（或任何有写权限的自动化）可以直接推送不绿的提交到 main；本地 `AGENTS.md` 的「必须绿」只是提示，不是强制。
- 即使以后开启 required check，若 AI 代理有仓库写权限并直接 push 到未保护分支，或者能修改 `ArchitectureTest.java`/POM/workflow 后再 push，规则仍可被绕过——需要把护栏文件纳入 CODEOWNERS 并开启 code owner review。

**怎么补（服务端设置 + CODEOWNERS 示例）**

1. 先把当前 `main` 推送到远端；确认 GitHub Actions 上 `ci / verify`（job 名 `verify`）跑绿，并记下 check 名称。
2. 在 GitHub repo Settings → Branches / Rulesets 中为 `main` 配置（branch protection 或 ruleset 均可）：
   - Require a pull request before merging（建议至少 1 个审批）；
   - Require status checks to pass before merging → 必选 `verify`（按实际显示的 check 名选择）；
   - Require review from Code Owners（若启用 CODEOWNERS）；
   - Do not allow bypassing the above settings / Include administrators（若希望 owner 也受约束）；视团队需要禁止 force push、限制直接 push。
3. 加入 `CODEOWNERS`（下例仅为骨架；把所有者的 `@LeoNardo-LB` 换成真实团队/用户；CODEOWNERS 只有在 branch protection/ruleset 勾选 code owners review 时才生效，官方文档已核对）：

```text
# .github/CODEOWNERS（建议提交到仓库；这是治理文件，不是 ArchUnit 规则）
/.github/                  @LeoNardo-LB
/AGENTS.md                @LeoNardo-LB
/pom.xml                  @LeoNardo-LB
/**/pom.xml               @LeoNardo-LB
/start/src/test/          @LeoNardo-LB
/docs/architecture.md     @LeoNardo-LB
/docs/interaction-patterns.md @LeoNardo-LB
```

4. 验证命令（只读，不改变设置）：`gh api repos/<owner>/<repo>/branches/main --jq '{protected, protection}'`、`gh api repos/<owner>/<repo>/rules/branches/main`、`gh api repos/<owner>/<repo>/rulesets`；确认 `protected=true` 或 ruleset 生效，且 `verify` 在 required checks 内。

### P1-1 导入完整性检查偏松：下限 30 vs 实际 45，sentinel 不覆盖 app/infrastructure/start，根包外类不被导入

**证据（file:line + 实测）**

- `ArchitectureTest.java:29-40`：`withImportOption(DO_NOT_INCLUDE_TESTS)`、`importPackages("org.smm.archetype")`、`imported.size() >= 30`；4 个 sentinel 只有 `Order`、`Stock`、`OrderController`、`CheckoutController`。
- 本次统计（`mvn verify` 后枚举各模块 `target/classes` 下的顶层 `.class`，排除内部类 `$`）：domain 17、app 15、infrastructure 4、adapter 8、start 1，**合计 45**；测试均不在此范围（按 import option 排除）。当前无嵌套内部类的 main class。阈值 30 意味着 15 个顶层 main 类的余量；本次独立 ArchUnit 小实验对当前类得到 `imported.size=45`，与文件数一致。
- 合成 `com.acme.outside.OutsideService`（引用 `OrderId`）编译后，在 `importPackages("org.smm.archetype")` 的 `imported` 中 `contain("com.acme.outside.OutsideService")=false`；根包外类完全不受 A1-A10 约束。
- ArchUnit 1.5.1 sources：`ClassFileProcessor.java:65-74` 在异常时 `LOG.warn("Couldn't import class from ...", e)` 后继续循环，不抛错；所以类读失败可被数量断言吸收（若失败数在 15 的余量内）。
- ArchUnit 官方用户指南（v1.5.1，`010_Advanced_Configuration.adoc` 约 L158-L185）说明默认 `archRule.failOnEmptyShould=true`，可用每规则 `allowEmptyShould(true)` 或全局 `archunit.properties: archRule.failOnEmptyShould=false` 关闭；当前仓库无该文件、代码无 `allowEmptyShould`（grep 仅命中文档/说明文字）。

**为什么对 AI 主导开发有风险**

- 新增类、移动类、加包时，AI 很难主动更新 30 这个魔法数；类因编译配置/类路径被漏掉、或根包外新增类时，`verify` 可能仍绿。
- AI 若把代码放到 `com.acme.*`，所有 ArchUnit 规则（包括顶层切片规则）都看不到；若放到根包下新的顶层包（如 `org.smm.archetype.shared`），只会被 A10 当成一个无环切片，没有层白名单约束。`start` 模块的类同样不在 A1-A9 的目标包里，若 AI 把业务逻辑塞进 `start` 也会落出主要约束范围。
- 改 `archunit.properties` 可全局关闭空 should 失败；这比改一行 `ArchitectureTest` 更隐蔽。

**怎么补（导入完整性断言；逻辑已用独立程序在当前 5 模块验证：45 类全部 `missing=[]`）**

1. 立刻把下限提高到当前真实值（至少 `isGreaterThanOrEqualTo(45)`），并给每个模块/上下文加 sentinel：`CheckoutAppService`（app.checkout）、`InventoryAppService`（app.inventory）、`JdbcOrderRepository`（infrastructure.order）、`JdbcStockReservationRepository`（infrastructure.inventory）、`ArchetypeApplication`（start），保留原 4 个；以后加模块/上下文时同步加。
2. 更好：加一条「每个模块的所有 main class 都被 ArchUnit 导入」的测试，替代单纯魔法数。以下逻辑在临时独立程序中验证通过（5 个 anchor 分别得到 17/15/4/8/1 个类，`missing=[]`）；放进 `ArchitectureTest` 时需要以下 import：`java.nio.file.Files`、`java.nio.file.Path`、`java.io.File`、`java.util.List`、`java.util.stream.Stream`，以及 `CheckoutAppService`、`JdbcOrderRepository`、`ArchetypeApplication` 三个类：

```java
@Test
void everyMainClassOfEveryModuleIsImported() throws Exception {
    List<Class<?>> anchors = List.of(
            Order.class, CheckoutAppService.class, JdbcOrderRepository.class,
            OrderController.class, ArchetypeApplication.class);
    for (Class<?> anchor : anchors) {
        Path root = Path.of(anchor.getProtectionDomain().getCodeSource().getLocation().toURI());
        try (Stream<Path> files = Files.walk(root)) {
            List<String> names = files
                    .filter(p -> p.toString().endsWith(".class"))
                    .map(p -> root.relativize(p).toString()
                            .replace(File.separatorChar, '.')
                            .replaceAll("[.]class$", ""))
                    .toList();
            assertThat(names).as("main classes of " + root).isNotEmpty();
            assertThat(names).allSatisfy(name ->
                    assertThat(imported.contain(name)).as("ArchUnit missed " + name).isTrue());
        }
    }
}
```

- 该测试会因 `com.acme.*` 等根包外 main 类漏导入而失败（如果它们出现在任一 anchor 的 `target/classes` 中）；新增模块时把它的 anchor 加入列表（或后续改为在 CI 中动态发现模块目录）。
- 注意：`assertThat(names).allSatisfy(...)` 若某模块没有类会先被 `isNotEmpty` 拦住；IDE 中 `user.dir` 不是问题，因为锚点来自运行时的 `CodeSource`，而不是相对路径。
- 另外把 `start` 纳入显式约束（至少只允许启动/配置类；或规定业务代码不得放在 `start`），并在 CODEOWNERS 中保护 `ArchitectureTest.java` 与 POM/workflow；不要接受任何新增的 `archunit.properties` 全局放宽，评审时检查即可。

### P1-2 `@Transactional` 位置与事务边界无规则；A6 只拦 domain 类级注解

**证据（file:line + 实测）**

- `ArchitectureTest.java:83-88` 只有 `classes().that().resideInAPackage("..domain..").should().notBeAnnotatedWith(Transactional.class)`：只检查 domain 类级注解；不检查方法级、也不检查 adapter/infrastructure/app 的位置。
- 当前仓库全部 14 处 `@Transactional` 都在 app main 的 public 方法上（grep 实测）：`CheckoutAppService.java:25,38,44,50,56`、`OrderAppService.java:26,35,44,53`、`InventoryAppService.java:30,48,59,70,75`；`domain`/`adapter`/`infrastructure` 无。也就是现状符合文档，但**只是现状**。
- adapter 的 compile 类路径有 `org.springframework:spring-tx:7.1.1:compile`（由 `adapter → app → spring-tx` 传递）；合成 adapter 类加 `@Transactional` 可编译且 10 条规则全过（见 P0-2 实测）。`infrastructure` 通过 spring-boot-starter-jdbc 同样能用到事务注解/事务管理器；app 允许全部 `org.springframework..`，也不限制 `TransactionTemplate`。
- 没有任何规则保证 app 的 AppService 公共用例方法一定带 `@Transactional`（删除注解不会被 A6 发现；部分端到端测试可能兜底某些流程，但不是系统保证）。

**为什么对 AI 主导开发有风险**

- 「事务注解放 Controller/Repository」「在 app 里用编程式事务」「某个新用例忘了 `@Transactional`」都是 AI 常见产出；依赖方向可能仍绿，但一致性边界、回滚范围、事件与库存确认的原子性会悄悄改变。
- Spring 代理模式下 `@Transactional` 还有自调用失效、非 public 方法/接口代理限制等陷阱（官方文档「Method visibility and @Transactional」与「self-invocation」章节已核对）；仅靠注解存在不等于事务生效。

**怎么补（规则已在当前 45 类上实测 PASS；合成 adapter 类级 `@Transactional` 被 C4 拦下）**

在 `ArchitectureTest` 增加（需要 `import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;`）：

```java
// 任意非 app 类不得带类级 @Transactional；that 目标非空，不会触发空 should
noClasses().that().resideOutsideOfPackage("..app..")
        .should().beAnnotatedWith(Transactional.class)
        .check(imported);

// 任意方法级 @Transactional 只能声明在 app 包内的类里
methods().that().areAnnotatedWith(Transactional.class)
        .should().beDeclaredInClassesThat().resideInAPackage("..app..")
        .check(imported);
```

- 不要写成 `classes().that().areAnnotatedWith(Transactional.class).should().resideInAPackage("..app..")`：当前没有类级注解，干净仓库会因空 `should` 失败（本次实测 C4 原版 FAIL）；上面用 `noClasses().that().resideOutsideOfPackage("..app..")` 避免了空目标。
- 这些规则只能识别直接注解；自定义组合注解（meta-annotation）可用 `areMetaAnnotatedWith` 再补；`TransactionTemplate`/`PlatformTransactionManager` 等编程式事务不会出现在 `@Transactional` 规则里，建议再加一条「adapter/infrastructure 不得依赖 `org.springframework.transaction..` 相关 API」的策略规则（按团队需要设计，本次未验证具体片段）。
- 可选：把「`*AppService` 的 public 方法必须有 `@Transactional`」写成测试（当前 14 个方法全部满足的现成状态可作为起点）；但注意未来只读方法、内部辅助方法可能豁免，先定好命名规则再上机器约束。

### P1-3 真实跨上下文绕过面：app.checkout 可直用 domain.order、app.inventory 可引用非事件 order 类型、infrastructure 可调任意 app 服务

**证据（file:line + 实测）**

- A8（`ArchitectureTest.java:100-108`）：`app.inventory` 只被禁止依赖 `app.order`，**没有禁止 `domain.order`**；所以 `InventoryOrderEventListener` 之外的 app.inventory 类可以 import `Order`、`OrderRepository`。A8 也不禁止 `app.order` 使用自己的 domain（应该允许）。
- A9（`ArchitectureTest.java:110-118`）：`app.checkout` 只被禁止依赖 `app.inventory`/`domain.inventory`；**没有禁止 `domain.order`**，所以 `CheckoutAppService` 或其新类可以注入 `OrderRepository` 直接查/改订单，绕过 `OrderAppService` 的 `pay/cancel` 事件发布（事件发布在 `OrderAppService.java:40,49`）。合成 `SneakyCheckoutUsesOrderRepo` 通过当前 10 条；建议规则 C6 在干净仓库通过、对合成类 FAIL。
- A8 同样只写 `..app.order..`，没有限制 `app.inventory → domain.order` 的非事件类型；合成 `SneakyInventoryUseCase`（引用 `Order`/`OrderRepository`）通过当前 10 条；建议规则 C7 对合成类 FAIL。**修正文档口径**：`AGENTS.md:11` 说 `app.inventory` 只依赖 `domain.order.event` 事件契约，但事件 record 的 `orderId()` 返回 `org.smm.archetype.domain.order.OrderId`（`OrderPaid.java:4,7`、`OrderCancelled.java:4,7`），listener 又调用 `orderId().toString()`（`InventoryOrderEventListener.java:24,29`），所以真实依赖包含 `OrderId`；C7 若写成「只许 `domain.order.event..`」会在当前代码上 FAIL（实测 2 处 violations 都是 `OrderId.toString()`），必须显式允许 `OrderId`。
- A4（`ArchitectureTest.java:67-74`）允许 infrastructure 依赖任意 `..app..`；当前只有 `InventoryGatewayAdapter.java:6-9` 依赖 app.checkout/app.inventory（正当的 Gateway 适配器），但没有任何规则限制 `infrastructure.order`/`infrastructure.inventory`。合成 `SneakyInfraOrchestrator`（infrastructure.order 依赖 `InventoryAppService` 和 `OrderAppService`）通过当前 10 条，建议 C10 FAIL。
- A3 还允许 `adapter.order` 调用 `app.inventory`（见 P0-2）——与这里同属「上下文白名单缺失」；`OrderController.java:9-26` 目前只读但只是代码现状，`README.md:37` 的写入口约定没有测试守护。

**为什么对 AI 主导开发有风险**

- AI 优化某条路径时最容易「直接拿 Repository 写两行」：checkout 直接改订单状态会跳过领域事件，库存预占不会被确认/释放，或只在一个方法里补发事件而与原事务语义不一致；app.inventory 直接操作订单聚合则让库存上下文反向拥有订单规则。
- 这些都是「局部可编译、现有测试可能只覆盖旧入口」的变更；ArchUnit 全绿会给出虚假安全感。
- `AGENTS.md:11` 的「只依赖事件契约」如果不加 `OrderId` 例外，规则无法落地；需要同时修正文档口径或事件契约（例如把事件里的订单标识改为字符串/共享 ID 类型）。

**怎么补（三条规则都在当前 45 类上实测 PASS，且分别对上述合成类 FAIL；C7 已包含 `OrderId` 例外）**

在 `ArchitectureTest` 增加（需新增 import：`static com.tngtech.archunit.base.DescribedPredicate.not;`、`static com.tngtech.archunit.core.domain.JavaClass.Predicates.equivalentTo;`、`static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;`、`static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackage;` 以及 `org.smm.archetype.domain.order.OrderId;`）：

```java
// checkout 不得直接使用 order 的领域对象/仓储（只能经 app.order 的 AppService 或自己的 Gateway）
noClasses().that().resideInAPackage("..app.checkout..")
        .should().dependOnClassesThat().resideInAPackage("..domain.order..")
        .check(imported);

// app.inventory 只可通过事件契约及事件暴露的 OrderId 依赖 domain.order；
// 不能直接拿 Order/OrderRepository 等其它 order 类型
noClasses().that().resideInAPackage("..app.inventory..")
        .should().dependOnClassesThat(
                resideInAPackage("..domain.order..")
                        .and(resideOutsideOfPackage("..domain.order.event.."))
                        .and(not(equivalentTo(OrderId.class))))
        .check(imported);

// infrastructure 里只有 checkout 的 Gateway 实现可以依赖 app；order/inventory 仓储只能用 domain 端口
noClasses().that().resideInAnyPackage("..infrastructure.order..", "..infrastructure.inventory..")
        .should().dependOnClassesThat().resideInAPackage("..app..")
        .check(imported);
```

- 如果未来 checkout 需要读取订单展示数据，应继续走 `OrderAppService`/View 或自己的 Gateway 端口，而不是放开 `domain.order`；若确实要放开某个只读值对象，逐个显式允许，并同步更新 `docs/interaction-patterns.md`。
- `app.inventory` 规则中的 `OrderId` 例外是当前事件契约的真实依赖；若团队更想彻底禁止，应该改事件契约（例如把 `OrderId` 移到共享契约包/用 `String`），那是一个设计变更，不能靠一条会打红现有代码的 ArchUnit 规则硬上。
- 对 `OrderController` 只读、`/api/checkouts` 写入口的约定：建议加一个 MockMvc 测试断言对 `/api/orders` 的 POST 不被路由（或返回 405/404），或加注解级 ArchUnit 断言只允许 `adapter.checkout` 出现 `@PostMapping`/`@PutMapping`/`@PatchMapping`/`@DeleteMapping`。本次未把该片段作为已验证代码；它与依赖规则互补。

### P2-1 domain 的 JDK 白名单过宽，允许 java.sql / java.net.http / java.nio.file / java.util.logging 等基础设施 API

**证据（file:line + 实测）**

- `ArchitectureTest.java:43-48` 允许 `resideInAnyPackage("java..", "..domain..")`；`java..` 包含所有 JDK 包，没有任何 IO/网络/日志/SQL 排除。
- 当前 domain main 的 import 实际只有 `java.math.BigDecimal`、`java.math.RoundingMode`、`java.util.Objects`、`java.util.Optional`、`java.util.UUID`（grep 全部 domain import 得到），所以**现状是干净的**。
- 合成 `domain.payment.Payment` 含 `java.sql.Connection` 字段，当前 10 条规则全部 PASS；建议规则 C11 在干净仓库 PASS、对合成类 FAIL。

**为什么对 AI 主导开发有风险**

- 「domain 里直接 JDBC 查询」「domain 调 HTTP」「domain 写文件/日志」会把基础设施语义带进最核心层，破坏可测试性与边界；AI 在实现复杂规则时容易用 JDBC/HTTP 走捷径。Enforcer 只能挡第三方库，挡不住 JDK 自带 API。

**怎么补（C11 已在当前类上实测 PASS，并对合成 `java.sql.Connection` FAIL）**

```java
noClasses().that().resideInAPackage("..domain..")
        .should().dependOnClassesThat().resideInAnyPackage(
                "java.sql..", "java.net.http..", "java.nio.file..", "java.util.logging..")
        .check(imported);
```

- 按团队对「纯 domain」的定义决定是否再排 `java.net..`、`java.lang.management..`、`java.util.concurrent..` 等；最小起步是上述四类。不要简单把 `java..` 缩成 `java.util.., java.math..` 而误伤当前/合理使用（如 `java.time`、`java.lang`）。

### P2-2 没有覆盖率/变异测试门槛；行为测试无法证明新代码被测试

**证据**

- 根 `pom.xml` 与各模块 `pom.xml` 中没有 `jacoco-maven-plugin`、`pitest-maven`、`maven-failsafe-plugin` 等配置；`mvn -B verify` 只跑默认 surefire 的 61 个 JUnit 测试（§2.5）。没有覆盖率报告/阈值，也没有变异分数门槛。
- 测试本身质量不错：`CheckoutFlowTest` 包含回滚与监听器失败回滚（`docs/architecture.md:91-95` 有说明，surefire 6 个用例实测通过）；但测试断言内容可以被改动，新增上下文的测试可以只覆盖 happy path。

**为什么对 AI 主导开发有风险**

- AI 很擅长写「让测试通过」的测试；没有覆盖率/变异门槛时，新增分支、异常路径、并发边界很容易未经测试直接合入。行覆盖率高也不等于断言有效（需变异/评审补充）。

**怎么补（配置示例；本次未接入、未运行，版本来自 Maven Central 2026-12-27 查询）**

在根 `pom.xml` 的 `<build><plugins>` 加 JaCoCo（查询时最新 `0.8.16`，先按仓库 Java 25 兼容性验证再固定版本），并把阈值定在实测基线之上而非凭感觉：

```xml
<plugin>
  <groupId>org.jacoco</groupId>
  <artifactId>jacoco-maven-plugin</artifactId>
  <version>0.8.16</version>
  <executions>
    <execution>
      <id>prepare-agent</id>
      <goals><goal>prepare-agent</goal></goals>
    </execution>
    <execution>
      <id>report</id>
      <phase>verify</phase>
      <goals><goal>report</goal></goals>
    </execution>
    <execution>
      <id>check</id>
      <phase>verify</phase>
      <goals><goal>check</goal></goals>
      <configuration>
        <rules>
          <rule>
            <element>BUNDLE</element>
            <limits>
              <limit>
                <counter>LINE</counter>
                <value>COVEREDRATIO</value>
                <minimum>0.70</minimum>
              </limit>
              <limit>
                <counter>BRANCH</counter>
                <value>COVEREDRATIO</value>
                <minimum>0.60</minimum>
              </limit>
            </limits>
          </rule>
        </rules>
      </configuration>
    </execution>
  </executions>
</plugin>
```

对 domain/app 关键模块再加 PITest 变异测试（Maven Central 当时最新 `org.pitest:pitest-maven:1.31.1` 与 `pitest-junit5-plugin:1.2.3`；需按 Spring Boot/JUnit 5 兼容性实测），目标类从 `org.smm.archetype.domain.*`、`org.smm.archetype.app.*` 起步，设 `mutationThreshold` 基线，例如 60%，逐步提高；JaCoCo 负责可见性，PITest 负责断言有效性。两者不能替代上述架构规则，只补「行为测试是否可信」这一维度。

### P2-3 其它次要项（记录，不抢 P0/P1 优先级）

- **`start` 模块无层白名单**：A1-A9 的 `that()` 都不覆盖 `org.smm.archetype` 根包/`start` 包（例如 `ArchetypeApplication.java:1,7`）；`modulesHaveNoCycles` 只查顶层循环。若 AI 把业务逻辑加进 `start`，现有 10 条规则不会按层限制。建议明确禁止把业务代码放 `start`，或加最小规则限制 `start` 的依赖/类名单。
- **全局关闭空 should 的隐藏开关**：新增测试资源 `archunit.properties` 并写 `archRule.failOnEmptyShould=false`（ArchUnit 官方文档支持）可在不改任何 `ArchitectureTest` 代码的情况下让所有空 `should` 通过；当前仓库没有该文件。建议评审时把 `archunit.properties` 视为受保护改动（与 CODEOWNERS/分支保护配合），或加测试断言该文件不存在/关键属性未设。
- **无本地提交钩子**：仓库无 `.githooks`/pre-commit；`AGENTS.md:7` 的 verify 要求依赖代理自觉。可选加 pre-commit 执行 `./mvnw -q verify`，但它可被 `--no-verify` 绕过，最终仍以 P0-3 服务端闸门为准。
- **Maven Wrapper 校验**：`.mvn/wrapper/maven-wrapper.properties` 指定 `apache-maven-3.10.2-bin.zip`，未配置 `distributionSha256Sum`；CI 用 wrapper 下载 Maven。对 AI 主导的供给链来说可加校验，但优先级低；本次本地用的是 Maven 3.9.9，CI 的 3.10.2 未实际运行验证。
- **文档小漂移**：`README.md:156` 只列 `JdbcOrderRepository.save`/`JdbcStockRepository.save` 的 update-then-insert 风险，`docs/architecture.md:112` 还列了 `JdbcStockReservationRepository.save`（代码 `JdbcStockReservationRepository.java:51-61` 同样是 update-then-insert）；以及 `AGENTS.md:11` 的事件契约口径问题（见 P1-3）。这类漂移不影响机器规则，但会误导 AI 读取文档后做判断，建议同步。

### 附：与 lead 初步发现的逐项核对（复现 / 修正）

| lead 的初步发现 | 本次核对结果 | 证据 |
|---|---|---|
| 2026-12-27 在 JDK 25.0.5.1 / Maven 3.9.9 跑 `mvn -q -B verify` → VERIFY OK | **确认**（我跑的是不带 `-q` 的 `mvn -B verify`：`BUILD SUCCESS`；surefire 61 个测试全绿；Reactor 5 个模块全 SUCCESS） | §2.5；本次命令输出 |
| 10 条 ArchUnit；`imported.size() >= 30`；4 个 sentinel；无 `allowEmptyShould` | **确认**；补充：实际为 **45** 个顶层 main 类（17+15+4+8+1），阈值留 15 个类余量；sentinel 只覆盖 order/inventory domain + order/checkout adapter；移除整包/整模块时可能先触发其它规则的 `should` 为空或 sentinel 缺失，但「≤15 个非关键类缺席仍满足导入断言」成立 | `ArchitectureTest.java:29-40`；`target/classes` 统计；`grep allowEmptyShould` 只命中文字 |
| `domainContexts...`、`orderAndInventory...`、`checkoutIsTheOnly...` 是写死 order/inventory 的点对点规则；新增第三个上下文无通用规则 | **确认且证据更强**：合成 `domain.order ↔ domain.payment` 的**循环**都通过当前 10 条（A7 不覆盖 payment；A10 只看顶级模块）；合成 `app.checkout → OrderRepository` 通过当前 10 条 | §P0-1；临时合成类 + ArchUnit 小实验输出 `imported.size=51`，10 条全部 PASS |
| `adapterDependsOnly...` 白名单允许 `..domain..`，adapter/pom 也依赖 domain；理论上 adapter 可直接用 `OrderRepository` / `Order` | **确认且可编译**：合成 adapter 类 `SneakyOrderWriteController` 引用 `OrderRepository`/`Order` 并带 `@Transactional`，可编译且当前 10 条全过；当前 adapter main 唯一 domain import 是 `ApiExceptionHandler.java:4` 的 `DomainException`，所以收紧可行；补充：A3 还允许任意 app，adapter.order 也能直调 app.inventory/app.checkout（规则文本可判定，未另造该合成类） | §P0-2；adapter/pom.xml:18-20；依赖树输出 `spring-tx:7.1.1:compile` |
| 没有「@Transactional 只能出现在 app」的 ArchUnit；grep 显示当前 `@Transactional` 都在 app | **确认**：共 14 处，全部在 app 公开方法上（Checkout 5、Order 4、Inventory 5）；A6 只拦 domain 类级注解，不拦 adapter/infrastructure/app 的方法或类级注解；adapter 的编译类路径有 spring-tx，合成 adapter 类实测通过当前规则 | §P1-2；grep 结果；合成实验 |
| `domainDependsOnlyOnTheJdkAndItself` 允许全部 `java..`，包括 `java.sql` / `java.net.http` | **确认**：合成 `domain.payment.Payment` 含 `java.sql.Connection` 通过当前 10 条；当前 domain 实际只 import `java.math.BigDecimal/RoundingMode`、`java.util.Objects/Optional/UUID`（干净） | §P2-1；domain import grep |
| `ClassFileImporter.importPackages("org.smm.archetype")` 只导入该包；其他根包不被导入/检查 | **确认**：合成 `com.acme.outside.OutsideService` 编译后 `imported.contain(...)=false`；当前导入 45 类均在该根包下 | §P1-1；小实验输出 |
| CI 只有 workflow 文件；仓库本身无法证明 GitHub required check / branch protection / CODEOWNERS，须写「从仓库不可判定」 | **从仓库不可判定——确认，并已补做仓库外实时只读检查**：本地版本库只有 `.github/workflows/ci.yml`，无 CODEOWNERS；`.git/hooks` 仅 `*.sample`；实时查询显示远端 `main=7ddf793`（本地领先 2 个提交），远端无该 workflow、`protected=false`、rulesets/effective rules 为空、无 CODEOWNERS、无 workflow runs。该状态是 2026-12-27 时间点、可变，不是版本库事实 | §2.4、P0-3；`gh api` / GitHub API 响应 |
| 没有覆盖率/变异门槛；ArchUnit 1.5.1 读类失败只 WARN | **确认**：POM 无 JaCoCo/PITest/Failsafe 配置；ArchUnit 1.5.1 `ClassFileProcessor.java:65-74` 对每个读取异常 `LOG.warn` 后继续循环（从 v1.5.1 sources 核对；未人为造损坏 class 实验） | §2.2/§2.3、P2-2；ArchUnit 源码 |
| （未提及，本次补）`AGENTS.md:11` 的「app.inventory 只依赖 domain.order.event 事件契约」与代码实际依赖不符 | **修正口径**：事件 record 的 `orderId()` 返回 `domain.order.OrderId`，listener 调用 `orderId().toString()`；只允许 `domain.order.event..` 的规则会在当前干净代码上 FAIL（2 处 violation）；建议规则须显式允许 `OrderId`，或修改事件契约 | §P1-3；`OrderPaid.java:4,7`、`OrderCancelled.java:4,7`、`InventoryOrderEventListener.java:24,29`；C7 两种写法实测 |

**核对小结**：lead 的初步判断全部成立；需要追加/修正的四点是——(1) 远端比「不可判定」更弱，且当前 main 未推送；(2) `app.inventory` 的「只依赖事件」实际还依赖 `OrderId`；(3) adapter 还能依赖任意 app 上下文、`app.checkout` 可直用 `OrderRepository`、infra 可依赖任意 app（原文只点到 adapter→domain）；(4) 「阈值最多漏 15 个类」要加限定：整包/整模块缺失可能先被 sentinel 或空 `should` 规则拦住，但非关键类缺席仍成立。

## 4. 推荐优先动作（先做 3–4 条）

下面的顺序按「先让语义边界真正被机器守住，再让检查范围/交付闸门可靠」排列。第 1、2 条引用的 ArchUnit 规则（C1-C10、C11 及 P1-3 三条）都已在当前 45 类上实测通过，并分别对相应的合成绕过写法实测 FAIL；P1-1 的导入完整性断言只做了当前正例（`missing=[]`），负向验证按第 3 条验收项临时移类即可；第 4 条是 GitHub 外部设置。迁移到仓库时把片段放进 `start/src/test/java/org/smm/archetype/ArchitectureTest.java` 并补齐 import。

| 顺序 | 动作（对应缺口） | 具体落地 | 验收 / 负向自检 |
|---|---|---|---|
| **1** | 通用上下文规则 + 跨层真实绕过面（P0-1、P1-3） | 把 A7 的双向点对规则换成 `domain.(*)..should().notDependOnEachOther()`；新增 `(*).(*)..should().beFreeOfCycles()`；新增 P1-3 的 3 条规则（checkout 禁 `domain.order`，inventory 只许事件+`OrderId`，infra.order/inventory 禁 `..app..`） | `mvn -B verify` 当前类全绿；本地临时加 `domain.order`↔`domain.payment` 合成类应变红；加 `app.checkout`→`OrderRepository` 应变红；删合成类后再绿（不要把合成类提交） |
| **2** | Adapter 与事务边界（P0-2、P1-2） | 收紧 A3：白名单去 `..domain..`，仅放行 `org.smm.archetype.domain` 根包；加 adapter.order/adapter.checkout 的 app 上下文限制；加「非 app 不得有 `@Transactional`（类级/方法级）」两条 | 当前 45 类全绿；临时把 `@Transactional` 放到 adapter 类/方法、或让 adapter 引用 `OrderRepository` 应分别变红；不要加「adapter.checkout 禁 app.order」（现有 `CheckoutController.java:28` 合法依赖，会误杀） |
| **3** | 导入完整性（P1-1） | 下限 30 → 至少 45；sentinel 增补 `CheckoutAppService`、`InventoryAppService`、`JdbcOrderRepository`、`JdbcStockReservationRepository`、`ArchetypeApplication`；加 `everyMainClassOfEveryModuleIsImported` 完整性测试（P1-1 片段） | `mvn -B verify` 当前全绿；临时把某一 main 类放到 `com.acme` 包或从 classpath 移除一个非 sentinel 类应失败（验证后还原） |
| **4** | 把 CI 变成服务端闸门（P0-3，外部设置） | 先 `git push origin main`（由仓库 owner 执行）；确认 Actions 上 job `verify` 跑绿；在 GitHub 设置 branch protection 或 ruleset：require PR、require status check `verify`、require code-owner review、禁止 force push/限制绕过；提交 `.github/CODEOWNERS` 保护 `ArchitectureTest.java`、POM、workflow、CI、关键文档 | `gh api repos/LeoNardo-LB/web-quick-start-domain/branches/main --jq '{protected, protection}'` 返回 `protected=true` 或 `rules/branches/main` 出现 required status checks；从 PR 故意推一个未跑 verify 的提交应被拦；`gh run list` 看到 `cfc39e1`/后续提交的 verify 成功 |

**落地顺序建议**：1 和 2 是纯仓库代码改动，应同一批合入并互相同步 import；3 紧随（否则新增规则的「检查了多少类」仍不清楚）；4 由 owner 立即在 GitHub 侧做（不需要等代码改完，越早越能防绕过）。如果只能先做一件事：**先做 4**（否则所有其它约束都可能被直接 push 绕过），同时本地准备 1+2。做完这四项后，架构规则的「语义 + 覆盖 + 执行」三关才算齐。

**可选的下一批（不在 P0 必修清单）**：P2-1 domain JDK 黑名单（java.sql/java.net.http/java.nio.file/java.util.logging）；`OrderController` 只读的 MockMvc/注解级测试；P2-2 JaCoCo + PITest 基线；`archunit.properties` 与 `start` 白名单治理；同步 `AGENTS.md:11` 和 README/architecture 的文档口径。

## 5. 做得好的地方（简短、有证据）

- **不是纸面架构**：Enforcer 在根/模块 POM 真实运行（`mvn -B verify` 全绿；domain 的 effective POM 同时含 `enforce-baseline` + `enforce-domain-purity`）；61 个测试真实通过，包括 6 个 H2 全链路用例（`CheckoutFlowTest`：Gateway 翻译、编排、库存不足整单回滚、支付确认、取消释放、监听器失败回滚）；不是「只有类名的脚手架」。
- **分层白名单与编译期依赖倒置是正确的方向**：domain 无 Spring 依赖且 A1/E3 双保险；A5「app/adapter 不依赖 infrastructure」同时有 Enforcer E4/E5 和 ArchUnit；`infrastructure` 依赖 app 仅用于 `InventoryGatewayAdapter` 实现调用方端口（`infrastructure/pom.xml:19-20`、`InventoryGatewayAdapter.java:6-10`），这是目前唯一**实际使用**的 infra→app 入口、设计上也只应有它（但规则没把它限定住）。
- **没有假防空规则**：无 `allowEmptyShould`，专门断言导入数量和 4 个 sentinel；README/architecture 明确解释「ArchUnit 1.5.1 读类失败只 WARN」「Lombok SOURCE retention 所以用 Enforcer」；在脚手架级别属于少见的诚实文档（`README.md:79-95`、`docs/architecture.md:75-81`）。
- **值对象/聚合是真正在守规则的**：`Order`、`Money`、`Stock`、`StockReservation` 的状态迁移和不变量有 domain 单测；app 14 个用例测试、infra H2 真 SQL 测试、adapter MockMvc 测试分层清楚；`shortcut:` 注释诚实标记 update-then-insert 并发边界（`JdbcOrderRepository.java:54`、`JdbcStockRepository.java:47`、`JdbcStockReservationRepository.java:52`）。
- **三种跨上下文模板有真实代码和失败路径**：Gateway+ACL、app 编排、领域事件各自有入口、实现、测试（`docs/interaction-patterns.md:42-170`）；`AGENTS.md:15` 把「不新增无法自动验证的规范」写成硬规矩，方向完全正确，只需把本文的缺口补上。
- **当前代码的事务/入口卫生良好**：14 处 `@Transactional` 全在 app 公共方法；domain 无框架；`OrderController` 只有 `GET`（只读）；`InventoryOrderEventListener` 只 import 事件类型；adapter main 只有 `DomainException` 一处 domain 依赖——这些现状让上述收紧规则可以「现在就能加、不用返工」。

## 6. 方法与局限

### 6.1 读过/核对过的仓库文件

- 架构/规则：`start/src/test/java/org/smm/archetype/ArchitectureTest.java`（全文 126 行）；`start/src/test/java/org/smm/archetype/CheckoutFlowTest.java`（文件名/用例数来自 surefire，未逐行评审断言质量）；`README.md`（全文）、`AGENTS.md`（全文）、`docs/architecture.md`（全文）、`docs/interaction-patterns.md`（全文）。
- 构建/CI：根 `pom.xml`、`domain/pom.xml`、`app/pom.xml`、`infrastructure/pom.xml`、`adapter/pom.xml`、`start/pom.xml`（均全文）；`.github/workflows/ci.yml`（全文）；`.mvn/wrapper/maven-wrapper.properties`；`.gitignore`。
- 代码抽查（关键文件全文或相关段落）：`CheckoutAppService.java`、`InventoryGateway.java`、`OrderAppService.java`、`InventoryAppService.java`、`InventoryOrderEventListener.java`、`OrderPaid.java`、`OrderCancelled.java`、`InventoryGatewayAdapter.java`、`OrderController.java`、`CheckoutController.java`、`CheckoutResponse.java`、`ReservationResponse.java`、`CheckoutView.java`、`ApiExceptionHandler.java`、`JdbcOrderRepository.java`、`JdbcStockRepository.java`、`JdbcStockReservationRepository.java`、`ArchetypeApplication.java`、`application.yaml`、`infrastructure/src/main/resources/db/schema.sql`。
- 额外只读：GitHub API（远端 main、branch protection、rulesets、effective rules、actions permissions、contents 查询）；`gh api` 已认证为仓库 owner；远端仓库公开（`private=false`）。

### 6.2 跑过的命令与关键输出

- `git status --short` / `git log --oneline -5`：工作树只有未跟踪的 `.openidea/`（本次未碰）；HEAD `cfc39e1`；`git status -sb` 后确认 `## main...origin/main [ahead 2]`。
- `$env:JAVA_HOME='C:\Program Files\Java\jdk-25.0.5.1'; mvn -B verify`：**BUILD SUCCESS**；Reactor 5 模块 SUCCESS；surefire 61 tests / 0 failures / 0 errors / 0 skipped；`ArchitectureTest` 10 个；`CheckoutFlowTest` 6 个。`mvn` 为 3.9.9；JDK 25.0.5.1。
- `mvn -q -B -pl domain help:effective-pom`：domain 的有效 POM 同时有 `enforce-baseline`（Java/Maven 版本、Lombok）与 `enforce-domain-purity`（三方库黑名单）。
- `mvn -B -pl adapter dependency:tree -Dincludes=org.springframework:spring-tx`：`org.springframework:spring-tx:jar:7.1.1:compile`（adapter 经 app 传递）；说明 adapter 中写 `@Transactional` 可编译。
- 枚举 `domain,app,infrastructure,adapter,start` 的 `target/classes`：顶层 `.class` 计数 17+15+4+8+1=**45**；无嵌套 `$` 类；解析各模块 surefire XML：61 tests。
- `grep`：`@Transactional` 14 处全在 app；`allowEmptyShould` 只在文档文字中出现；domain 实际 import 只有 `java.math.BigDecimal`、`java.math.RoundingMode`、`java.util.Objects`、`java.util.Optional`、`java.util.UUID`；adapter main 的 domain import 只有 `ApiExceptionHandler.java:4` 的 `DomainException`；POM 中无 JaCoCo/PITest/Failsafe。
- **临时合成实验（仅在 `%TEMP%` 目录，不在仓库、未提交）**：把 7 个合成类分别编译到临时 classes 目录并加入 ArchUnit 的 classpath，其中 6 个位于 `org.smm.archetype` 包内（`adapter.order.SneakyOrderWriteController`、`app.inventory.SneakyInventoryUseCase`、`app.checkout.SneakyCheckoutUsesOrderRepo`、`domain.payment.Payment`、`domain.order.OrderPaymentBridge`、`infrastructure.order.SneakyInfraOrchestrator`），1 个为 `com.acme.outside.OutsideService`。用与 `ArchitectureTest` 同等的 `importPackages("org.smm.archetype")` + `DO_NOT_INCLUDE_TESTS` 导入：干净 45 类 / 导入 51 类（45+6；`com.acme` 类未导入 `contain=false`）；把 10 条规则拆成 13 个子句运行，**全部 PASS**（干净的 45 类同样全部 PASS）；对同一导入集合逐条试跑第 3 节给出的候选规则：C1/C2/C3/C4/C6/C7/C10 在合成集合上 FAIL、在干净集合上 PASS；C8/C9 干净集合 PASS（未另造对应越界类）；C9b（adapter.checkout 禁 app.order）在**干净集合**上 FAIL，所以不要采用；C5（方法级）干净集合 PASS；C11 干净集合 PASS、对含 `java.sql` 字段的合成 `Payment` FAIL。
- 导入完整性小实验：独立程序读取五个 anchor（`Order`、`CheckoutAppService`、`JdbcOrderRepository`、`OrderController`、`ArchetypeApplication`）的 `CodeSource`，遍历各自 `target/classes`，分别得到 17/15/4/8/1 个类，`missing=[]`。

### 6.3 没验证/不能验证的（不要过度外推）

- **GitHub 设置不是仓库事实**：§2.4 的 `protected=false`、rulesets 为空、远端无 workflow、Actions runs 为空是 2026-12-27 下午本次只读查询的时间点快照，可能已变化；我没有修改任何 GitHub 设置、没有 push、没有创建 PR、没有触发 Actions。`git ls-remote` 因代理不可达失败；GitHub API/`gh api` 可用。
- **合成实验没有跑 Spring 运行时**：`SneakyOrderWriteController` 等只验证了 javac 编译 + ArchUnit 依赖判定，没有启动 Spring 容器证明 Repository 注入后实际行为；也没有把合成类提交到仓库或做真实「恶意绕过」提交流程实验。
- **没有验证 MySQL/PostgreSQL**：本次只跑 H2 内存库的全链路测试；README/architecture 明示生产切 MySQL/PostgreSQL 未验证（`README.md:155`、`docs/architecture.md:111`）。没有启动应用做 HTTP curl 实测（61 个测试里的 MockMvc/H2 已跑）。
- **没有测覆盖率/变异**：未安装/运行 JaCoCo 或 PITest，因此不知道实际行/分支覆盖率与 mutation score；P2-2 的 0.70/0.60 与 60% 只是起点建议，不是实测基线。
- **没有人为破坏 `.class` 文件**：ArchUnit「读取失败只 WARN」来自 1.5.1 sources 的静态核对，没有做损坏 class 的运行时实验；没有验证 `archunit.properties` 加进本仓库后的实际效果（官方用户指南已说明）。
- **未运行 CI 本身**：未运行 `./mvnw` 下载 Maven 3.10.2（本地用 Maven 3.9.9），未让 GitHub Actions 跑过 `ubuntu-latest + temurin 25`；没有验证 Maven wrapper 下载、GitHub 缓存或 CI 环境差异。未检查其它分支/环境/组织级规则（仅查 main 与 repo 级 rulesets）。
- **未检查测试断言的充分性/变异覆盖**：61 个测试全绿只证明它们当前通过，不代表每个不变量都有断言保护；没有逐条审查全部测试代码。未验证 `.openidea/` 内任何内容（本次未碰）。

## 7. 参考来源（官方/一手；均于 2026-12-27 核对）

**ArchUnit**
- ArchUnit User Guide（v1.5.1 tag）：<https://github.com/TNG/ArchUnit/blob/v1.5.1/docs/userguide/000_Index.adoc>（本次用 raw v1.5.1 文档核对，用户指南站 `archunit.org` 直接抓取超时；以 tag 文档与本地 1.5.1 jar `javap` API 为准）。
- Slices 规则说明（含 `slices().matching("..myapp.(*)..").should().beFreeOfCycles()` 与 `..notDependOnEachOther()`）：<https://github.com/TNG/ArchUnit/blob/v1.5.1/docs/userguide/008_The_Library_API.adoc#L139-L150>（已抓取核对）。
- 空 `should` 默认失败、`allowEmptyShould(true)`、全局 `archunit.properties` 的 `archRule.failOnEmptyShould=false`：<https://github.com/TNG/ArchUnit/blob/v1.5.1/docs/userguide/010_Advanced_Configuration.adoc#L158-L185>（已抓取核对：原文 "by default ArchUnit will fail checking the rule in this case"）。
- ArchUnit 1.5.1 release notes：<https://github.com/TNG/ArchUnit/releases/tag/v1.5.1>（已抓取：1.5.1 为 bug-fix release，含 `java.lang.IO` in `ACCESS_STANDARD_STREAMS`、count caught exception types as type dependencies 等）。
- ArchUnit 1.5.1 `ClassFileProcessor.java:65-74`（读取失败 `LOG.warn("Couldn't import class from %s", e)` 后继续）：<https://github.com/TNG/ArchUnit/blob/v1.5.1/archunit/src/main/java/com/tngtech/archunit/core/importer/ClassFileProcessor.java#L65-L74>；也可从 Maven Central 源码 jar 核对：<https://repo1.maven.org/maven2/com/tngtech/archunit/archunit/1.5.1/archunit-1.5.1-sources.jar>。
- ArchUnit 1.5.1 构件 POM（Maven Central）：<https://repo1.maven.org/maven2/com/tngtech/archunit/archunit/1.5.1/archunit-1.5.1.pom>（HTTP 200 已核对）。

**Maven / Spring**
- Maven Enforcer `bannedDependencies`：<https://maven.apache.org/enforcer/enforcer-rules/bannedDependencies.html>（已抓取核对：`searchTransitive` 默认 `true`；excludes 支持通配符，格式 `groupId[:artifactId][:version][:type][:scope][:classifier]`）。
- Maven Enforcer `requireJavaVersion`：<https://maven.apache.org/enforcer/enforcer-rules/requireJavaVersion.html>（已抓取核对：使用 Enforcer version range 语法）。
- Maven Enforcer 3.8.0 构件 POM：<https://repo1.maven.org/maven2/org/apache/maven/plugins/maven-enforcer-plugin/3.8.0/maven-enforcer-plugin-3.8.0.pom>（HTTP 200 已核对；当前 `pom.xml:33` 使用 3.8.0）。
- Maven POM Reference（插件管理、父 POM 继承、matching execution ids）：<https://maven.apache.org/pom.html>（已抓取核对；`pluginManagement` 只配置子 POM 中实际引用的插件，父 POM 的 plugin executions 可被继承）。
- Spring Framework Transaction Management — Using `@Transactional`（代理模式只拦截外部调用；self-invocation 不产生事务；可见性说明）：<https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/annotations.html>（已抓取核对 "only external method calls coming in through the proxy are intercepted" 与 "self-invocation ... does not lead to an actual transaction at runtime"）。
- Maven Central 元数据（P2-2 可选工具版本）：JaCoCo <https://repo1.maven.org/maven2/org/jacoco/jacoco-maven-plugin/maven-metadata.xml>（查询时 latest `0.8.16`）；PITest <https://repo1.maven.org/maven2/org/pitest/pitest-maven/maven-metadata.xml>（`1.31.1`）；PITest JUnit 5 plugin <https://repo1.maven.org/maven2/org/pitest/pitest-junit5-plugin/maven-metadata.xml>（`1.2.3`）。这些版本未在本仓库接入实测。

**GitHub**
- 关于受保护分支 / required status checks：<https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-protected-branches/about-protected-branches>（已抓取核对：启用 required status checks 后，所有必需检查通过才能合并入受保护分支；未启用时协作者可随时合并）。
- Rulesets 可用规则（Require status checks to pass before merging、Require a pull request before merging、绕过权限说明）：<https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/available-rules-for-rulesets>（已抓取核对）。
- 关于 CODEOWNERS（文件位置 `.github/CODEOWNERS`、code owner 需有写权限、分支保护/规则集可要求 code owners 批准）：<https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/customizing-your-repository/about-code-owners>（已抓取核对）。
- 本次实时只读检查的 REST 端点（2026-12-27，需认证查看 protection）：`repos/LeoNardo-LB/web-quick-start-domain`、`/branches/main`、`/branches/main/protection`、`/rulesets`、`/rules/branches/main`、`/contents/.github/workflows/ci.yml?ref=main`、`/contents/.github/CODEOWNERS?ref=main`、`/actions/permissions`、`/actions/workflows`；结果已列在 §2.4。

---

**报告结束**。本报告为唯一新增文件；没有修改 `AGENTS.md`、`README.md`、`docs/architecture.md`、`docs/interaction-patterns.md`、任何源码/测试/POM/CI 文件，也没有 `git add`/`git commit` 或触碰 `.openidea/`。
