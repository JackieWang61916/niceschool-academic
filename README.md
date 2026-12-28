# NiceSchool Vue · 学生选课系统

学生可以查询开课时间和剩余名额、选退课程、查看成绩和完成教评。教师按教学班录入成绩，教务人员复核发布后学生可查。教务人员在同一个工作台维护组织、人员、课程、排课和系统权限。

前端使用 Vue 3、TypeScript、Element Plus 和 Vite，后端使用 Java 17、Spring Boot、MyBatis-Plus、Shiro 和 MySQL 8。生产构建把前端和后端打进同一个 JAR。

[交互与验收](docs/workflows.md) · [前端开发](frontend/README.md) · [数据库说明](school/db/README.md) · [迁移与兼容性](docs/migration.md)

## 校园工作台

学生和教师登录后先看到本周课表。点击课程可查看授课教师、教室和作息时间，教师还可进入相应教学班录分。管理员首页集中显示待复核成绩、待匹配教学班、课程容量和排课冲突。大屏使用横向导航，窄屏使用底部常用入口和“全部功能”。

右上角的调色板可切换校园蓝、松石青、学院紫、琥珀、玫瑰、石墨或自定义颜色。支持浅色、深色、跟随系统，另可调整中文字体、图标线宽、表格密度和动画。设置按账号保存在当前浏览器中，登录及门户页面使用单独的公开偏好。详见[外观与移动端说明](frontend/README.md#外观与移动端)。

## 功能入口

| 使用者 | 可用功能 |
| --- | --- |
| 访客 | 校园公告、作息时间、登录 |
| 学生 | 教学班筛选、课表预览、冲突提示、选退课、已发布成绩与学分、按学期教评 |
| 教师 | 查看授课与待录进度、粘贴成绩、恢复草稿、批量提交、申请更正、查询本人教评汇总 |
| 教务管理员 | 学院、专业、年级、班级、师生建档、退学、课程维护、学期与教室管理、可视化排课、学生换退课、成绩复核及发布、教评、校园新闻和操作记录 |
| 获得系统权限的用户 | 用户、角色、菜单及按钮授权。具体操作取决于各项权限 |

每个登录用户都能维护个人资料、上传头像和修改密码。菜单按当前账号生成，数据权限由服务端检查。按 `Ctrl+K` 或 `⌘K` 打开快捷搜索，星标可用功能。右上角铃铛提供个人通知和校园公告。

**从首版 Vue 升级**时先备份数据库，再在独立副本上执行 [工作流升级脚本](school/db/upgrade-workflows.sql) 并完成[数据核查](school/db/README.md)。原成绩保持已发布，学期日期和开放状态由管理员确认。

## 从空库启动

需要 JDK 17、Maven 3.9、Node.js 22.12 以上或 24 LTS、npm 和 MySQL 8。以下命令从项目根目录执行。

### 1. 建立独立数据库

使用有建库权限的账号进入 MySQL 客户端，执行以下命令。初始化脚本适用于空库，含 35 张表、字典、角色、菜单和索引。已有系统请先阅读[数据库说明](school/db/README.md)。

```sql
CREATE DATABASE niceschool_vue CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE niceschool_vue;
SOURCE school/school.sql
```

为应用准备单独的数据库账号，授予此库的查询、插入、修改和删除权限。请勿将生产数据库导出、口令或上传文件提交到仓库。

### 2. 构建并测试

```sh
mvn -f school/pom.xml clean verify
npm --prefix frontend test
```

首次构建会在缺少 `frontend/node_modules` 时执行 `npm ci`。已有依赖且锁文件更新后，请先执行 `npm --prefix frontend ci`。常规后端测试使用独立 H2 数据，不需要本机业务库。

### 3. 首次创建管理员

初始库没有用户或默认密码。通过环境变量提供数据库凭据和首次管理员密码。以下示例适用于 PowerShell 7，密码在输入时隐藏。

```powershell
$env:DB_USERNAME = 'niceschool_app'
$env:DB_PASSWORD = Read-Host '数据库密码' -MaskInput
$env:INITIAL_ADMIN_PASSWORD = Read-Host '首次管理员密码，至少 12 位' -MaskInput
java -jar school/target/niceschoolapi-0.1.0.jar --school.bootstrap-admin=true
```

打开 [校园门户](http://localhost:8080/) 或 [管理登录页](http://localhost:8080/admin)，使用 `admin`、刚设置的密码和页面验证码登录。首次可先建立学院、专业、年级和班级，然后录入教师、维护课程并排课，最后录入学生。学生年级名称须以四位年份开头，例如 `2026级`。

初始管理员只能在账号表为空时创建。首次启动完成后按 Ctrl+C 停止服务，清除初始化变量，后续使用普通启动命令。

```powershell
$env:INITIAL_ADMIN_PASSWORD = $null
java -jar school/target/niceschoolapi-0.1.0.jar
```

如果账号表已有记录，重复指定初始化开关会拒绝启动，不会重置密码。

## 部署参数

| 参数 | 用途 | 默认值 |
| --- | --- | --- |
| `DB_HOST`、`DB_PORT`、`DB_NAME` | MySQL 地址与库名 | `localhost`、`3306`、`niceschool_vue` |
| `DB_USERNAME`、`DB_PASSWORD` | 数据库账号与口令 | `root`、口令必填 |
| `SERVER_PORT` | HTTP 端口 | `8080` |
| `AVATAR_UPLOAD_DIR` | 头像持久化目录 | `./uploads/avatars` |
| `DB_POOL_SIZE`、`DB_CONNECTION_TIMEOUT_MS` | 连接池上限、获取连接的超时时间 | `30`、`3000` |
| `SLOW_REQUEST_MS` | 慢请求日志阈值 | `500` |

服务默认部署在站点根路径。使用反向代理时，保留外部协议、主机和端口，确保写请求来源校验与 Session Cookie 正常工作。管理员可访问 `/internal/metrics` 查看请求、连接池、缓存及 JVM 指标。

## 测试范围

- `npm --prefix frontend test` 检查角色路由、快捷搜索、菜单授权依赖、课表、成绩粘贴与草稿、复核、教评和会话恢复。
- `mvn -f school/pom.xml clean verify` 运行前端类型检查、生产构建、后端回归和资源打包检查。
- [MySQL 工作流测试](school/db/README.md#mysql-工作流测试)使用独立测试库，经 MockMvc 和 Shiro 验证完整业务流程。
