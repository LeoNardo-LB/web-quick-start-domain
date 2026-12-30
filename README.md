# web-quick-start-domain-archetype

> 一个标准的 **Maven Archetype**（`packaging=maven-archetype`），生成带强约束的 DDD-lite Java 多模块脚手架。
> 架构规则按包角色判断，不绑定 order / inventory 等具体业务。

## 要求

- **JDK 17–27**（Spring Boot 4.2 支持范围；生成项目默认编译到 Java 17）
- **Maven 3.9+**；仓库自带 `mvnw`（下载 Maven 3.10.2）
- 本机生成项目时使用已安装的 Maven 与 JDK；不要求先生成源码的副本

## 构建、测试与安装

```bash
./mvnw clean verify      # 打包 archetype；integration test 会生成临时项目并在其上跑完整 verify
./mvnw clean install     # 安装到本地仓库，供本机 archetype:generate 使用
```

`verify` 的标准集成测试位于 `src/test/resources/projects/basic/`：它用 Archetype 插件把 `com.example.demo:demo` 生成到 `target/test-classes/projects/basic/project/demo`，再执行生成项目的 `verify`（96 个测试、19 条 ArchUnit、Maven Enforcer、JaCoCo、PITest、表归属/外键检查、文档分类分离/可达性/业务映射/Javadoc 检查，以及 `web/` 前端的 typecheck、lint、vitest 与构建）。生成项目不读取本目录的源码。

## 本机生成新项目

先 `./mvnw clean install`，然后进入一个**空目录**：

```powershell
mvn org.apache.maven.plugins:maven-archetype-plugin:3.4.1:generate `
  '-DarchetypeGroupId=org.smm.archetype' `
  '-DarchetypeArtifactId=web-quick-start-domain-archetype' `
  '-DarchetypeVersion=1.0.0' `
  '-DarchetypeCatalog=local' `
  '-DgroupId=com.example.demo' `
  '-DartifactId=demo' `
  '-Dversion=1.0.0-SNAPSHOT' `
  '-Dpackage=com.example.demo' `
  '-DinteractiveMode=false'
