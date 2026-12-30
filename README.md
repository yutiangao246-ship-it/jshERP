# jshERP 安全加固版

本仓库是基于开源项目 **jshERP**（Apache-2.0）派生的独立维护分支（`feat/webflux-migration`），已完成安全加固、外部通信清理，并将后端升级至 **Spring Boot 4.0.10 + JDK 25 + Spring WebFlux（Reactor Netty）** 与 **fastjson2**，保持与原有数据库表结构及前端交互协议兼容。

> **开源声明与来源说明**：本项目遵守 [Apache-2.0](LICENSE) 协议，衍生自上游开源项目 `jshERP`。相关修改说明见下方“主要安全改动”。

## 功能模块

包含进销存、财务与生产管理等核心模块：

- 零售管理、采购管理、销售管理、仓库管理
- 财务管理、报表查询
- 商品管理、基本资料、系统管理、多租户隔离

## 主要安全改动

相比上游基线提交（`bbd50a87`），本分支主要完成以下加固：

### 1. 移除外联埋点与官网跳转
- 移除 `jshERP-web/public/index.html` 与 `jshERP-web/src/permission.js` 中的百度统计（`hm.baidu.com` / `_hmt`）。
- 取消第三方自动翻译脚本加载，并将 `jshERP-web/public/static/translate.js` 替换为无网络请求的本地空存根。
- 移除前端硬编码的 `cloud.gyjerp.com` / `cloud.huaxiaerp.*` 官网跳转与提示逻辑。
- 管理员登录 SMTP 邮件提醒默认关闭（由 `security.admin-login-email-notify` 控制，默认 `false`）。

### 2. 权限校验与接口防护
- 补齐用户、角色、权限关系与租户管理接口的角色级与租户级鉴权，阻止同租户低权限用户越权操作及跨租户访问/枚举：
  - 保护 `/user/*`、`/userBusiness/*`、`/role/*`、`/tenant/*`（含 `/tenant/info`、`/tenant/checkIsNameExist`、`/tenant/add`）。
  - 禁止非超管将用户改名为 `admin`（去空格、忽略大小写），并在 `insertUser` 中补齐重名校验。
  - 禁止通过 `UserBusinessService.updateUserBusiness` 切换 `type` 绕过角色/系统功能校验，将菜单、租户、插件、平台配置、字典等系统管理功能（如 `16`、`18`、`245`、`258`、`260`）纳入限制列表。
  - 加固 `updateOneValueByKeyIdAndType` 的事务边界、空值校验与键名归一化；保障普通子账号新增客户/仓库自动授权及租户管理员编辑自身资料（`UserModal.vue`）等正常业务流程。
