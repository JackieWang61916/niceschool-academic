# NiceSchool Academic · 高校教务管理系统

[![自动化验证](https://github.com/JackieWang61916/niceschool-academic/actions/workflows/verify.yml/badge.svg)](https://github.com/JackieWang61916/niceschool-academic/actions/workflows/verify.yml)

面向本科教学管理的全栈实践项目。教务人员按专业年级制定培养方案并发布教学班，学生选课后可核对每门课对毕业要求的贡献。教师提交成绩，教务处复核后才能计入学业报告。成绩更正会使依赖旧数据的毕业审核结果失效。

[界面预览](#界面预览) · [本机演示](docs/demo.md) · [快速安装](#从空库启动) · [业务设计](docs/architecture.md) · [测试与压测记录](docs/validation.md) · [容器部署](docs/operations.md) · [数据库迁移](school/db/README.md)

| 使用者 | 常用入口 |
| --- | --- |
| 学生 | 个人课表、学分与绩点、选课与候补、准考证、免修和缓考、休复学、转专业、教学评价 |
| 教师 | 授课和监考安排、成绩表格粘贴、版本化草稿、补缓考录分、成绩更正、学院审核、教学分析 |
| 教务人员 | 组织与师生档案、培养方案版本、开课与排课、选课轮次、考场分配、成绩复核、毕业审核与归档 |
| 系统管理 | 账号和菜单权限、审批职责、知识条目、操作记录、运行指标 |

## 值得尝试的工作流

- **自动排课**　给教师设置不可用时段，再为教学任务生成方案。求解器考虑单双周、连堂、容量、教室类型和已有安排。管理员可以先调整预览，再整批发布。
- **热门课候补**　为满员教学班排队。名额释放后按序重新核验资格、先修课、学分和课表，自动递补并通知。刷新或重试相同请求时保留原业务回执。
- **跨角色审批**　从学生准考证申请缓考，由学院审核人处理，再由教务终审。每一步保留处理意见和时间。通过后可按获批名单另排缓考。
- **毕业审核**　从某个学生的学业明细追溯课程学分和方案版本。预审保存当时的证据，终审与归档前重新核对。成绩、学籍或规则有变化时要求重新预审。
- **教务助手**　可询问“周一有什么课”“我还差多少学分”或“满员后怎么候补”。内置检索支持按角色查找办事指引，个人数据来自授权查询。[可选本地模型](docs/demo.md#教务助手的边界)仅用于精简操作手册。

## 项目结构

| 层次 | 实现 |
| --- | --- |
| Web | [Vue 3、TypeScript、Element Plus](frontend/README.md)，Vite 构建，Tabler Icons 和本地字体，ECharts 按页面加载 |
| 业务服务 | Java 17、Spring Boot 3、Apache Shiro、MyBatis-Plus、Spring JDBC，前后端同源部署 |
| 排课 | [OR-Tools CP-SAT](school/src/main/java/com/nsapi/niceschoolapi/academic/TimetableSolver.java)，单次求解有时间和候选数量限制 |
| 一致性 | MySQL 8、Flyway、事务行锁、活动选课唯一约束、版本检查、候补恢复 |
| 验证 | JUnit、MockMvc、MySQL、Vitest、Playwright、k6、[GitHub Actions](.github/workflows/verify.yml) |
| 运行 | Docker Compose，可选 Prometheus 和 Grafana |

```mermaid
flowchart LR
    A[培养方案] --> B[教学任务]
    B --> C[手动或自动排课]
    C --> D[选课与候补]
    D --> E[授课与考务]
    E --> F[成绩复核]
    F --> G[学业进度和预警]
    G --> H[毕业预审]
    H --> I[终审与归档]
    G -->|待补课程| D
```

本项目从 [NiceSchool Vue v1.0.0](https://github.com/JackieWang61916/niceschool-vue/tree/v1.0.0) 延续开发，保留原提交历史、[原版界面](docs/v1-tour.md)及[页面兼容说明](docs/migration.md)。示例规则和演示数据用于开发与验证，实际部署需按照本校培养方案、审批制度和数据管理要求核对。

## 界面预览

[管理员](#管理员) · [教师](#教师) · [学生](#学生) · [移动端](#移动端)

以下是独立演示库在 Chromium 中运行的实际页面。师生资料与成绩均为合成数据。桌面图片为 1440 × 900，点击可查看原图。

### 管理员

排课预览会列出满足硬约束的安排和偏好得分，管理员可以修改后整批发布。

[![从培养方案到毕业归档](docs/academic/admin-solver.png)](docs/academic/admin-solver.png?raw=true)

<details>
<summary>教学计划与课程（6 张）</summary>

**教务工作台**

[![教务工作台](docs/academic/admin-home.png)](docs/academic/admin-home.png?raw=true)

**培养方案与历史版本**

[![培养方案与历史版本](docs/academic/admin-programs.png)](docs/academic/admin-programs.png?raw=true)

**学分模块、绩点和修读要求**

[![学分模块、绩点和修读要求](docs/academic/admin-program-detail.png)](docs/academic/admin-program-detail.png?raw=true)

**开课任务、周次与独立容量**

[![开课任务、周次与独立容量](docs/academic/admin-sections.png)](docs/academic/admin-sections.png?raw=true)

**可视化手动排课**

[![可视化手动排课](docs/academic/admin-scheduling.png)](docs/academic/admin-scheduling.png?raw=true)

**选课轮次与候补热度**

[![选课轮次与候补热度](docs/academic/admin-rounds.png)](docs/academic/admin-rounds.png?raw=true)

</details>

<details>
<summary>考务与学业审核（6 张）</summary>

**考场与监考教师分配**

[![考场与监考教师分配](docs/academic/admin-exam-office.png)](docs/academic/admin-exam-office.png?raw=true)

**成绩汇总**

[![成绩汇总](docs/academic/admin-grades.png)](docs/academic/admin-grades.png?raw=true)

**成绩复核与更正**

[![成绩复核与更正](docs/academic/admin-approvals.png)](docs/academic/admin-approvals.png?raw=true)

**学籍与审批**

[![学籍与审批](docs/academic/admin-requests.png)](docs/academic/admin-requests.png?raw=true)

**毕业审核名单**

[![毕业审核名单](docs/academic/admin-graduation.png)](docs/academic/admin-graduation.png?raw=true)

**毕业条件与学业报告**

[![毕业条件与学业报告](docs/academic/admin-degree-detail.png)](docs/academic/admin-degree-detail.png?raw=true)

</details>

<details>
<summary>组织管理与分析（6 张）</summary>

**班级管理**

[![班级管理](docs/academic/admin-organization.png)](docs/academic/admin-organization.png?raw=true)

**学生管理**

[![学生管理](docs/academic/admin-students.png)](docs/academic/admin-students.png?raw=true)

**教师管理**

[![教师管理](docs/academic/admin-teachers.png)](docs/academic/admin-teachers.png?raw=true)

**课程目录**

[![课程目录](docs/academic/admin-courses.png)](docs/academic/admin-courses.png?raw=true)

**全校教学分析**

[![全校教学分析](docs/academic/admin-insights.png)](docs/academic/admin-insights.png?raw=true)

**教务待办查询**

[![教务待办查询](docs/academic/admin-assistant.png)](docs/academic/admin-assistant.png?raw=true)

</details>

### 教师

教师从课表进入教学班，查看录分进度、监考任务和本人教学评价。

[![从本周授课到成绩复核](docs/academic/teacher-home.png)](docs/academic/teacher-home.png?raw=true)

<details>
<summary>授课、考试与学院审批（6 张）</summary>

**按教学周查看授课安排**

[![按教学周查看授课安排](docs/academic/teacher-timetable.png)](docs/academic/teacher-timetable.png?raw=true)

**成绩录入与草稿**

[![成绩录入与草稿](docs/academic/teacher-grade-entry.png)](docs/academic/teacher-grade-entry.png?raw=true)

**监考安排与补缓考录分**

[![监考安排与补缓考录分](docs/academic/teacher-exam-desk.png)](docs/academic/teacher-exam-desk.png?raw=true)

**教师审批队列**

[![教师审批队列](docs/academic/teacher-requests.png)](docs/academic/teacher-requests.png?raw=true)

**本人教学分析**

[![本人教学分析](docs/academic/teacher-insights.png)](docs/academic/teacher-insights.png?raw=true)

**授课安排查询**

[![授课安排查询](docs/academic/teacher-assistant.png)](docs/academic/teacher-assistant.png?raw=true)

</details>

### 学生

学生可以分别查看已获得和在修的学分、平均绩点、各模块差额与毕业预审状态。

[![从选课到学业进度](docs/academic/student-progress.png)](docs/academic/student-progress.png?raw=true)

<details>
<summary>个人课表、选退课与候补（4 张）</summary>

**学生工作台**

[![学生工作台](docs/academic/student-home.png)](docs/academic/student-home.png?raw=true)

**周课表与课程明细**

[![周课表与课程明细](docs/academic/student-timetable.png)](docs/academic/student-timetable.png?raw=true)

**在线选课**

[![在线选课](docs/academic/student-enroll.png)](docs/academic/student-enroll.png?raw=true)

**候补位置与轮次**

[![候补位置与轮次](docs/academic/student-waitlist.png)](docs/academic/student-waitlist.png?raw=true)

</details>

<details>
<summary>考试与学业服务（6 张）</summary>

**个人准考证**

[![个人准考证](docs/academic/student-exam-desk.png)](docs/academic/student-exam-desk.png?raw=true)

**个人已发布成绩**

[![个人已发布成绩](docs/academic/student-grades.png)](docs/academic/student-grades.png?raw=true)

**学生缓考申请的完整审批记录**

[![学生缓考申请的完整审批记录](docs/academic/student-requests.png)](docs/academic/student-requests.png?raw=true)

**教学评价**

[![教学评价](docs/academic/student-evaluations.png)](docs/academic/student-evaluations.png?raw=true)

**个人成绩趋势**

[![个人成绩趋势](docs/academic/student-insights.png)](docs/academic/student-insights.png?raw=true)

**带数据依据的学分查询**

[![带数据依据的学分查询](docs/academic/student-assistant.png)](docs/academic/student-assistant.png?raw=true)

</details>

### 移动端

窄屏保留底部导航。下图为 390 × 844 的实际视口。

| 学生工作台 | 学业进度 |
| --- | --- |
| [![学生工作台](docs/academic/student-home-mobile.png)](docs/academic/student-home-mobile.png?raw=true) | [![学业进度](docs/academic/student-progress-mobile.png)](docs/academic/student-progress-mobile.png?raw=true) |

| 课程卡片 | 移动录分 |
| --- | --- |
| [![课程卡片](docs/academic/student-enroll-mobile.png)](docs/academic/student-enroll-mobile.png?raw=true) | [![移动录分](docs/academic/teacher-grade-entry-mobile.png)](docs/academic/teacher-grade-entry-mobile.png?raw=true) |

| 教学计划 | 智能排课 |
| --- | --- |
| [![教学计划](docs/academic/admin-sections-mobile.png)](docs/academic/admin-sections-mobile.png?raw=true) | [![智能排课](docs/academic/admin-solver-mobile.png)](docs/academic/admin-solver-mobile.png?raw=true) |

<details>
<summary>统一登录页</summary>

[![高校教务管理系统登录页](docs/academic/public-login.png)](docs/academic/public-login.png?raw=true)

</details>

## 从空库启动

需要 JDK 17、Maven 3.9、Node.js 22.12 以上或 24 LTS、npm 和 MySQL 8。以下命令从项目根目录执行。

### 1. 建立独立数据库

首次启动由 Flyway 初始化空库。迁移账号需要目标库的 DDL 和 DML 权限，日常运行可另设读写账号。

```sql
CREATE DATABASE niceschool_academic CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
```

如需拆分迁移与运行账号，请先完成迁移，日常运行的只读写账号可通过 `ACADEMIC_MIGRATE=false` 禁用启动迁移。请勿将生产数据库导出、口令或上传文件提交到仓库。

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
java -jar school/target/niceschool-academic-2.0.0.jar --school.bootstrap-admin=true
```

打开 [校园门户](http://localhost:8080/) 或 [管理登录页](http://localhost:8080/admin)，使用 `admin`、刚设置的密码和页面验证码登录。首次可先建立学院、专业、年级和班级，然后录入教师、维护课程并排课，最后录入学生。学生年级名称须以四位年份开头，例如 `2026级`。

初始管理员只能在账号表为空时创建。首次启动完成后按 Ctrl+C 停止服务，清除初始化变量，后续使用普通启动命令。

```powershell
$env:INITIAL_ADMIN_PASSWORD = $null
java -jar school/target/niceschool-academic-2.0.0.jar
```

如果账号表已有记录，重复指定初始化开关会拒绝启动，不会重置密码。

## 部署参数

| 参数 | 用途 | 默认值 |
| --- | --- | --- |
| `DB_HOST`、`DB_PORT`、`DB_NAME` | MySQL 地址与库名 | `localhost`、`3306`、`niceschool_academic` |
| `DB_USERNAME`、`DB_PASSWORD` | 数据库账号与口令 | `root`、口令必填 |
| `SERVER_PORT` | HTTP 端口 | `8080` |
| `AVATAR_UPLOAD_DIR` | 头像持久化目录 | `./uploads/avatars` |
| `DB_POOL_SIZE`、`DB_CONNECTION_TIMEOUT_MS` | 连接池上限、获取连接的超时时间 | `30`、`3000` |
| `SERVER_ACCEPT_COUNT` | Tomcat 监听队列配置 | `1024` |
| `ACADEMIC_CHECK_SOLVER` | 启动时执行原生求解器自检 | `false` |
| `SLOW_REQUEST_MS` | 慢请求日志阈值 | `500` |

服务默认部署在站点根路径。使用反向代理时，保留外部协议、主机和端口，确保写请求来源校验与 Session Cookie 正常工作。管理员可访问 `/internal/metrics` 查看请求、连接池、缓存及 JVM 指标。

## 验证与开发

- [可复现测试与性能记录](docs/validation.md)列出本机环境、并发场景、原始统计摘要和限制。
- [部署与验收命令](docs/operations.md)包含 Docker Compose、MySQL 集成测试、Playwright 和 k6 的运行方式。
- [业务规则与一致性](docs/architecture.md)说明学分、排课、候补、审批与毕业审核的实现边界。
- [原有教务工作流回归](docs/workflows.md)包含成绩更正、会话恢复、权限、课表及外观检查。
- [演示与项目讲解](docs/demo.md)提供三个角色的演示步骤。安装示例时使用专门的演示库，默认安装没有演示账号和登录口令。

主要业务代码见 [academic](school/src/main/java/com/nsapi/niceschoolapi/academic)、[service](school/src/main/java/com/nsapi/niceschoolapi/service) 与 [Vue 业务页面](frontend/src/views/academic)。数据库变更在 [Flyway 迁移目录](school/src/main/resources/db/migration)。项目支持明暗模式、六套基础配色、自定义颜色与中文字体偏好。旧版安装须使用隔离副本演练迁移，不能让两个版本同时向同一个数据库写入。
