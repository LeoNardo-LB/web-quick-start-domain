# AGENTS.md

这个仓库是 **Maven Archetype 源仓库**，不是生成后的业务项目。`src/main/resources/archetype-resources` 是模板；生成项目自己的 `AGENTS.md` 在模板里面。

## 硬规矩

1. 改模板后运行 `./mvnw clean verify`。它会打包 archetype 并执行标准 integration test：生成一个全新项目，再跑生成项目的 85 个测试（含 JaCoCo、PITest、SQL 外键检查）。必须绿。
2. 不要通过删除/弱化生成项目的测试、规则或 Enforcer 来让构建变绿；修模板代码。
3. 规则必须按包角色写，不能写 `order`/`inventory`/`payment` 之类业务名单。新增业务上下文不得要求改架构测试。
4. 不能机器检查的内容只能写成“建议”，不能写成硬约束。能写成 Enforcer / ArchUnit / 测试的，就写检查。
5. 保持模板参数化：根包用 `${package}`，根 GAV 用 `${groupId}`/`${artifactId}`/`${version}`，子模块 parent 用 `${rootArtifactId}`，Java 路径用 `__packageInPathFormat__`。不要把源仓库的坐标或 `org.smm.archetype` 写回模板。
6. 不要把本机路径、Maven settings、mirror、本地仓库路径写进模板或生成项目。
7. 不要提交 `.openidea/` 或其他 IDE 本地状态。

## 关键位置

- 根 `pom.xml`：`maven-archetype` 打包与 Archetype 插件版本。
- `src/main/resources/META-INF/maven/archetype-metadata.xml`：模块与文件集声明。
- `src/main/resources/archetype-resources/start/src/test/java/__packageInPathFormat__/ArchitectureTest.java`：16 条架构规则。
- `src/main/resources/archetype-resources/<module>/pom.xml`：每层 Enforcer。
- `src/test/resources/projects/basic/`：标准 Archetype integration test（goal=verify + verify.groovy）。
- `docs/archetype-and-constraints-2026-12-27.md`：本轮系统分析与验证证据。

## 验证生成物

`mvn verify` 已覆盖生成与构建；需要本机手工试时，`mvn clean install` 后按根 README 的空目录命令生成，再在生成项目里 `./mvnw clean verify`。**不要**用仓库当前目录生成，否则会覆盖 archetype 源。