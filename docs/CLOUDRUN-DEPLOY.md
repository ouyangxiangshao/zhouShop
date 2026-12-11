# 千禾小铺 · 微信云托管部署指南（环境 prod-d1gcnstiz5634f0dc）

> 本工程是把原 `zhouShop-wechat` 云函数后端完整迁移到**微信云托管 Spring Boot** 的后端服务。
> API 契约（`{action,data}` → `{code,message,data,requestId}`）与原云函数 100% 一致，小程序前端已切换为 `wx.cloud.callContainer` 调用，无需改动业务逻辑。

---

## 0. 架构一览

```
小程序 (zhouShop-wechat/miniprogram)   管理后台 (admin-web)
   │ wx.cloud.callContainer                │ fetch HTTPS 公网域名
   │ X-WX-OPENID（网关注入，不可伪造）        │ __adminSecret 校验
   └───────────────┬───────────────────────┘
                   ▼
        云托管服务 zhoushop-api（本工程，Spring Boot :80）
           ApiController → ActionRouter → Service → MyBatis DAO
                   ├── MySQL（zhou_shop，7 张表）
                   └── 腾讯云 COS（预览/私有原图/水印成品）
```

买家 openid 由云托管网关注入请求头 `X-WX-OPENID`，后端据此隔离数据，不可伪造。

---

## 1. 前置准备（一次性）

### 1.1 开通云托管环境
- 环境 ID：`prod-d1gcnstiz5634f0dc`（你已提供）。
- 确认该环境已开通**云托管**能力。

### 1.2 准备 MySQL
二选一：
- **云托管内 MySQL**：控制台 → 云托管 → MySQL → 开通，拿到内网地址、账号、密码。
- **自建 MySQL**：需与云托管服务网络互通（同 VPC）。

初始化表结构：把 `src/main/resources/db.sql` 在 MySQL 客户端执行一遍（会创建 `zhou_shop` 库与 7 张表 + 默认配置）。

### 1.3 准备 COS 存储桶
1. 腾讯云控制台 → 对象存储 COS → 创建存储桶，例如 `zhoushop-1300000000`，地域 `ap-shanghai`（与服务同地域最佳）。
2. 权限建议设为**私有读写**（本工程对预览图/成品统一返回带签名临时 URL，不依赖公网读）。
3. 在访问管理 CAM 创建子用户，授予该桶的 `PutObject / GetObject / DeleteObject` 权限，拿到 `SecretId` / `SecretKey`。
4. 目录约定：`origin/` 存高清原图（私有、仅后端读取）、`out/` 存成品与预览、封面/种子也在 `out/seed/`。

---

## 2. 部署后端服务

1. 云托管控制台 → 新建服务，服务名填 **`zhoushop-api`**（必须与 `miniprogram/utils/api.js` 的 `CONTAINER.service` 一致）。
2. 部署方式选**代码仓库**或**上传代码包**（本工程根目录，含 Dockerfile）。容器端口填 **80**（与 Dockerfile `EXPOSE` 一致）。
3. 在「服务设置 → 环境变量」填入 `.env.example` 中列的真实值：
   - `MYSQL_ADDRESS` / `MYSQL_DATABASE=zhou_shop` / `MYSQL_USERNAME` / `MYSQL_PASSWORD`
   - `ADMIN_SECRET`（强随机串）
   - `COS_SECRET_ID` / `COS_SECRET_KEY` / `COS_BUCKET` / `COS_REGION`
   - `HTTP_ADMIN_TOKEN`（可选，管理后台 HTTP 通道令牌；不填则管理端用 ADMIN_SECRET 校验）
   - `PAY_MODE=mock`
4. 部署完成后确认服务状态为「正常」，访问健康检查：
   ```
   https://zhoushop-api-xxxx.ap-shanghai.app.tcloudbase.com/health
   ```
   应返回 `{"status":"UP",...}`。

