# 日盈账号与同步服务

这是「日盈」的可选自建后端：**账号认证 + 每个用户一份不透明的备份快照**。

它不解析账本，不参与合并，也不保存第二套数据模型。App 仍然是本地优先的：不登录时行为完全不变；登录后把现有的 `BackupFile` JSON 上传到这里，换设备或重装时再下载回来。两边都改过时，合并由客户端在本机完成（记录级 LWW），服务端仍只是一个带 revision 的哑快照存储。

> 生产入口为 `https://gain.magnusk.top`。网页和 Android 的「设置 › 账号与同步」共用美国 VPS 上的同步服务。

## 设计边界

- **账号由管理员创建**。没有 `/register`，没有邮件找回；密码由管理员在服务器上重置。
- **每个用户一份快照**。同步是整份上传/下载，不是逐条增量。服务端不做合并；客户端拿到两边快照后按记录合并，再把结果上传。
- **服务端可读**。数据以明文 SQLite 保存，TLS 只保护传输；你作为服务器管理员能看到所有账号的数据。这是有意选择的简单性，不做端到端加密。
- **单实例**。SQLite + 进程内限流；不需要 Redis，也不支持多副本。

## 本地运行

需要 Go 1.27+。

```bash
cd server
go test ./...
go build -o bin/assetboard-server ./cmd/assetboard-server

# 建账号：密码从 stdin 读，不接受命令行参数；-db 要写在用户名前面
printf 'a-long-password\n' | ./bin/assetboard-server user add -db ./data/assetboard.db alice

# 启动
./bin/assetboard-server serve -addr 127.0.0.1:8090 -db ./data/assetboard.db
curl -s http://127.0.0.1:8090/healthz
```

`user add` 在终端里会要求输入两次密码；从管道读取时只读一次。

### 管理员命令

```text
assetboard-server serve [flags]
assetboard-server user add [flags] <username>
assetboard-server user passwd [flags] <username>
assetboard-server user list [flags]
assetboard-server user disable [flags] <username>
assetboard-server user enable [flags] <username>
assetboard-server backup [flags] -out <file>
assetboard-server version
```

> Go 的 `flag` 在遇到第一个位置参数后停止解析，所以 `<username>` 必须放在 `-db` 等参数之后。

- `user passwd` 会撤销该用户所有已登录会话。
- `user disable` 会撤销所有会话；`enable` 只是恢复登录。
- `backup` 用 SQLite `VACUUM INTO` 写一份一致副本，**拒绝覆盖已存在的文件**。

### 配置

| 环境变量 | 默认值 | 说明 |
|---|---|---|
| `ASSETBOARD_ADDR` | `:8090` | 监听地址 |
| `ASSETBOARD_DATA_DIR` | `./data` | 数据目录 |
| `ASSETBOARD_DB` | `<data-dir>/assetboard.db` | 数据库路径 |
| `ASSETBOARD_ACCESS_TTL` | `1h` | 访问令牌有效期（`expiresIn: 3600`） |
| `ASSETBOARD_REFRESH_TTL` | `87600h` | 刷新令牌有效期（默认 10 年，每次轮换重新计时） |
| `ASSETBOARD_MAX_BLOB_BYTES` | `67108864` | 单份快照上限（64 MiB，对齐客户端 `MAX_BACKUP_BYTES`） |
| `ASSETBOARD_HISTORY` | `10` | 每个用户保留的版本数（含当前） |
| `ASSETBOARD_TRUST_PROXY` | `false` | 信任反代覆盖的 `X-Gain-Client-IP`（未带时取 `X-Forwarded-For` 最右跳）；只有放在本机 Caddy 后面时才开 |

对应的命令行参数：`serve -addr -data-dir -db -history -trust-proxy`；管理命令只接受 `-db`。

## HTTP API

所有请求和响应都是 JSON（快照本身除外）。错误统一为：

```json
{"error":{"code":"conflict","message":"snapshot changed on the server"},"revision":2}
```

| 方法 | 路径 | 认证 | 说明 |
|---|---|---|---|
| `GET` | `/healthz` | 否 | `{"status":"ok","version":"0.1.0"}` |
| `POST` | `/v1/auth/login` | 否 | `{username,password}` → 令牌与用户 |
| `POST` | `/v1/auth/refresh` | 否 | `{refreshToken}` → 新的一对令牌（支持 `Idempotency-Key` 防止重试误触发家族撤销） |
| `POST` | `/v1/auth/logout` | 否 | `{refreshToken}`，撤销整个令牌家族，204 |
| `POST` | `/v1/auth/password` | 是 | `{oldPassword,newPassword}`，修改密码，返回新的令牌与用户 |
| `GET` | `/v1/me` | 是 | 当前用户 |
| `GET` | `/v1/me/ai` | 是 | 获取该账号同步的 AI 配置（`baseUrl`、`model`、`apiKey`、`updatedAt`） |
| `PUT` | `/v1/me/ai` | 是 | 更新该账号同步的 AI 配置（按 `updatedAt` 覆盖较旧值） |
| `GET` | `/v1/sync/meta` | 是 | 版本、哈希、格式版本、大小；没有快照时 `revision: 0` |
| `GET` | `/v1/sync` | 是 | 最新快照原文；没有时 404 |
| `PUT` | `/v1/sync` | 是 | 上传新快照，见下 |
| `GET` | `/v1/sync/revisions` | 是 | 最近版本列表，新的在前 |
| `GET` | `/v1/sync/revisions/{n}` | 是 | 指定版本原文 |

