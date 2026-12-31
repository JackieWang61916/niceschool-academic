# NiceSchool Academic · 高校教务管理系统

[![自动化验证](https://github.com/JackieWang61916/niceschool-academic/actions/workflows/verify.yml/badge.svg)](https://github.com/JackieWang61916/niceschool-academic/actions/workflows/verify.yml)

面向本科教学管理的全栈实践项目。教务人员按专业年级制定培养方案并发布教学班，学生选课后可核对每门课对毕业要求的贡献。教师提交成绩，教务处复核后才能计入学业报告。成绩更正会使依赖旧数据的毕业审核结果失效。

[项目结构](#项目结构) · [性能对比](#性能对比) · [持续负载与毕业审核](#持续负载与毕业审核) · [界面预览](#界面预览) · [本机演示](docs/demo.md) · [快速安装](#从空库启动) · [业务设计](docs/architecture.md) · [测试与压测记录](docs/validation.md) · [容器部署](docs/operations.md) · [数据库迁移](school/db/README.md)

| 使用者 | 常用入口 |
| --- | --- |
| 学生 | 个人课表、学分与绩点、选课与候补、准考证、免修和缓考、休复学、转专业、教学评价 |
| 教师 | 授课和监考安排、成绩表格粘贴、版本化草稿、补缓考录分、成绩更正、学院审核、教学分析 |
| 教务人员 | 组织与师生档案、培养方案版本、开课与排课、选课轮次、考场分配、成绩复核、毕业审核与归档 |
| 系统管理 | 账号和菜单权限、审批职责、知识条目、操作记录、运行指标 |

## 项目结构

Vue 工作台和 Spring Boot API 由同一个应用提供。Maven 将 `frontend/dist` 打进 JAR 的 `static/ui` 目录，浏览器通过同源请求访问教务服务。

[![项目架构图。学生、教师和管理员使用 Vue 工作台，经 Spring Boot 和 Shiro 访问组织、教学、学业模块，由 Spring JDBC 与 MyBatis-Plus 读写 MySQL。](docs/architecture.svg)](docs/architecture.svg?raw=true)

| 层次 | 实现 |
| --- | --- |
| Web | [Vue 3、TypeScript、Element Plus](frontend/README.md)，Vite 构建，Tabler Icons 和本地字体，ECharts 按页面加载 |
| 业务服务 | Java 17、Spring Boot 3。[教务模块](school/src/main/java/com/nsapi/niceschoolapi/academic)处理培养、排课、考务与毕业，[公共服务](school/src/main/java/com/nsapi/niceschoolapi/service)处理工作台、组织、选课与通知 |
| 排课 | [OR-Tools CP-SAT](school/src/main/java/com/nsapi/niceschoolapi/academic/TimetableSolver.java)，单次求解有时间和候选数量限制 |
| 一致性 | MySQL 8、[Flyway 迁移](school/src/main/resources/db/migration)、事务行锁、活动选课唯一约束、版本检查、候补恢复 |
| 验证 | JUnit、MockMvc、MySQL、Vitest、Playwright、k6、[GitHub Actions](.github/workflows/verify.yml) |
| 运行 | [Docker Compose](compose.yaml)，可选 [Prometheus 和 Grafana](deploy) |

## 性能对比

以 [bc435c2](https://github.com/JackieWang61916/niceschool-academic/tree/bc435c218a79c334b34365216bf6bb9676884e9b) 为基线。两版使用同一份扩充库备份，包含 3,616 名学生和 58,440 条成绩。固定 JVM、线程和数据库连接池配置，每组预热一次后测量 20 次。浏览器与接口分时段测试，耗时受同机负载影响。

| 场景 | 优化前中位数 | 优化后中位数 | 耗时降低 |
| --- | ---: | ---: | ---: |
| 浏览器首页 | 2,592.60 ms | 270.10 ms | 89.6% |
| 工作台接口 | 2,952.73 ms | 56.57 ms | 98.1% |
| 1 人预审 | 341.42 ms | 27.96 ms | 91.8% |
| 25 人预审 | 11,097.48 ms | 91.91 ms | 99.2% |
| 100 人预审 | 49,567.52 ms | 285.40 ms | 99.4% |

首页先找出占用同一资源的教学班，再核对实际周次。预审只读取本批学生的成绩，复用同一版本的培养方案，并在一个事务里分组写入快照和通知。两版的工作台业务字段、预审结果、快照与通知摘要一致。选退课并发回归没有发生超卖或重复扣减，选课混合请求的 P95 在两轮对照中有升有降。

[P95、SQL 次数和原始样本](docs/performance.md) · [交换测试顺序后的复测](docs/performance.md#反序复测) · [256 用户并发选退课验证](docs/validation.md#并发口径)

## 持续负载与毕业审核

**256 个独立学生会话，持续 30 分钟。** 每个会话反复选课、重试和查询，选中后退课并核对个人课表。测试课程有 33 个名额。

| 检查项 | 本机结果 |
| --- | --- |
| 混合请求 | 824,067 次，平均 457.38 次/秒，P95 为 1,008.19 毫秒 |
| 名额一致性 | 32,617 对选退课，148,937 次满额拒绝，最终已选人数为 0 |
| 错误与锁等待 | HTTP 错误、业务断言失败、死锁、锁超时均为 0。行锁等待 160,254 次，平均每次 16.86 毫秒 |

[![持续负载期间每分钟完成的请求与 P95 延迟](docs/validation/sustained.svg)](docs/validation/sustained.svg?raw=true)

**锁等待集中在课程主键上。** 另用 64 个会话比较集中选一门课与分散选八门课。按原始选退请求数分摊，集中组每个请求的平均行锁等待为 31.10 和 28.98 毫秒，分散组为 1.85 和 2.00 毫秒。两轮使用相同代码，只改变请求分布。本机结果不能直接换算成线上容量。

**毕业审核。** 另一批 100 名学生覆盖免修、替代课程、学分不足和成绩更正等 10 种情况。首次 40 人达标，更正申请复核后 50 人达标。测试在终审和归档前分别修改批次最后一人的成绩，两次均整批回滚。重新核验后，50 人归档，50 人仍在读。

[测试结果与锁等待分析](docs/sustained.md) · [复跑说明](docs/operations.md#持续选退课与锁等待) · [逐分钟数据](docs/validation/sustained.json)

## 界面预览

[管理员](#管理员) · [教师](#教师) · [学生](#学生) · [校园门户与外观](#校园门户与外观) · [移动端示例](docs/mobile.md)

本次演示以 2026–2027 学年秋季学期为例。全校有 634 个教学班，学生已选课 18,701 人次。各页面使用同一套虚构校园数据，可以对照查看排课、候补、成绩和学业进度。

| 学院 | 专业 | 行政班 | 学生 | 教师 | 课程目录 | 教学场地 |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 12 | 24 | 120 | 3,616 | 216 | 444 门 | 108 处 |

以下 73 张截图均由 ego-browser 在正常桌面窗口中拍摄，原图宽 2,543 像素。展开分组可查看各个操作页面，点击图片可打开原始 PNG。

### 管理员

教务工作台集中显示师生规模、待复核成绩、课程容量、排课冲突和本学期的业务开关。

[![管理员 · 教务工作台与全校师生统计](docs/academic/admin-home.png)](docs/academic/admin-home.png?raw=true)

<details>
<summary>组织架构与师生档案（6 张）</summary>

**学院与在读人数**

[![管理员 · 学院与在读人数](docs/academic/admin-department.png)](docs/academic/admin-department.png?raw=true)

**按学院查看专业**

[![管理员 · 按学院查看专业](docs/academic/admin-major.png)](docs/academic/admin-major.png?raw=true)

**各专业的入学年级**

[![管理员 · 各专业的入学年级](docs/academic/admin-grade.png)](docs/academic/admin-grade.png?raw=true)

**行政班与班级人数**

[![管理员 · 行政班与班级人数](docs/academic/admin-organization.png)](docs/academic/admin-organization.png?raw=true)

**学生管理与学籍筛选**

[![管理员 · 学生管理与学籍筛选](docs/academic/admin-students.png)](docs/academic/admin-students.png?raw=true)

**教师管理与任职状态**

[![管理员 · 教师管理与任职状态](docs/academic/admin-teachers.png)](docs/academic/admin-teachers.png?raw=true)

</details>

<details>
<summary>学期、培养方案与教学资源（5 张）</summary>

**校历学期和业务开放范围**

[![管理员 · 校历学期和业务开放范围](docs/academic/admin-terms.png)](docs/academic/admin-terms.png?raw=true)

**培养方案及历史版本**

[![管理员 · 培养方案及历史版本](docs/academic/admin-programs.png)](docs/academic/admin-programs.png?raw=true)

**模块最低学分、绩点口径和修读要求**

[![管理员 · 模块最低学分、绩点口径和修读要求](docs/academic/admin-program-detail.png)](docs/academic/admin-program-detail.png?raw=true)

**课程目录与共享名额**

[![管理员 · 课程目录与共享名额](docs/academic/admin-courses.png)](docs/academic/admin-courses.png?raw=true)

**教学场地、校区、类型与座位数**

[![管理员 · 教学场地、校区、类型与座位数](docs/academic/admin-rooms.png)](docs/academic/admin-rooms.png?raw=true)

</details>

<details>
<summary>教学任务、自动排课与选课轮次（6 张）</summary>

**开课任务和独立教学班**

[![管理员 · 开课任务和独立教学班](docs/academic/admin-sections.png)](docs/academic/admin-sections.png?raw=true)

**8 项任务的排课预览，2,508 种候选安排**

[![管理员 · 8 项任务的排课预览，2,508 种候选安排](docs/academic/admin-solver.png)](docs/academic/admin-solver.png?raw=true)

**按教学班核对星期、节次和教室**

[![管理员 · 按教学班核对星期、节次和教室](docs/academic/admin-solver-result.png)](docs/academic/admin-solver-result.png?raw=true)

**按教师查看周课表**

[![管理员 · 按教师查看周课表](docs/academic/admin-scheduling.png)](docs/academic/admin-scheduling.png?raw=true)

**选课轮次、热门教学班与候补队列**

[![管理员 · 选课轮次、热门教学班与候补队列](docs/academic/admin-rounds.png)](docs/academic/admin-rounds.png?raw=true)

**学生选课记录与换退课管理**

[![管理员 · 学生选课记录与换退课管理](docs/academic/admin-enrollments.png)](docs/academic/admin-enrollments.png?raw=true)

</details>

<details>
<summary>考试、成绩与毕业审核（5 张）</summary>

**40 场考试、监考教师与 1,141 个考位安排**

[![管理员 · 40 场考试、监考教师与 1,141 个考位安排](docs/academic/admin-exam-office.png)](docs/academic/admin-exam-office.png?raw=true)

**成绩明细与按学期汇总**

[![管理员 · 成绩明细与按学期汇总](docs/academic/admin-grades.png)](docs/academic/admin-grades.png?raw=true)

**待复核成绩及更正申请**

[![管理员 · 待复核成绩及更正申请](docs/academic/admin-approvals.png)](docs/academic/admin-approvals.png?raw=true)

**毕业审核名单与预审状态**

[![管理员 · 毕业审核名单与预审状态](docs/academic/admin-graduation.png)](docs/academic/admin-graduation.png?raw=true)

**个人学业报告、毕业条件与待补项目**

[![管理员 · 个人学业报告、毕业条件与待补项目](docs/academic/admin-degree-detail.png)](docs/academic/admin-degree-detail.png?raw=true)

</details>

<details>
<summary>教学评价与统计分析（5 张）</summary>

**各学院在读人数、选课热度和场地使用率**

[![管理员 · 各学院在读人数、选课热度和场地使用率](docs/academic/admin-insights.png)](docs/academic/admin-insights.png?raw=true)

**跨学期平均分、不及格率与成绩分布**

[![管理员 · 跨学期平均分、不及格率与成绩分布](docs/academic/admin-grade-charts.png)](docs/academic/admin-grade-charts.png?raw=true)

**教学评价问卷题目**

[![管理员 · 教学评价问卷题目](docs/academic/admin-questions.png)](docs/academic/admin-questions.png?raw=true)

**主观评价与课堂建议**

[![管理员 · 主观评价与课堂建议](docs/academic/admin-articles.png)](docs/academic/admin-articles.png?raw=true)

**按教师统计参评人数和平均分**

[![管理员 · 按教师统计参评人数和平均分](docs/academic/admin-ratings.png)](docs/academic/admin-ratings.png?raw=true)

</details>

<details>
<summary>学籍审批与权限管理（6 张）</summary>

**学籍异动和课程免修的审批队列**

[![管理员 · 学籍异动和课程免修的审批队列](docs/academic/admin-requests.png)](docs/academic/admin-requests.png?raw=true)

**学院审核人与辅导员职责**

[![管理员 · 学院审核人与辅导员职责](docs/academic/admin-reviewers.png)](docs/academic/admin-reviewers.png?raw=true)

**系统角色**

[![管理员 · 系统角色](docs/academic/admin-roles.png)](docs/academic/admin-roles.png?raw=true)

**学生角色的授权范围及页面预览**

[![管理员 · 学生角色的授权范围及页面预览](docs/academic/admin-permissions.png)](docs/academic/admin-permissions.png?raw=true)

**菜单层级和权限管理**

[![管理员 · 菜单层级和权限管理](docs/academic/admin-menus.png)](docs/academic/admin-menus.png?raw=true)

**教务操作与处理结果**

[![管理员 · 教务操作与处理结果](docs/academic/admin-audit.png)](docs/academic/admin-audit.png?raw=true)

</details>

<details>
<summary>公告、检索与办事指引（4 张）</summary>

**校园新闻与公告管理**

[![管理员 · 校园新闻与公告管理](docs/academic/admin-news.png)](docs/academic/admin-news.png?raw=true)

**通过快捷搜索查找课程**

[![管理员 · 通过快捷搜索查找课程](docs/academic/admin-search.png)](docs/academic/admin-search.png?raw=true)

**教务助手查询实时待办**

[![管理员 · 教务助手查询实时待办](docs/academic/admin-assistant.png)](docs/academic/admin-assistant.png?raw=true)

**按角色维护校内办事知识与来源**

[![管理员 · 按角色维护校内办事知识与来源](docs/academic/admin-knowledge.png)](docs/academic/admin-knowledge.png?raw=true)

</details>

### 教师

教师工作台显示本周授课安排、各教学班的录分进度和未完成的成绩草稿。图中教师正在教授 3 个教学班。

[![教师 · 教师工作台的课程、录分进度与待办](docs/academic/teacher-home.png)](docs/academic/teacher-home.png?raw=true)

<details>
<summary>授课与成绩录入（5 张）</summary>

**按教学周查看授课表和教室**

[![教师 · 按教学周查看授课表和教室](docs/academic/teacher-timetable.png)](docs/academic/teacher-timetable.png?raw=true)

**《云计算基础》的平时分、考试分与自动保存草稿**

[![教师 · 《云计算基础》的平时分、考试分与自动保存草稿](docs/academic/teacher-grade-entry.png)](docs/academic/teacher-grade-entry.png?raw=true)

**本人授课范围内的学生成绩**

[![教师 · 本人授课范围内的学生成绩](docs/academic/teacher-grades.png)](docs/academic/teacher-grades.png?raw=true)

**已发布成绩的更正申请**

[![教师 · 已发布成绩的更正申请](docs/academic/teacher-correction.png)](docs/academic/teacher-correction.png?raw=true)

**成绩提交与复核的变更历史**

[![教师 · 成绩提交与复核的变更历史](docs/academic/teacher-history.png)](docs/academic/teacher-history.png?raw=true)

</details>

<details>
<summary>监考、教学审批与教学质量（5 张）</summary>

**监考职责与补缓考录分**

[![教师 · 监考职责与补缓考录分](docs/academic/teacher-exam-desk.png)](docs/academic/teacher-exam-desk.png?raw=true)

**任课教师与学院审批待办**

[![教师 · 任课教师与学院审批待办](docs/academic/teacher-requests.png)](docs/academic/teacher-requests.png?raw=true)

**本人各学期的教评结果**

[![教师 · 本人各学期的教评结果](docs/academic/teacher-ratings.png)](docs/academic/teacher-ratings.png?raw=true)

**各教学班成绩分布和学期趋势**

[![教师 · 各教学班成绩分布和学期趋势](docs/academic/teacher-insights.png)](docs/academic/teacher-insights.png?raw=true)

**查询本周课程和上课时段**

[![教师 · 查询本周课程和上课时段](docs/academic/teacher-assistant.png)](docs/academic/teacher-assistant.png?raw=true)

</details>

### 学生

同一位学生选了 8 门课、共 23 学分。课表按实际节次显示连堂课，学业报告按课程记录已获与在修学分。

[![学生 · 学生工作台的本周课表、学分和提醒](docs/academic/student-home.png)](docs/academic/student-home.png?raw=true)

<details>
<summary>课表、选退课与候补（7 张）</summary>

**按教学周查看完整课表**

[![学生 · 按教学周查看完整课表](docs/academic/student-timetable.png)](docs/academic/student-timetable.png?raw=true)

**从课表核对《云计算基础》的时间、地点和学分**

[![学生 · 从课表核对《云计算基础》的时间、地点和学分](docs/academic/student-lesson.png)](docs/academic/student-lesson.png?raw=true)

**在线选课的课程卡片**

[![学生 · 在线选课的课程卡片](docs/academic/student-cards.png)](docs/academic/student-cards.png?raw=true)

**列表中对比教学班容量、候补和冲突状态**

[![学生 · 列表中对比教学班容量、候补和冲突状态](docs/academic/student-enroll.png)](docs/academic/student-enroll.png?raw=true)

**预览《电影艺术鉴赏》在周课表中的位置**

[![学生 · 预览《电影艺术鉴赏》在周课表中的位置](docs/academic/student-preview.png)](docs/academic/student-preview.png?raw=true)

**《信息检索》的候补顺位与适用轮次**

[![学生 · 《信息检索》的候补顺位与适用轮次](docs/academic/student-waitlist.png)](docs/academic/student-waitlist.png?raw=true)

**本学期可退的课程**

[![学生 · 本学期可退的课程](docs/academic/student-drop.png)](docs/academic/student-drop.png?raw=true)

</details>

<details>
<summary>成绩、绩点与学业规划（6 张）</summary>

**128 学分培养方案下的模块完成情况与预警**

[![学生 · 128 学分培养方案下的模块完成情况与预警](docs/academic/student-progress.png)](docs/academic/student-progress.png?raw=true)

**按修读学期查询本人已发布成绩**

[![学生 · 按修读学期查询本人已发布成绩](docs/academic/student-grades.png)](docs/academic/student-grades.png?raw=true)

**跨学期学业报告与成绩明细**

[![学生 · 跨学期学业报告与成绩明细](docs/academic/student-report.png)](docs/academic/student-report.png?raw=true)

**个人成绩趋势与各学期选课学分**

[![学生 · 个人成绩趋势与各学期选课学分](docs/academic/student-insights.png)](docs/academic/student-insights.png?raw=true)

**查询已获学分、在修学分和绩点**

[![学生 · 查询已获学分、在修学分和绩点](docs/academic/student-assistant.png)](docs/academic/student-assistant.png?raw=true)

**按先修要求、余量和课表推荐可选课程**

[![学生 · 按先修要求、余量和课表推荐可选课程](docs/academic/student-recommend.png)](docs/academic/student-recommend.png?raw=true)

</details>

<details>
<summary>考试、申请与教学评价（5 张）</summary>

**考试日期、座位与个人准考证**

[![学生 · 考试日期、座位与个人准考证](docs/academic/student-exam-desk.png)](docs/academic/student-exam-desk.png?raw=true)

**学籍及教学事项办理记录**

[![学生 · 学籍及教学事项办理记录](docs/academic/student-requests.png)](docs/academic/student-requests.png?raw=true)

**免修申请的审核步骤与当前进度**

[![学生 · 免修申请的审核步骤与当前进度](docs/academic/student-request-detail.png)](docs/academic/student-request-detail.png?raw=true)

**按授课教师查看已评和待评课程**

[![学生 · 按授课教师查看已评和待评课程](docs/academic/student-evaluations.png)](docs/academic/student-evaluations.png?raw=true)

**教学评价问卷和分项选项**

[![学生 · 教学评价问卷和分项选项](docs/academic/student-survey.png)](docs/academic/student-survey.png?raw=true)

</details>

### 校园门户与外观

登录前可查通知和作息。登录后，用户可独立选择配色、明暗模式、字体和表格密度。

<details>
<summary>校园门户与统一登录（2 张）</summary>

**校园通知与夏冬季作息时间**

[![校园门户与外观 · 校园通知与夏冬季作息时间](docs/academic/public-portal.png)](docs/academic/public-portal.png?raw=true)

**统一登录页和图形验证码**

[![校园门户与外观 · 统一登录页和图形验证码](docs/academic/public-login.png)](docs/academic/public-login.png?raw=true)

</details>

<details>
<summary>个人偏好与消息（3 张）</summary>

**松石青配色及中文字体、图标、表格设置**

[![校园门户与外观 · 松石青配色及中文字体、图标、表格设置](docs/academic/appearance.png)](docs/academic/appearance.png?raw=true)

**校园蓝深色模式下的学生工作台**

[![校园门户与外观 · 校园蓝深色模式下的学生工作台](docs/academic/student-dark.png)](docs/academic/student-dark.png?raw=true)

**候补、考试与学业通知**

[![校园门户与外观 · 候补、考试与学业通知](docs/academic/student-notices.png)](docs/academic/student-notices.png?raw=true)

</details>

图库来自扩充后的本机演示库。仓库的[本机演示安装](docs/demo.md)使用较小的数据集，适合快速体验相同的业务流程。

## 值得尝试的工作流

```mermaid
flowchart LR
    accTitle: 高校教务系统 教学与毕业流程
    accDescr: 从培养方案出发，依次组织开课、排课、选课、考试和成绩复核。学分不足的学生回到选课环节补修，满足条件的进入毕业审核。

    curriculum["培养方案<br/>教学任务"] --> scheduling["手动排课<br/>自动排课"]
    scheduling --> enrollment["学生选课<br/>满额候补"]
    enrollment --> teaching["授课与考务<br/>成绩复核"]
    teaching --> progress["学业进度<br/>学业预警"]
    progress --> preflight["毕业预审<br/>终审与归档"]
    progress -->|待补课程| enrollment

    classDef step fill:#dbeafe,stroke:#2563eb,stroke-width:2px,color:#1e3a5f
    classDef completion fill:#dcfce7,stroke:#16a34a,stroke-width:2px,color:#14532d
    class curriculum,scheduling,enrollment,teaching,progress step
    class preflight completion
```

- **自动排课**　给教师设置不可用时段，再为教学任务生成方案。求解器考虑单双周、连堂、容量、教室类型和已有安排。管理员可以先调整预览，再整批发布。
- **热门课候补**　为满员教学班排队。名额释放后按序重新核验资格、先修课、学分和课表，自动递补并通知。刷新或重试相同请求时保留原业务回执。
- **跨角色审批**　从学生准考证申请缓考，由学院审核人处理，再由教务终审。每一步保留处理意见和时间。通过后可按获批名单另排缓考。
- **毕业审核**　从某个学生的学业明细追溯课程学分和方案版本。预审保存当时的证据，终审与归档前重新核对。成绩、学籍或规则有变化时要求重新预审。
- **教务助手**　可询问“周一有什么课”“我还差多少学分”或“满员后怎么候补”。内置检索支持按角色查找办事指引，个人数据来自授权查询。[可选本地模型](docs/demo.md#教务助手的边界)仅用于精简操作手册。

本项目从 [NiceSchool Vue v1.0.0](https://github.com/JackieWang61916/niceschool-vue/tree/v1.0.0) 延续开发，保留原提交历史、[原版界面](docs/v1-tour.md)及[页面兼容说明](docs/migration.md)。示例规则和演示数据用于开发与验证，实际部署需按照本校培养方案、审批制度和数据管理要求核对。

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

- [首页加载与批量毕业预审](docs/performance.md)对比同一份扩充校园数据下的页面时间、接口耗时与 SQL 次数。
- [可复现测试与性能记录](docs/validation.md)列出本机环境、并发场景、原始统计摘要和限制。
- [部署与验收命令](docs/operations.md)包含 Docker Compose、MySQL 集成测试、Playwright 和 k6 的运行方式。
- [业务规则与一致性](docs/architecture.md)说明学分、排课、候补、审批与毕业审核的实现边界。
- [原有教务工作流回归](docs/workflows.md)包含成绩更正、会话恢复、权限、课表及外观检查。
- [演示与项目讲解](docs/demo.md)提供三个角色的演示步骤。安装示例时使用专门的演示库，默认安装没有演示账号和登录口令。

主要业务代码见 [academic](school/src/main/java/com/nsapi/niceschoolapi/academic)、[service](school/src/main/java/com/nsapi/niceschoolapi/service) 与 [Vue 业务页面](frontend/src/views/academic)。数据库变更在 [Flyway 迁移目录](school/src/main/resources/db/migration)。项目支持明暗模式、六套基础配色、自定义颜色与中文字体偏好。旧版安装须使用隔离副本演练迁移，不能让两个版本同时向同一个数据库写入。