### 2.1 灌入种子数据（可选，演示用）
1. 把 `zhouShop-wechat/assets/seed/previews/` 与 `originals/` 两个目录上传到云托管服务可访问路径（或本地开发机）。
2. 临时用 `--seed` 启动一次实例（**正式环境请勿开启**）：
   ```
   java -Djava.awt.headless=true -jar app.jar --seed \
        --app.seed-dir=/path/to/previews \
        --app.seed-origin-dir=/path/to/originals
   ```
   会上传 27 张示例图到 COS 并写入 3 期 × 9 张插画。
3. 正式数据请通过管理后台「期管理 / 插画管理」录入，图片先上传 COS 再把 Key 填入 `previewUrl` / `originUrl`。

---

## 3. 小程序前端配置

`zhouShop-wechat/miniprogram/utils/api.js`：
```js
const CONTAINER = {
  env: 'prod-d1gcnstiz5634f0dc',
  service: 'zhoushop-api',
};
```
`miniprogram/app.js` 的 `globalData.env` 也已设为 `prod-d1gcnstiz5634f0dc`。

在微信公众平台配置 **downloadFile 合法域名**：填入 COS 桶域名（形如 `zhoushop-1300000000.cos.ap-shanghai.myqcloud.com`），否则「下载成品到相册」会失败（图片列表展示用的是 image 组件，不受此限制）。

用微信开发者工具打开 `zhouShop-wechat`，编译即可走通完整流程。

---

## 4. 管理后台配置

`zhouShop-wechat/admin-web/config.js`（已按当前部署填好）：
- `apiBase`：`https://zhoushop-api-358455-6-1548179612.sh.run.tcloudbase.com/api`
- `adminSecret`：必须与云托管环境变量 `ADMIN_SECRET` 的值完全一致（当前已填入示例强随机串，若云托管用了别的值请同步修改）。

> 注意：`app.js` 中 `getApiBase()` 以 `config.js` 的固化地址优先，浏览器 localStorage 里的旧地址不会覆盖它；`index.html` 脚本版本号已递增以绕开缓存。改完配置后建议强制刷新（Cmd+Shift+R）。

本地预览：`cd admin-web && python3 -m http.server 8765` → 打开 `http://localhost:8765/`。

---

## 5. 冒烟验证清单

- [ ] `GET /health` 返回 UP
- [ ] 小程序打开 → 微信登录 → 绑定 QQ
- [ ] 首页显示期封面 → 进入选图页
- [ ] 勾选 3 张（2.97 元）自动切打包（2.33 元）
- [ ] 去支付 → 支付成功 → 藏品「未打水印」
- [ ] 多选 → 批量水印（填 2 字署名）→ 完成回「已打水印」
- [ ] 已打水印图下载成品，水印清晰、无变形
- [ ] 管理后台各模块数据正常显示、可编辑

---

## 6. 支付接入说明

当前为**模拟支付**：`order.create` 后调用 `order.pay` 即模拟成功并发权限，可完整演示。
`OrderService.pay` 已实现幂等抢占（`payStatus 0→1`）、金额校验、状态校验；真实支付回调复用其发权限逻辑：
1. 接微信支付 JSAPI 统一下单，返回 prepay 参数给小程序调 `wx.requestPayment`；
2. 支付结果通知走云托管 HTTP 端点，验签 + 金额校验后调用 `OrderService.pay` 内部逻辑；
3. 切换环境变量 `PAY_MODE=wechat`。

---

## 7. 与原云函数实现的差异说明

| 维度 | 云函数版 | 云托管版（本工程） |
|---|---|---|
| 运行时 | Node.js 云函数 | Java 17 Spring Boot 容器 |
| 数据库 | 云开发 NoSQL 7 集合 | MySQL 7 张表 |
| 身份 | `cloud.getWXContext().OPENID` | `X-WX-OPENID` 请求头（网关注入） |
| 图片存储 | 云存储 fileID | COS Key + 签名 URL |
| 水印合成 | @napi-rs/canvas + TTF | java.awt + 同款 TTF（平铺/-22°/透明/无损 PNG） |
| API 契约 | `{action,data}` | **完全一致** |

业务规则（比价、限购、幂等、藏品移动、署名记忆、本批锁定、原图保护）逐条对齐需求 v6，见 `ARCHITECTURE.md`（原工程 docs）。