登录成功返回（修改密码成功也返回同样结构的一对新令牌）：

```json
{
  "accessToken": "…",
  "refreshToken": "…",
  "expiresIn": 3600,
  "user": {"id":"…","username":"alice"}
}
```

改密码的错误码：新密码不合法为 400 `invalid_password`，新旧相同为 400 `same_password`，旧密码错误为 401 `invalid_old_password`。

### 上传与并发

`PUT /v1/sync`：

- `If-Match: <revision>`：客户端上次看到的版本。首次上传用 `0`，只有服务器还没有快照时才成功。
- 服务器当前版本与 `If-Match` 不一致时返回 **409**，并带上当前版本；不会覆盖。客户端拿到 409 后重新 `GET`、合并、再重试，这是正常的读-合并-重试信号，不是需要用户裁决的冲突。
- `X-Content-Hash: <64 位小写十六进制>`：可选。客户端的内容哈希（见下）；不传时服务器对请求体做 SHA-256。
- 请求体必须是 JSON 对象，且包含合法的 `formatVersion`（1–1000）和 `schemaVersion`（1–10000）；其余内容原样保存。
- 成功返回 `{"revision": n}`，并带 `ETag` 与 `X-Revision`。

下载时的响应头：

```
ETag: "3"
X-Revision: 3
X-Content-Hash: <客户端上传的内容哈希>
X-Format-Version: 20
X-Schema-Version: 18
X-Updated-At: 1793075494
```

`GET /v1/sync` 支持 `If-None-Match`（含 `W/"n"`），命中返回 304。

### 内容哈希怎么算

客户端对 `BackupFile` 做 canonical JSON 序列化（UTF-16 键序、行按 rowKey 排序、`exportedAt` 置 0、ECMAScript 数字文本；见 `docs/sync-merge-semantics.md` §7），取 UTF-8 字节的 SHA-256 小写十六进制。服务端不重算，只在客户端自报缺失时对原始请求体做 SHA-256。

服务端**不重算**这个值，只保存并在 `meta`/响应头里原样返回。它只用于判断“内容有没有变”，不参与鉴权；即使客户端算错，最坏结果也只是多传一次。版本号与 `If-Match` 才是并发控制的依据。

## 安全模型

- 密码：Argon2id（32 MiB / 3 轮 / 并行度 1），参数写在 PHC 字符串里，以后可以调高而不影响旧密码。
- 令牌：32 字节随机数，数据库只存 SHA-256；不是 JWT，删除一行即可撤销。
  - 访问令牌默认 1 小时（`ASSETBOARD_ACCESS_TTL` 可调）。
  - 刷新令牌默认 10 年（`ASSETBOARD_REFRESH_TTL` 可调），每次使用都轮换；**旧刷新令牌再次出现会撤销整个家族**（视为泄露），客户端重试可携带 `Idempotency-Key` 避免网络抖动误撤销。
  - 改密码、禁用账号会撤销该用户全部会话。App 内改密码需要旧密码；成功后这次请求会拿到一对新令牌，当前设备保持登录，其他设备需要重新登录。旧密码错误按用户限流（默认 5 次 / 5 分钟）。
- 登录限流：每个 IP 与用户名组合 10 次 / 5 分钟，每 IP 总计 20 次 / 5 分钟（进程内固定窗口）。某个来源输错不会锁住其他来源；成功登录会清除该来源与账号组合的计数。达到限制时返回 `Retry-After`。
- 用户名 3–32 位（字母、数字、`.` `_` `-`，不区分大小写）；密码 8–256 字节。
- 服务只应在 TLS 后面运行；默认只监听本机回环地址，由 Caddy 反代。
- 日志只记录方法、路径、状态码、耗时、IP，不记录请求体、密码或令牌。
- 数据（含账本快照与 `user_ai_configs` 中的账号同步 AI API Key）在磁盘上是明文，按账号严格隔离。请限制 VPS 的 SSH 访问、保护 `/opt/assetboard/data` 和备份目录。

后端服务默认不信任客户端提供的 IP。只有网页服务与同步服务均仅监听本机、且前置代理始终用真实来源地址**覆盖** `X-Gain-Client-IP` 时，才分别为网页服务设置 `TRUST_PROXY=1`、为同步服务启用 `-trust-proxy`（同步服务优先读取合法的 `X-Gain-Client-IP`，未携带时仅取反代追加在 `X-Forwarded-For` 最右端的合法 IP）；例如 Caddy 在两个 `reverse_proxy` 块中均配置 `header_up X-Gain-Client-IP {remote_host}`。否则用户可伪造来源地址绕过按 IP 的限制。

