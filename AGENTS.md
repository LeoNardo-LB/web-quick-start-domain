# AGENTS.md

这个仓库是 **Maven Archetype 源仓库**，不是生成后的业务项目。`src/main/resources/archetype-resources` 是模板；生成项目自己的 `AGENTS.md` 在模板里面。

## 硬规矩

1. 改模板后运行 `./mvnw clean verify`。它会打包 archetype 并执行标准 integration test：生成一个全新项目，再跑生成项目的 96 个测试（含 JaCoCo、PITest、MyBatis、SDK allowlist、表归属/外键检查、文档分类分离/可达性/业务映射/Javadoc 存在性检查）以及 web/ 前端的 typecheck、lint、vitest 与构建。必须绿。
2. 不要通过删除/弱化生成项目的测试、规则或 Enforcer 来让构建变绿；修模板代码。
3. 规则必须按包角色写，不能写 `order`/`inventory`/`payment` 之类业务名单。新增业务上下文不得要求改架构测试。
4. 不能机器检查的内容只能写成“建议”，不能写成硬约束。能写成 Enforcer / ArchUnit / 测试的，就写检查。
5. 保持模板参数化：根包用 `${package}`，根 GAV 用 `${groupId}`/`${artifactId}`/`${version}`，子模块 parent 用 `${rootArtifactId}`，Java 路径用 `__packageInPathFormat__`。不要把源仓库的坐标或 `org.smm.archetype` 写回模板。
6. 不要把本机路径、Maven settings、mirror、本地仓库路径写进模板或生成项目。
7. 不要提交 `.openidea/` 或其他 IDE 本地状态。

## 关键位置

- 根 `pom.xml`：`maven-archetype` 打包与 Archetype 插件版本。
- `src/main/resources/META-INF/maven/archetype-metadata.xml`：模块与文件集声明。
- `src/main/resources/archetype-resources/start/src/test/java/__packageInPathFormat__/ArchitectureTest.java`：19 条架构规则。
- `src/main/resources/archetype-resources/start/src/test/java/__packageInPathFormat__/DocumentationTest.java`：文档可达性、文档分类分离、业务映射覆盖与关键 Javadoc 闸门。
- `src/main/resources/archetype-resources/docs/`：生成项目的架构/工程约束文档（业务无关）；`docs/business/`：模板示例业务文档（可整体替换）。
- `src/main/resources/archetype-resources/docs/business/business-code-map.md` / `sample-interactions.md`：示例业务的规则/代码映射与三种交互模板。
- `src/main/resources/archetype-resources/AGENTS.md`：生成项目的唯一 AI 入口（文档地图与 MUST 阅读触发）。
- `src/main/resources/archetype-resources/start/src/test/resources/architecture/integration-sdk-allowlist.txt`：第三方 SDK 只允许在 integration 层出现。
- `src/main/resources/archetype-resources/infrastructure/src/main/resources/db/table-owners.properties`：表归属，外键只能在同上下文内。
- `src/main/resources/archetype-resources/<module>/pom.xml`：每层 Enforcer。
- `src/test/resources/projects/basic/`：标准 Archetype integration test（goal=verify + verify.groovy）。
- `docs/archetype-and-constraints-2026-12-27.md`：本轮系统分析与验证证据。

## 验证生成物

`mvn verify` 已覆盖生成与构建；需要本机手工试时，`mvn clean install` 后按根 README 的空目录命令生成，再在生成项目里 `./mvnw clean verify`。**不要**用仓库当前目录生成，否则会覆盖 archetype 源。

## 远端与质量门

- 生成的 96 个测试之外，还有 JaCoCo（kernel 100%、domain/app 90%、infrastructure 85%、adapter 90% 行覆盖）、PITest（domain/app 变异分数与测试覆盖 ≥90%）和 `SchemaOwnershipTest`（表归属清单 + 只允许同上下文外键，在 SQLite 上验证）；前端 `web/` 由 `start` 的 `frontend-maven-plugin` 构建并跑 vitest。
- 生成项目文档 `README.md`/`AGENTS.md`/`docs/**` 原样复制，不经过 Velocity；否则 `##` 标题会被当作注释删除。改模板文档时保持它们从生成的 `AGENTS.md` 可达。
- 持久化固定为 MyBatis + XML mapper；核心 infrastructure 不 import JDBC/JPA；第三方 SDK 仅在 `infrastructure.integration` 且必须列入 `start/src/test/resources/architecture/integration-sdk-allowlist.txt`；长流程 `*Workflow` 不带事务。
- `main` 受 branch protection：required checks `verify (17)`、`verify (25)`，要求 PR、线性历史、禁止强推/删除/管理员绕过；CODEOWNERS 存在，但单维护者模式下未强制 code owner 审批。
- 改 CI、POM、ArchitectureTest、DocumentationTest、archetype 元数据或质量阈值时，要特别保守；任何弱化都必须经用户明确同意。