# 日盈 Web 资产看板（`web/`）

专注于**只读资产看板**单一功能的轻量 Web 端：登录自建日盈同步账号后，在浏览器中实时查看净资产总览、前日收盘多周期净值对比（`昨日 / 上周 / 上月 / 近3月 / 近1年 / 首次`）、流动性与攒钱目标、多币种符号展示、可交互资产走势图、资产配置环形图、分组账户明细与盘点快照。线上入口：[https://gain.magnusk.top/](https://gain.magnusk.top/)。

## 安全与架构边界

- **严格只读**：服务端代理仅转发登录、会话检查、登出以及只读快照接口（`GET /api/sync/meta`、`GET /api/sync`），**不暴露任何写入路由**（`PUT /api/sync`、修改密码、AI 配置等均返回 404）。
- **严格 CSP**：所有页面与静态资源强制 `default-src 'self'; style-src 'self'; script-src 'self'`。前端严禁使用内联 `style=""` 属性或内联脚本，所有颜色、进度条与图表均使用 CSS 类或 SVG 表达（由 `test/server.test.mjs` 自动化守卫）。
- **零账本持久化与完整隐私遮罩**：刷新/访问令牌仅保存在服务端受控会话中并通过 `HttpOnly` Cookie（`gain_session`）与浏览器绑定；账本业务数据只在页面内存渲染，关闭标签页即清除，`localStorage` 仅存主题、隐藏金额、涨跌配色与显示货币四项非敏感 UI 偏好。开启「隐藏金额」时，所有数值、货币前缀、目标达成状态词、资产配置环形扇区/占比条及走势起伏曲线均同步遮罩。
- **防跨站伪造**：敏感 `POST` 路由强制校验同源 `Origin` 与 `X-Gain-Request: 1` 请求头。

## 核心口径与特性

- **与 Android 端 100% 同源计算（`public/ledger.js`）**：精确对齐余额、投资净投入与手续费归属、前日收盘多周期快照对账（新建/停用/移入移出账户总分严格平账）、近半年（183 天 / 最小 28 天跨度）攒钱目标月数估算、正资产配置占比截断、本地日历日锁定期、收支分类与退款冲销展示（如 `支出 · 餐饮`、`退款 · 冲销购物`）。
- **多币种支持**：自动读取云端快照可选的 `currencyCode`（默认 `CNY`，支持 `CNY ¥`、`USD $`、`JPY JP¥`、`EUR €`、`HKD HK$`、`GBP £`），并支持在网页顶栏或净资产主卡即时切换本地显示货币符号。

## 目录结构

| 文件 | 职责 |
| :--- | :--- |
| `server.mjs` | 零第三方依赖的 Node.js 24+ HTTP 服务与上游同步服务代理、会话持久化、并发 token 刷新去重 |
| `public/ledger.js` | 与 Android `domain/` 同口径的纯前端账本计算模块（余额、净投入、多周期对比、趋势、配置、流动性、账单分类与多币种） |
| `public/app.js` | 原生 ESM 界面渲染、Hero 多周期对比胶囊、趋势图/环形图联动、IME 友好局部账户搜索与只读详情面板 |
| `public/style.css` | 与 Android 端同源的浅/深双主题样式与 Liquid Glass 浮层（见 [docs/DESIGN.md](../docs/DESIGN.md)） |
| `public/index.html` · `icon.svg` · `manifest.webmanifest` | 静态入口与 PWA 清单 |
| `test/ledger.test.mjs` · `test/server.test.mjs` | 账本口径测试与 CSP / 只读路由 / `COOKIE_SECURE` / 会话刷新守卫测试 |

## 环境变量

| 变量 | 默认值 | 说明 |
| :--- | :--- | :--- |
| `ASSETBOARD_UPSTREAM` | `https://gain.magnusk.top` | 上游 Go 同步服务地址（非回环地址强制 `https://`） |
| `HOST` | `127.0.0.1` | 监听地址 |
| `PORT` | `4173` | 监听端口 |
| `COOKIE_SECURE` | `0` | 在 HTTPS 反向代理（如 Caddy / Nginx）后部署时**必须设为 `1`**，以启用 `Secure` Cookie 并通过 `https://` `Origin` 同源校验 |
| `TRUST_PROXY` | `0` | 仅在仅监听本机且前置代理覆写 `X-Gain-Client-IP` 时设为 `1` |
| `SESSION_FILE` | 可选 | 会话持久化 JSON 路径（重启后保留登录态） |

## 本地运行与测试

需要 Node.js 24+（零 `npm install` 依赖）：

```bash
cd web
npm run check   # 语法检查 server.mjs / public/ledger.js / public/app.js
npm test        # 运行全部节点单元测试与只读/CSP 守卫
npm start       # 启动本地服务（默认 http://127.0.0.1:4173）
```

## VPS 更新注意事项

线上部署在 `us-vps:/opt/assetboard-web/`，由 Caddy 统一在 443 分流（示例见 [server/Caddyfile.example](../server/Caddyfile.example)）。

- `us-vps:/opt/assetboard-web/node` 是预置的 Node.js 运行时二进制。
- 更新线上代码时**只替换 `package.json`、`server.mjs` 与 `public/`**，切勿删改 `node` 或清空整个目录。