- `/user/registerUser` 强制校验 `register_flag == "1"`，并忽略客户端传入的 `userNumLimit`、`expireTime`、`ismanager`、`isystem`、`status`、`tenantId`、`roleId` 等特权字段；超管通过 `/tenant/add` 建租户保持可用。
- 收敛 `LogCostFilter`（WebFlux `WebFilter`）免登录白名单：移除 `/doc.html`、`/v2/api-docs`、`/v3/api-docs`、`/webjars/**`、`/api/plugin/tenant-statistics/tenantClean` 及 `/systemConfig/static/**` 的未授权放行，并拒绝路径中的 `..`、`%2e`、`%2f`、`%25`、`\` 与空字节；API 会话保持仅认 `X-Access-Token` 请求头以降低 CSRF 风险，`HttpOnly; SameSite=Lax` Cookie 仅用于只读静态附件 `GET /systemConfig/static/**`。
- OpenAPI 3 / Swagger UI（`springdoc-openapi-starter-webflux-ui` 与 `Swagger2Config`）默认全部关闭，仅当 `swagger.enabled=true`（或环境变量 `SWAGGER_ENABLED=true`）时启用，且仍需登录访问。
- `PlatformConfigService.getInfoByKey` 改为白名单模式，屏蔽 `email_*`、`*smtp*`、`*auth_code*`、`aliOss*`、`weixin*` 等敏感配置读取，`activation_code` / `app_activation_code` 仅允许超管读取。

### 3. 文件安全、密码与配置加固
- `SystemConfigService.deleteFileByPathList` 与 `/systemConfig/static/**` 强制校验路径规范化、目录边界、业务前缀白名单及符号链接，阻止 `..` / 编码穿越、已删除目录暴露及跨租户读取；拒绝已禁用、已删除或状态为空用户的静态附件访问。
- `Tools.hashPassword` / `verifyPassword` 引入兼容 `varchar(50)` 的加盐 `PBKDF2WithHmacSHA256`（`p1$...`）哈希校验，同时向后兼容历史 32 位 MD5 哈希。
- `jshERP-boot/docs/jsh_erp.sql` 保持原有 32 张表结构不变，移除初始账号的无盐 MD5 弱哈希并替换为 `p1$...` 哈希（演示账号 `test123` 默认禁用 `status = 2`）。
- `jshERP-boot/src/main/resources/application.yml` 移除 `allowMultiQueries=true` 与硬编码弱口令，改为 `useSSL=true` 和环境变量占位符。
- `ErpApplication` 迁移至 `fastjson2 2.0.67`（默认关闭 autoType），仅启用 `JSONReader.Feature.SupportSmartMatch` 以兼容历史接口字段大小写。
- `QueryUtils.filter()` 禁用原始 SQL 字符串拼接。

### 4. 前端 XSS 与构建修复
- `jshERP-web/src/utils/util.js` 移除 `eval(s2)` 并禁用 `jsExpand` 动态脚本注入。
- `ShowAnnouncement.vue` 由 `v-html` 改为文本插值 `{{ record.msgContent }}`。
- `HeaderNotice.vue` 由 `eval` 改为受 `try/catch` 保护的 `JSON.parse`。
- `jshERP-boot/pom.xml` 移除 `maven-compiler-plugin` 的 `<skip>true</skip>`，升级至 `spring-boot-starter-parent: 4.0.10`、JDK `25`、`spring-boot-starter-webflux`、`fastjson2 2.0.67`、`mybatis-plus-spring-boot4-starter: 3.5.19`、`mybatis-plus-jsqlparser-4.9: 3.5.19`（兼容 `pagehelper 6.1.1`）、`pagehelper-spring-boot-starter: 4.1.1` 与 `springdoc-openapi-starter-webflux-ui: 3.1.1`。
- 移除 Servlet / Tomcat 容器运行依赖，全部 30 个控制器、30 个服务与过滤器迁移至纯 WebFlux；新增 `com.jsh.erp.reactive`（`ReactiveExecutor`、`ReactiveRequestContext`、`UploadedFile`），将阻塞的 MyBatis / JDBC / Redis / 文件 I/O 统一下沉至 `Schedulers.boundedElastic()`（配合虚拟线程）并自动传播与清理上下文及 `PageHelper` 状态。

## 技术栈

| 层级 | 组件与版本 |
| --- | --- |
| 后端 | Spring Boot `4.0.10`、Spring WebFlux（Reactor Netty）、JDK `25`（虚拟线程开启）、MyBatis-Plus `3.5.19`（`jsqlparser 4.9`）、PageHelper `4.1.1`、`fastjson2 2.0.67`、Maven `3.9+` |
| 数据库 / 缓存 | MySQL 8.x（`mysql-connector-j 8.0.33`；本地验证兼容 MySQL 5.5）、Redis 6.x（本地验证兼容 Redis 3.0） |
| 前端 | Vue `2.7.16`、Ant Design Vue `1.5.2`、Vue CLI 3 |

## 环境配置

后端 [application.yml](jshERP-boot/src/main/resources/application.yml) 默认服务端口为 `9999`，WebFlux 基础路径（`spring.webflux.base-path`）为 `/jshERP-boot`，数据库与 Redis 凭据均通过环境变量注入：

| 变量 / 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `DB_URL` | `jdbc:mysql://127.0.0.1:3306/jsh_erp?...&useSSL=true` | MySQL JDBC 连接串（已禁用 `allowMultiQueries=true`） |
| `DB_USERNAME` | `jsh_erp` | MySQL 用户名 |
| `DB_PASSWORD` | 空 | **部署前必填** MySQL 密码 |
| `REDIS_HOST` / `REDIS_PORT` | `127.0.0.1` / `6379` | Redis 地址与端口 |
| `REDIS_PASSWORD` | 空 | **部署前必填** Redis 密码 |
| `SWAGGER_ENABLED` / `swagger.enabled` | `false` | 设为 `true` 才同时开启 `springdoc` 接口文档与 Swagger UI（仍需登录访问） |
| `security.admin-login-email-notify` | `false` | 设为 `true` 才开启管理员登录 SMTP 邮件提醒 |

> **初始账号提示**：导入 [jsh_erp.sql](jshERP-boot/docs/jsh_erp.sql) 后包含种子账号 `admin`（超管）、`jsh`（租户管理员）与已禁用的 `test123`。数据库密码字段已替换为 `p1$...` 加盐哈希；生产部署前请务必重置所有初始账号密码并确认后台“注册开关（`register_flag`）”符合预期。另外，`TenantModal.vue` 中新建租户时仍沿用原前端默认初始密码提示，建租户后请提醒立即改密。

## 构建与测试

### 后端（`jshERP-boot`）

```bash
cd jshERP-boot
# 执行编译与全部单元测试（包含安全回归测试）
mvn test

# 打包可执行 JAR 与发布压缩包
mvn package
```

构建产物：`jshERP-boot/target/jshERP.jar`、`jshERP-boot/dist/jshERP-bin.zip`。

> 需使用 JDK `25` 与 Maven `3.9+` 构建运行。全部测试基于 `WebTestClient` / `WebFluxTestSupport` 执行（45 项单元与安全回归测试）。

### 前端（`jshERP-web`）

```bash
cd jshERP-web
npm install --legacy-peer-deps

# 开发启动
npm run serve

# 生产构建（Node 17+ / 20+ 需设置 OpenSSL 兼容参数）
# Linux/macOS:
NODE_OPTIONS=--openssl-legacy-provider npm run build
# Windows PowerShell:
$env:NODE_OPTIONS = '--openssl-legacy-provider'; npm run build
```

构建产物输出至 `jshERP-web/dist/`。

## 界面预览

* 首页
  ![首页](jshERP-web/public/static/screenshot/1.jpg)
* 零售管理
  ![零售管理](jshERP-web/public/static/screenshot/2.jpg)
* 采购管理
  ![采购管理](jshERP-web/public/static/screenshot/3.jpg)
* 销售管理
  ![销售管理](jshERP-web/public/static/screenshot/4.jpg)
* 仓库管理
  ![仓库管理](jshERP-web/public/static/screenshot/5.jpg)
* 财务管理
  ![财务管理](jshERP-web/public/static/screenshot/6.jpg)
* 报表查询
  ![报表查询](jshERP-web/public/static/screenshot/7.jpg)
* 商品管理
  ![商品管理](jshERP-web/public/static/screenshot/8.jpg)
* 基本资料
  ![基本资料](jshERP-web/public/static/screenshot/9.jpg)
* 系统管理
  ![系统管理](jshERP-web/public/static/screenshot/10.jpg)

## 许可协议

本项目遵循 [Apache License 2.0](LICENSE)。再分发或二次开发时请保留原 `LICENSE` 文件及上游开源项目归属说明。
