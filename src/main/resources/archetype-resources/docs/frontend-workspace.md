# 前端工作区（`web/`）

> 本文件与具体业务无关：`web/` 的目录、命令、Maven 构建接入、测试与门禁。示例页面调用的 API 契约见 [business/business-code-map.md](business/business-code-map.md)（业务文档，可替换）。

## 1. 技术栈与位置

- `web/` 是一个独立的 pnpm 工作区：React 19 + TypeScript + Vite + antd 6（`@ant-design/icons`）；**不**引入第二个组件库。
- Node 24 与 pnpm 11 的版本由 `start/pom.xml` 的 `frontend-maven-plugin` 钉死，不要求本机或 CI 预装 Node。
- `web/package.json` 的 `name` 生成为 `<rootArtifactId>-web`；锁文件 `web/pnpm-lock.yaml` **MUST** 提交，构建使用 `--frozen-lockfile`。

## 2. 目录结构

```
web/
  index.html
  package.json / pnpm-lock.yaml
  tsconfig.json
  vite.config.ts            # 开发代理 /api -> 127.0.0.1:8080；构建输出到 ../start/target/classes/static
  eslint.config.js
  src/main.tsx
  src/App.tsx               # antd ConfigProvider + App 外层，挂载路由/页面
  src/global.css
  src/api/http.ts           # 唯一的 fetch 封装：非 2xx 错误映射、JSON 解析
  src/api/types.ts          # 与后端 Controller JSON 一一对应的类型
  src/pages/                # 页面组件与页面测试（*.test.tsx）
  src/**/*.test.ts          # vitest 测试
```

- 页面 **MUST NOT** 直接 `fetch`；一律通过 `src/api/` 调用。
- API 基础路径用相对地址 `/api`；开发期由 Vite 代理到后端，生产期由 Spring Boot 同源托管，不写死后端主机。
- 改后端 HTTP 契约时，同步改 `src/api/types.ts`、页面与测试；前端不自行猜测字段。

## 3. 命令（在 `web/` 下执行）

| 命令 | 作用 |
|---|---|
| `pnpm install` | 安装依赖（CI 用 `--frozen-lockfile`） |
| `pnpm dev` | Vite 开发服务器（`127.0.0.1:5173`），`/api` 代理到 8080 |
| `pnpm typecheck` | `tsc --noEmit` |
| `pnpm lint` | `eslint . --max-warnings 0` |
| `pnpm test` | `vitest run`（jsdom 环境） |
| `pnpm build` | `tsc --noEmit && eslint . --max-warnings 0 && vite build` |

## 4. Maven 构建接入

`start/pom.xml` 在 `generate-resources` 阶段依次执行：`install-node-and-pnpm` → `pnpm install --frozen-lockfile` → `pnpm run build` → `pnpm test`。因此：

- `./mvnw clean verify` 会验证前端类型、lint、单测与构建；前端挂了整个构建就红。
- 构建产物只写 `start/target/classes/static`，打进 jar；`web/node_modules/`、`web/dist/` 不入库（见 `.gitignore`）。
- 首次构建需要网络下载 Node/pnpm 与依赖；前端构建的 Node 缓存在 `web/node_modules/.frontend-maven`，`mvn clean` 不删除它。
- CI 矩阵（JDK 17 与 25）各自完整执行 `clean verify`，不为前端单独加 job。

## 5. 测试与门禁

- 测试框架：vitest + `@testing-library/react` + jsdom；API 模块用 `vi.mock` 打桩，不依赖真实后端或时序。
- 至少覆盖：`src/api/http.ts` 的错误映射（非 2xx、ProblemDetail.detail、空响应体）与示例页面的关键交互（加载 → 操作 → 展示结果）。
- 前端不设覆盖率阈值；`tsc --noEmit`、`eslint . --max-warnings 0` 与 `vitest run` 都是硬门禁。
- ESLint 配置：typescript-eslint `recommended` + `react-hooks`（`rules-of-hooks`、`exhaustive-deps`）+ `react-refresh`。

## 6. 已知边界

- `DocumentationTest` 的文档可达性检查按**路径段**跳过 `node_modules`、`target`、`.git`；新增 `web/` 下的 Markdown 若要被检查，MUST 在 `AGENTS.md` 直接链接。
- 前端是单页应用，不提供 SSR；路由与鉴权不在骨架范围内，需要时另行设计并补测试。
- `web/` 不是 Maven 模块；它由 `start` 的插件构建，因此 `mvn -pl start` 也要能单独下载 Node/pnpm。
