# 千禾小铺 · 插画售卖小程序后端（微信云托管）

基于**微信云托管 Spring Boot + MySQL + 腾讯云 COS** 的全栈后端，由原微信云开发云函数后端完整迁移而来，API 契约 100% 兼容。前端在 `../zhouShop-wechat`（小程序 + 管理后台）。

> 需求来源：`../插画小程序需求修改说明.md`（v6，10 个修改点）。

## 技术栈与分层

```
小程序 wx.cloud.callContainer ─┐
                               ├─→ ApiController → ActionRouter → Service → MyBatis DAO
管理后台 fetch HTTPS 公网域名 ─┘                              ├─ MySQL (zhou_shop, 7 表)
                                                              └─ COS (原图私有 / 预览 / 成品)
```

- **Controller**：统一 `POST /api` 入口，解析 `{action,data}`、读网关注入的 `X-WX-OPENID`、包装统一响应。
- **Router**：action → handler 映射 + 四级鉴权（public/buyer/bind/admin），不写业务。
- **Service**：全部业务规则（认证、目录、订单、藏品、水印、管理后台），不依赖 HTTP 对象。
- **DAO**：MyBatis 注解 Mapper，7 张表对应原 7 个云开发集合。
- **基础设施**：集中配置环境变量校验、类型化 `BizError` + 统一响应、结构化日志（requestId 贯穿、敏感信息打码）、CORS、健康检查 `/health`。

## 关键业务规则（对齐 v6）

- 比价自动切打包：单买合计 > 打包价 → 切 package + 本期全部未购图，不弹窗。
- 已购图不重复扣费；本 QQ 本期建单/购买达上限则拒单。
- 下单不发展品权限；`order.pay` 幂等抢占 `payStatus 0→1` 后逐张发 `user_pic`。
- 藏品移动：水印合成成功写 `watermarkStatus=done` + `outFileUrl`，从未打水印移入已打水印；预览阶段显示缩略图、成品阶段显示水印图，名称通过 `picName` 快照不错位。
- 批量水印：固定模板（java.awt + 随包中文字体，平铺/-22°/透明/无损 PNG）、署名仅汉字且字数=档位（1/2/4）、QQ 只读快照、本批锁定不可重做、新批可换名（`lastSignature` 记忆）、部分成功互不影响。
- 原图保护：高清原图 `originUrl` 是 COS 私有 Key，接口绝不返回；合成读原图、输出无损成品。

## 快速开始

1. 按 [docs/CLOUDRUN-DEPLOY.md](docs/CLOUDRUN-DEPLOY.md) 准备云托管环境 `prod-d1gcnstiz5634f0dc`、MySQL、COS。
2. 执行 `src/main/resources/db.sql` 建库建表。
3. 配置环境变量（见 `.env.example`）：MySQL、`ADMIN_SECRET`、COS 密钥等。
4. 部署 `zhoushop-api` 服务（Dockerfile 多阶段构建，Java 17）。
5. （可选）用 `--seed` 灌入演示数据。

## 本地编译与测试

```bash
mvn clean test        # 业务规则单测（署名/比价/QQ/订单号等）
mvn clean package     # 打可执行 jar
```

## 目录结构

```
src/main/java/com/tencent/wxcloudrun/
├── WxCloudRunApplication.java    启动 + MapperScan
├── config/     ApiResponse / AppConfig / WebConfig(CORS)
├── common/     ErrorCode / BizError / Assert / RequestContext
├── controller/ ApiController / HealthController / IndexController
├── router/     ActionRouter（action 映射 + 鉴权）
├── service/    Auth / Catalog / Order / Collection / Config / Watermark / Admin / Seed
├── dao/        7 个 MyBatis Mapper
├── domain/     7 个实体
├── storage/    CosStorage（替代云函数 uploadFile/downloadFile）
└── util/       Ids / Jsons / Masks
src/main/resources/
├── application.yml   环境变量映射
├── db.sql            7 张表 + 默认配置
└── fonts/watermark.ttf  中文字体（水印署名渲染）
```

## 说明

- 支付为模拟模式，真实微信支付接入位已预留（见部署文档第 6 节）。
- 中文字体约 22MB 随包打入镜像；如需瘦身可用 fonttools 子集化后替换。
- API 契约与错误码见原工程 `../zhouShop-wechat/docs/ARCHITECTURE.md`。
