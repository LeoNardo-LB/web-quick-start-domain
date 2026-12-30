# 项目根文档（DDD-lite 多模块骨架）

> 一个 Java 17+ + Spring Boot 4.2 的 DDD-lite Maven 多模块脚手架。
> 重点不是把类名叫 AggregateRoot / ValueObject，而是**让不合法依赖、事务位置和未检查的类真的会让构建失败**。

**AI / 新接手者**：先读 [AGENTS.md](AGENTS.md)（唯一入口：文档地图、MUST 阅读触发、任务路由）。本 README 只做项目总览与导航，不重复架构规则或示例业务细节。

## 文档分类

### 架构 / 工程约束（业务无关，替换业务时保持不变）

| 文档 | 回答什么 |
|---|---|
| [docs/architecture.md](docs/architecture.md) | 包角色、可执行规则、持久化/集成边界、质量门 |
| [docs/coding-guide.md](docs/coding-guide.md) | 逐层写法、命名、注释、测试与完成判据（代码示例为占位符） |
| [docs/change-playbooks.md](docs/change-playbooks.md) | 修改旧业务、加用例/上下文/表/模块、接前端、加外部测试的 P1–P11 作业书 |
| [docs/interaction-patterns.md](docs/interaction-patterns.md) | Gateway / 编排 / 领域事件的业务无关选型与事务/失败语义 |
| [docs/frontend-workspace.md](docs/frontend-workspace.md) | `web/` 前端工作区：目录、命令、Maven 构建接入、测试与门禁 |

### 业务文档（模板自带的示例业务，生成真实项目后 MUST 替换）

| 文档 | 回答什么 |
|---|---|
| [docs/business/business-code-map.md](docs/business/business-code-map.md) | 示例业务的规则、模型、接口、数据表、测试与代码路径 |
| [docs/business/sample-interactions.md](docs/business/sample-interactions.md) | 示例业务如何实现 Gateway / 编排 / 领域事件三种交互 |
| [docs/business/decisions-summary.md](docs/business/decisions-summary.md) | 已拍板决策、已废弃方案、状态与失败边界 |

模板自带一个教学型示例业务（细节全部在 `docs/business/`），仅用于演示三种跨上下文交互和持久化；替换真实业务时只替换 `docs/business/` 与对应代码/测试，架构/工程约束文档不需要改。`DocumentationTest` 会检查：业务文档只放在 `docs/business/`，且 `docs/` 顶层约束文档、`AGENTS.md`、`README.md` 中不出现具体业务类型名或上下文名。

## 快速开始

要求：**JDK 17–27**、**Maven 3.9+**。仓库自带 `mvnw`（首次会下载 Maven 3.10.2），也可以使用本机 Maven。

```bash
./mvnw clean verify     # 测试 + ArchUnit + Enforcer + JaCoCo + PITest + 文档/注释/文档分离检查
./mvnw -pl start spring-boot:run
```

运行前先执行 `./mvnw clean install`：`-pl start` 只运行 start 模块，兄弟模块必须已经在本地仓库（只跑过 `verify` 不够）。

默认端口 `8080`。模板示例业务使用本地 SQLite 文件库（`./data/<artifactId>.db`，WAL），启动时加载 seed；示例接口、curl 与测试清单见 [docs/business/business-code-map.md](docs/business/business-code-map.md)。真实项目的数据源、seed 与接口以业务文档和 `start` 配置为准。

`./mvnw clean verify` 会顺带构建 `web/` 前端：`start` 模块通过 `frontend-maven-plugin` 下载钉死版本的 Node 与 pnpm、执行 `pnpm install --frozen-lockfile`、`pnpm build` 与 `vitest run`，并把静态产物打进 jar 的 `static/`。前端开发时在 `web/` 下运行 `pnpm install`、`pnpm dev`（`/api` 代理到 8080）；详见 [docs/frontend-workspace.md](docs/frontend-workspace.md)。首次构建需要网络。外部服务测试默认排除，用 `./mvnw -Pexternal verify` 手动运行。

## 约束与质量门

执行规则、允许依赖、MyBatis/SDK 边界、事务规则、JaCoCo/PITest 阈值、文档/Javadoc 闸门与已知边界都只在 [docs/architecture.md](docs/architecture.md) 维护；本文件不复制规则表。按任务修改前读 [docs/change-playbooks.md](docs/change-playbooks.md)，写代码前读 [docs/coding-guide.md](docs/coding-guide.md)。

## 明确不做 / 留白

- 不内置 CQRS 框架、outbox、Kafka/事件总线、MapStruct、搜索 DSL、AOP 日志、Security、Actuator；持久化固定 MyBatis + XML mapper，不接 JPA/Hibernate，业务代码不用 `JdbcClient`。
- 数据库固定为 SQLite（运行时与测试同一个库）；切换其它数据库不在骨架已验证范围内。前端固定为 `web/` 下的 React + TypeScript + antd + Vite 工作区。
- 领域事件是进程内同步 `@EventListener`，不是 integration event；跨进程/可靠投递需另行设计 outbox。
- 模板只提供单进程本地事务示例，不做分布式 Saga 补偿。
- 这是 DDD-lite 骨架，不是成品业务系统；规则可以挡住代码，但挡不住删测试、改 POM/阈值或跳过参数。远端仍需 required check 与 CODEOWNERS 才能成为不可绕过的合入闸门。

完整入口与阅读触发以 [AGENTS.md](AGENTS.md) 为准。