```

生成后：

```powershell
cd .\demo
.\mvnw.cmd clean verify
.\mvnw.cmd -pl start spring-boot:run
```

- 完全限定插件坐标可以避免依赖本机 Maven 的 plugin prefix 元数据。
- 不需要 `archetypeCatalog=local` 也能用显式 GAV 生成；加上它可减少远程 catalog 查询警告。
- 不需要先创建 POM；Maven 3.9.9 + maven-archetype-plugin 3.4.1 在空目录使用 standalone POM。
- 如果本机没有 Maven 而只有 JDK，生成新项目这一步仍需要先安装 Maven；生成出来的项目自带 `mvnw`，之后的构建/运行不需要系统 Maven。

## 它是一个真正的 Archetype 工程

- 根 `pom.xml`：`packaging=maven-archetype`，`archetype-packaging` 扩展，`maven-archetype-plugin 3.4.1`。
- `src/main/resources/META-INF/maven/archetype-metadata.xml`：声明 kernel/domain/app/infrastructure/adapter/start 六个模块和文件集。
- `src/main/resources/archetype-resources/`：模板源码。Java 源码在 `__packageInPathFormat__` 路径下；父 POM 用 `${groupId}`/`${artifactId}`/`${version}`，子模块用 `${rootArtifactId}` 指向生成的根项目。
- 根 `src/test/resources/projects/basic/`：标准 `archetype:integration-test`，执行生成的 `verify`，并校验生成目录、包路径、.gitignore 与 mvnw。
- `.gitignore` 等 SCM 点文件依赖 `maven-archetype-plugin` 的 `useDefaultExcludes=false`，否则不会进入 archetype JAR。
- `mvnw`、`.github`、Markdown（`README.md`、`AGENTS.md`、`docs/**`）原样复制（不经过 Velocity），避免 `${{ ... }}` / `${JAVA_HOME-}` 被改写，也避免 Markdown 的 `##` 标题被 Velocity 当成注释删掉。

## 约束与可移植性边界

- 生成项目的规则是**业务无关的**：`kernel`、`domain.<ctx>`、`domain.<ctx>.event`、`app.<ctx>`、`app.workflow.<name>`、`infrastructure.<ctx>`、`infrastructure.integration.<name>`、`infrastructure.config.<name>`、`adapter`、`start`。新增上下文自动受保护。
- 持久化固定为 **MyBatis + XML mapper**，数据库固定为 **SQLite**（运行时与测试同一个库）；长流程用非事务 `*Workflow`，第三方 SDK 只能从 `infrastructure.integration` 进入并且必须在 allowlist 中；integration 在 stereotype 外只额外允许 `@Value`（`org.springframework.beans.factory.annotation`）注入配置，只读 `@Value` 配置适配器放 `infrastructure.config`；同上下文外键允许、跨上下文外键失败。
- 生成项目的 19 条 ArchUnit 规则、导入精确覆盖、事务位置、事件契约、integration 适配器/SDK allowlist、config 适配器白名单、`app.<ctx>` 必须有 `domain.<ctx>`、模块无环、各模块 Enforcer、JaCoCo/PITest 阈值、按表归属检查同上下文外键，以及 `DocumentationTest`（文档可达性、文档分类分离、业务映射覆盖、关键 Javadoc 存在性），都在 [模板架构文档](src/main/resources/archetype-resources/docs/architecture.md) 中逐条列出。
- **不是“任意 Maven + 任意 Java”**：最低 JDK 17、最高支持到 27、Maven 3.9+。旧 JDK/Maven 不保证可构建；这是 Spring Boot 4.2 与工程基线决定的下限。
- 生成项目不依赖任何 `D:\...` 路径、本机 Maven 仓库路径或作者机器的 settings/mirror。但 Archetype 本身要能被 Maven 找到：本机开发用 `mvn install` 装到本地仓库；跨机器使用需把 `org.smm.archetype:web-quick-start-domain-archetype:1.0.0` 发布到你们的 Maven 仓库（未做）。
- 生成项目自带 `mvnw`，之后构建只需要 JDK 17+ 和网络；网络用于下载 Maven/依赖，以及 `start` 的 `frontend-maven-plugin` 首次构建时下载钉死版本的 Node/pnpm 与前端依赖。
- 生成项目带 `web/` 前端工作区（React + TypeScript + antd + Vite，pnpm 锁文件入库）；`start` 模块构建时把 SPA 打进 jar 的 `static/`，详见 [模板前端文档](src/main/resources/archetype-resources/docs/frontend-workspace.md)。
- **本地质量门 + 远端自动闸门已配置**：`main` 已启用 branch protection：required checks 为 `verify (17)`、`verify (25)`（strict），要求 PR、线性历史、禁止强推/删除、要求对话解决，并对管理员生效（`enforce_admins=true`）。直接 push 会被拒绝。
- **仍有两项不能夸大为“绝对防绕过”**：一是若持有管理员令牌，仍可通过 GitHub API 修改保护设置；二是仓库目前只有唯一维护者，CODEOWNERS 已添加，但 `require_code_owner_reviews=false`（开启会锁死自己的 PR）。增加第二维护者后应启用 code owner review。

## 验证记录与详细报告

- [文档分类分离（2026-12-28）：架构约束 vs 业务文档](docs/documentation-separation-2026-12-28.md)
- [MyBatis / SDK 集成 / SQL 归属升级（2026-12-28）](docs/mybatis-integration-upgrade-2026-12-28.md)
- [系统分析与验证报告（2026-12-27）](docs/archetype-and-constraints-2026-12-27.md)
- 历史报告（重构前）：[约束是否足够](docs/constraint-review-2026-12-27.md) 已过时，仅用于对照；以新报告为准。
- [AI 接手友好度审计与改进（2026-12-28）](docs/ai-readiness-2026-12-28.md)
- 生成项目文档入口：[AGENTS.md](src/main/resources/archetype-resources/AGENTS.md)、[README.md](src/main/resources/archetype-resources/README.md)。
- 生成项目架构/工程约束文档（业务无关）：[architecture.md](src/main/resources/archetype-resources/docs/architecture.md)、[coding-guide.md](src/main/resources/archetype-resources/docs/coding-guide.md)、[change-playbooks.md](src/main/resources/archetype-resources/docs/change-playbooks.md)、[interaction-patterns.md](src/main/resources/archetype-resources/docs/interaction-patterns.md)。
- 生成项目示例业务文档（模板示例，可整体替换）：[business-code-map.md](src/main/resources/archetype-resources/docs/business/business-code-map.md)、[sample-interactions.md](src/main/resources/archetype-resources/docs/business/sample-interactions.md)。