## 部署到 VPS

美国 VPS 使用 systemd 运行网页和同步服务，由 Docker Caddy 在 HTTPS 443 接入，并通过私有网桥转发。以下是 Caddy 与后端直接运行在同一主机上的部署示例。

1. 建用户和目录（数据属主是运行服务的 `assetboard` 用户）：

   ```bash
   sudo useradd --system --no-create-home --shell /usr/sbin/nologin assetboard
   sudo install -d -m 755 /opt/assetboard
   sudo install -d -m 700 -o assetboard -g assetboard /opt/assetboard/data
   sudo install -d -m 700 /var/backups/assetboard
   ```

2. 把编译好的静态二进制放到 `/opt/assetboard/assetboard-server`，写 systemd 单元并启动：

   ```ini
   [Unit]
   Description=AssetBoard account and sync server
   After=network-online.target
   Wants=network-online.target

   [Service]
   User=assetboard
   Group=assetboard
   WorkingDirectory=/opt/assetboard
   ExecStart=/opt/assetboard/assetboard-server serve -addr 127.0.0.1:18090 -db /opt/assetboard/data/assetboard.db -trust-proxy
   Restart=always
   UMask=0077
   NoNewPrivileges=true
   PrivateTmp=true
   ProtectSystem=strict
   ProtectHome=true
   ReadWritePaths=/opt/assetboard/data
   ```

   ```bash
   sudo systemctl enable --now assetboard
   curl -fsS http://127.0.0.1:18090/healthz
   ```

3. 配置 Caddy，将 API 和健康检查转发到同步服务，其余请求转发到网页服务：

   ```caddyfile
   gain.magnusk.top {
       encode zstd gzip
       @sync path /v1 /v1/* /healthz
       handle @sync {
           reverse_proxy 127.0.0.1:18090 {
               header_up X-Gain-Client-IP {remote_host}
           }
       }
       handle {
           reverse_proxy 127.0.0.1:14173 {
               header_up X-Gain-Client-IP {remote_host}
           }
       }
   }
   ```

   ```bash
   sudo caddy validate --config /etc/caddy/Caddyfile
   sudo systemctl reload caddy
   curl -fsS https://gain.magnusk.top/healthz
   ```

4. 备份：`assetboard-backup.timer` 每天运行，备份放在 `/var/backups/assetboard`。用 `systemctl list-timers assetboard-backup.timer` 查看上次和下次运行时间。

> 目标机器若已有 Docker 和 Caddy，也可以按 `compose.example.yaml` 用容器部署；此时服务地址改成 `assetboard:8090`，并让 Caddy 和容器在同一个 Docker 网络里。不要发布 8090 到公网。

## 备份与恢复

每天一份一致副本，保留 7–30 天：

```bash
# 立即备份一份（文件名带时间戳，拒绝覆盖同名文件）
sudo systemctl start assetboard-backup.service
sudo ls -lh /var/backups/assetboard
```

`backup` 拒绝覆盖同名文件，所以同一天重复执行会失败，这是有意的。恢复（先停服务）：

```bash
sudo systemctl stop assetboard
sudo cp /var/backups/assetboard/assetboard-2026-10-31-031700.db /opt/assetboard/data/assetboard.db
sudo rm -f /opt/assetboard/data/assetboard.db-wal /opt/assetboard/data/assetboard.db-shm
sudo chown assetboard:assetboard /opt/assetboard/data/assetboard.db
sudo chmod 600 /opt/assetboard/data/assetboard.db
sudo systemctl start assetboard
curl -fsS https://gain.magnusk.top/healthz
```

## 测试

```bash
go test ./...
go test -race ./...
```

覆盖的关键行为：

- 用户 A 读不到用户 B 的快照（HTTP 与 store 两层）；
- 同一 `If-Match` 的并发上传只有一个成功，另一个得到 409；
- 没有 `If-Match` 不能覆盖已有快照；
- 访问令牌过期、刷新令牌轮换、旧刷新令牌重放会撤销整个家族；
- 登出、禁用账号后所有会话失效；
- 登录限流、请求体上限、非法 JSON / 格式版本 / 内容哈希；
- 历史版本裁剪、按版本下载、`If-None-Match` 304；
- `backup` 产物可被重新打开，且拒绝覆盖已有文件。

## 尚未实现

- 逐行增量同步（客户端仍然整份上传；合并只在客户端发生）。
- 端到端加密。
- Web 管理界面、邮件找回、开放注册、配额、审计日志。
- 多实例 / 外部数据库。

Android 端已完整接入读写同步：刷新令牌用 Android Keystore 保存，多档案各自使用一个本地数据库，上传发送 `If-Match`（乐观并发）与 `X-Content-Hash`（canonical 内容哈希），合并、墓碑与坏版本协商全部在客户端完成。Web 端为只读资产看板：通过 HttpOnly Cookie 维护会话，仅调用 `GET /v1/sync` 与 `/v1/sync/meta` 拉取快照展示，不写入云端也不参与合并。服务端的接口与哑存储语义保持不变。
