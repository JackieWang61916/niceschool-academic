# NiceSchool Vue · 学生选课系统

学生可以查询开课时间和剩余名额、选退课程、查看成绩和完成教评。教师按教学班录入成绩，教务人员复核发布后学生可查。教务人员在同一个工作台维护组织、人员、课程、排课和系统权限。

前端使用 Vue 3、TypeScript、Element Plus 和 Vite，后端使用 Java 17、Spring Boot、MyBatis-Plus、Shiro 和 MySQL 8。生产构建把前端和后端打进同一个 JAR。

[界面预览](#界面预览) · [交互与验收](docs/workflows.md) · [前端开发](frontend/README.md) · [数据库说明](school/db/README.md) · [迁移与兼容性](docs/migration.md)

## 界面预览

[管理员端](#管理员端) · [教师端](#教师端) · [学生端](#学生端) · [外观与快捷访问](#外观与快捷访问) · [校园门户与登录](#校园门户与登录)

以下截图来自本机运行的 NiceSchool Vue，师生信息、成绩和操作记录均为演示数据。展开各组可查看业务页面，点击图片可打开 2543 × 1208 原图。

### 管理员端

教务工作台把待复核成绩、待匹配教学班和排课冲突放在一起，右侧可查看师生人数、课程数量和业务开放状态。

[![教务工作台的待办、师生统计、业务开放状态和最近操作](docs/screenshots/admin-dashboard.png)](docs/screenshots/admin-dashboard.png?raw=true)

<details>
<summary>学期、组织与师生管理（4 张）</summary>

**学期管理**　查看选退课、成绩录入和教学评价的开放状态。

[![管理员端 · 学期管理](docs/screenshots/admin-terms.png)](docs/screenshots/admin-terms.png?raw=true)

**班级管理**　按学院、专业和年级查找班级，核对班级人数。

[![管理员端 · 班级管理](docs/screenshots/admin-classes.png)](docs/screenshots/admin-classes.png?raw=true)

**学生管理**　按班级、学号或姓名筛选学生，查看学籍状态。

[![管理员端 · 学生管理](docs/screenshots/admin-students.png)](docs/screenshots/admin-students.png?raw=true)

**教师管理**　按工号或姓名查找教师，查看入职日期和任职状态。

[![管理员端 · 教师管理](docs/screenshots/admin-teachers.png)](docs/screenshots/admin-teachers.png?raw=true)

</details>

<details>
<summary>课程、排课与学生选课（3 张）</summary>

**课程管理**　对照上课时间和容量进度，找出已满的课程。

[![管理员端 · 课程管理](docs/screenshots/admin-courses.png)](docs/screenshots/admin-courses.png?raw=true)

**排课管理**　按教师查看周课表，已排课程和空闲时段在同一张表中显示。

[![管理员端 · 排课管理](docs/screenshots/admin-schedule.png)](docs/screenshots/admin-schedule.png?raw=true)

**学生选课管理**　按学生查找选课记录，办理换课或退课。

[![管理员端 · 学生选课管理](docs/screenshots/admin-enrollments.png)](docs/screenshots/admin-enrollments.png?raw=true)

</details>

<details>
<summary>成绩复核与汇总（2 张）</summary>

**成绩复核**　按学期和申请类别筛选。图中没有待复核的成绩。

[![管理员端 · 成绩复核](docs/screenshots/admin-approvals.png)](docs/screenshots/admin-approvals.png?raw=true)

**成绩汇总**　核对平时成绩、考试成绩、综合成绩和发布状态。

[![管理员端 · 成绩汇总](docs/screenshots/admin-grades.png)](docs/screenshots/admin-grades.png?raw=true)

</details>

<details>
<summary>教评题目与统计（2 张）</summary>

**教评题目**　维护评价题目，查看每题的评分范围。

[![管理员端 · 教评题目](docs/screenshots/admin-questions.png)](docs/screenshots/admin-questions.png?raw=true)

**教师教评成绩**　按学期查看各位教师的参评人数和平均得分。

[![管理员端 · 教师教评成绩](docs/screenshots/admin-ratings.png)](docs/screenshots/admin-ratings.png?raw=true)

</details>

<details>
<summary>新闻、角色与权限（3 张）</summary>

**新闻管理**　查看校园公告的标题、作者和发布时间。

[![管理员端 · 新闻管理](docs/screenshots/admin-news.png)](docs/screenshots/admin-news.png?raw=true)

**权限管理**　按菜单层级查看各模块的权限和显示顺序。

[![管理员端 · 权限管理](docs/screenshots/admin-menus.png)](docs/screenshots/admin-menus.png?raw=true)

**角色授权**　展开学生角色的权限树，预览授权范围和变更。

[![管理员端 · 角色授权](docs/screenshots/admin-permissions.png)](docs/screenshots/admin-permissions.png?raw=true)

</details>

### 教师端

教师可以从本周课表进入教学班，按课程跟进成绩录入进度。图中《中国现代文学》已录完，《大学写作》还有 4 人待录。

[![教师工作台的本周授课安排和两个教学班的录分进度](docs/screenshots/teacher-dashboard.png)](docs/screenshots/teacher-dashboard.png?raw=true)

<details>
<summary>授课表与成绩录入（3 张）</summary>

**我的授课表**　按星期和节次查看授课安排，也可以直接进入成绩录入。

[![教师端 · 我的授课表](docs/screenshots/teacher-timetable.png)](docs/screenshots/teacher-timetable.png?raw=true)

**待录成绩**　为《大学写作》设置平时成绩占比，逐行录入或批量粘贴分数。

[![教师端 · 待录成绩](docs/screenshots/teacher-entry.png)](docs/screenshots/teacher-entry.png?raw=true)

**已提交成绩**　查看《中国现代文学》的平时成绩、考试成绩和综合成绩。

[![教师端 · 已提交成绩](docs/screenshots/teacher-submitted.png)](docs/screenshots/teacher-submitted.png?raw=true)

</details>

<details>
<summary>成绩查询、更正与教评反馈（3 张）</summary>

**学生成绩**　按课程、班级或学期查找已发布的成绩和历史记录。

[![教师端 · 学生成绩](docs/screenshots/teacher-grades.png)](docs/screenshots/teacher-grades.png?raw=true)

**申请更正成绩**　对照原综合成绩核对分数，填写更正原因。

[![教师端 · 申请更正成绩](docs/screenshots/teacher-correction.png)](docs/screenshots/teacher-correction.png?raw=true)

**教师教评成绩**　查看本人各学期的参评人数和平均得分。

[![教师端 · 教师教评成绩](docs/screenshots/teacher-ratings.png)](docs/screenshots/teacher-ratings.png?raw=true)

</details>

### 学生端

学生登录后可以查看今天的课、本周安排、已选学分和最近成绩。点击课表中的课程即可查看上课时间和授课教师。

[![学生工作台的本周课程、学分、待办提醒和最近成绩](docs/screenshots/student-dashboard.png)](docs/screenshots/student-dashboard.png?raw=true)

<details>
<summary>周课表与课程详情（2 张）</summary>

**我的课表**　按周查看每天 12 个节次的课程安排。

[![学生端 · 我的课表](docs/screenshots/student-timetable.png)](docs/screenshots/student-timetable.png?raw=true)

**课程详情**　从工作台打开《大学写作》，查看教师、教学班、上课时间、教室和学分。

[![学生端 · 课程详情](docs/screenshots/student-detail.png)](docs/screenshots/student-detail.png?raw=true)

</details>

<details>
<summary>在线选课、课表预览与退课（4 张）</summary>

**在线选课 · 卡片视图**　对比课程、教师、学分和余量，底部显示已选课程数和总学分。

[![学生端 · 在线选课 · 卡片视图](docs/screenshots/student-cards.png)](docs/screenshots/student-cards.png?raw=true)

**在线选课 · 列表视图**　逐行对比教学班、上课时间、容量和选课状态。

[![学生端 · 在线选课 · 列表视图](docs/screenshots/student-courses.png)](docs/screenshots/student-courses.png?raw=true)

**课表预览**　在选课页展开周课表，对照各门课的上课时段。

[![学生端 · 课表预览](docs/screenshots/student-preview.png)](docs/screenshots/student-preview.png?raw=true)

**退课**　单独列出可以退选的课程。图中可退选《大学写作》。

[![学生端 · 退课](docs/screenshots/student-drop.png)](docs/screenshots/student-drop.png?raw=true)

</details>

<details>
<summary>成绩查询与教学评价（2 张）</summary>

**我的成绩**　按学期查看已发布的成绩明细和累计学分。

[![学生端 · 我的成绩](docs/screenshots/student-grades.png)](docs/screenshots/student-grades.png?raw=true)

**教学评价**　按授课教师和课程查看参评状态。图中 3 门课都已完成评价。

[![学生端 · 教学评价](docs/screenshots/student-evaluations.png)](docs/screenshots/student-evaluations.png?raw=true)

</details>

### 外观与快捷访问

<details>
<summary>配色、深色模式与快捷搜索（3 张）</summary>

**外观设置**　选择配色、显示模式、中文字体、图标线宽和表格密度。

[![外观与快捷访问 · 外观设置](docs/screenshots/appearance.png)](docs/screenshots/appearance.png?raw=true)

**深色模式**　同一位学生使用校园蓝深色模式时的工作台。

[![外观与快捷访问 · 深色模式](docs/screenshots/student-dashboard-dark.png)](docs/screenshots/student-dashboard-dark.png?raw=true)

**快捷访问**　按 `Ctrl+K` 或 `⌘K` 搜索功能，星标常用入口。

[![外观与快捷访问 · 快捷访问](docs/screenshots/quick-search.png)](docs/screenshots/quick-search.png?raw=true)

</details>

### 校园门户与登录

<details>
<summary>校园公告、作息时间与中文登录页（2 张）</summary>

**校园门户**　查看各节课的起止时间和校园公告。

[![校园门户与登录 · 校园门户](docs/screenshots/portal.png)](docs/screenshots/portal.png?raw=true)

**登录页**　从校园门户进入登录页，右上角可切换外观。

[![校园门户与登录 · 登录页](docs/screenshots/login.png)](docs/screenshots/login.png?raw=true)

</details>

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
