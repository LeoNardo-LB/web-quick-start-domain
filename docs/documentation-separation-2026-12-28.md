# 文档分类分离：架构/工程约束 vs 业务文档（2026-12-28）

> 范围：`web-quick-start-domain` archetype 模板。目标：把业务文档与架构/工程约束文档分开，替换示例业务时不需修改约束文档，并用测试闸门防止 AI 再把业务细节写回约束文档。**本轮未修改 `interview-coach`。**

## 1. 决策

- **架构/工程约束（业务无关，长期稳定）**：`docs/architecture.md`、`docs/coding-guide.md`、`docs/change-playbooks.md`、`docs/interaction-patterns.md`。这些文档可以出现 `Example*` 占位符代码片段，但不得出现当前业务类型/上下文名。
- **业务文档（模板示例，生成真实项目后 MUST 替换）**：放到 `docs/business/`：
  - `docs/business/business-code-map.md`（原 `docs/business-code-map.md` 迁入）：示例业务规则、模型、接口、数据表、用例、测试与代码路径；继续作为覆盖契约的固定入口。
  - `docs/business/sample-interactions.md`：从原 `docs/interaction-patterns.md` 抽出的具体示例模板（Gateway/编排/领域事件、时序图、代码入口、失败路径、测试名）。通用选型规则留在 `docs/interaction-patterns.md`。
- **入口文档**：`README.md` 只保留项目定位、构建/运行命令、文档分类导航与业务文档入口；`AGENTS.md` 顶部保留业务无关的架构/工程文档地图与任务路由，**文件尾部**单独设置“业务文档（模板示例；生成真实项目后 MUST 替换）”区，直接链接两份业务文档并写明读取/更新时机。AGENTS 与 README 本身不复制业务类名、接口、表或规则。
- **替换约定**：业务文档和 AGENTS 尾部均明确写“初始为模板示例，真实项目 MUST 替换”；不做“是否已替换”的自动检测，不加占位空文件或生成后脚本。替换时保持文件名/链接不变；增删改名业务文档必须同步 AGENTS 业务表，否则文档闸门失败。

## 2. 闸门

`DocumentationTest` 新增 `architectureAndBusinessDocumentationStaySeparated`（共 7 条测试）：

1. `docs/` 顶层只允许四个固定的架构/工程约束文档；其他 Markdown 必须在 `docs/business/` 下。
2. 四个顶层架构/工程文档 + `AGENTS.md` + `README.md` 不得出现当前项目的：domain/app 顶层类型名、domain 上下文名、app workflow 目录名、`table-owners.properties` 中的表名。

同时保留原检查：Markdown 从 AGENTS 可达、每个 docs 文件被 AGENTS 直接链接、相对链接可解析、业务映射覆盖全部 domain 顶层类型/AppService/Workflow、关键 Javadoc 存在；业务映射入口改为 `docs/business/business-code-map.md`。`verify.groovy` 断言新目录文件存在且旧根路径不再生成。

`coding-guide.md` 的代码示例全部改为 `Example*` 占位符，避免约束文档绑定当前业务类型。

## 3. 验证

- JDK 17 `mvn -B -ntp clean verify`：BUILD SUCCESS；生成项目 97 个测试（kernel 1、domain 25、app 19、infrastructure 13、adapter 9、start 30；start 内 `DocumentationTest` 7 条、`CheckoutFlowTest` 6 条、`ArchitectureTest` 17 条）。
- JDK 25 `mvn -B -ntp clean verify`：BUILD SUCCESS；同样 97 个测试全过，`DocumentationTest` 7 条全过。
- 反向验证（临时副本，不提交）：
  - 在 `docs/architecture.md` 追加业务类名 `Order` 后运行 `DocumentationTest`：失败，报错 `docs/architecture.md must stay business-agnostic but mentions 'Order'`。
  - 将 `docs/business/business-code-map.md` 复制为 `docs/wrong-place.md` 后运行 `DocumentationTest`：失败，报错 `docs/wrong-place.md must live under docs/business/ or be one of the top-level architecture docs [...]`（并触发未链接/可达性失败）。
- 合入方式：feature branch `docs/separate-business-and-architecture-docs` + PR，受现有分支保护 required checks 约束。

## 4. 未做

- `interview-coach` 暂未同步为新的文档分区和闸门（本轮只改 domain archetype）。
- 历史报告/旧文档中的旧路径或旧计数属于历史快照；根 README 与根 AGENTS 已更新当前入口和 97 个测试的计数。