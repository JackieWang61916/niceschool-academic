# 旧版界面 · NiceSchool Vue v1.0.0

[管理员端](#管理员端) · [教师端](#教师端) · [学生端](#学生端) · [外观与快捷访问](#外观与快捷访问) · [校园门户与登录](#校园门户与登录)

以下截图记录 [v1.0.0](https://github.com/JackieWang61916/niceschool-vue/tree/v1.0.0) 继承的教学工作流，师生信息、成绩和操作记录均为演示数据。展开各组可查看业务页面，点击图片可打开 2543 × 1208 原图。

### 管理员端

教务工作台把待复核成绩、待匹配教学班和排课冲突放在一起，右侧可查看师生人数、课程数量和业务开放状态。

[![教务工作台的待办、师生统计、业务开放状态和最近操作](screenshots/admin-dashboard.png)](screenshots/admin-dashboard.png?raw=true)

<details>
<summary>学期、组织与师生管理（4 张）</summary>

**学期管理**　查看选退课、成绩录入和教学评价的开放状态。

[![管理员端 · 学期管理](screenshots/admin-terms.png)](screenshots/admin-terms.png?raw=true)

**班级管理**　按学院、专业和年级查找班级，核对班级人数。

[![管理员端 · 班级管理](screenshots/admin-classes.png)](screenshots/admin-classes.png?raw=true)

**学生管理**　按班级、学号或姓名筛选学生，查看学籍状态。

[![管理员端 · 学生管理](screenshots/admin-students.png)](screenshots/admin-students.png?raw=true)

**教师管理**　按工号或姓名查找教师，查看入职日期和任职状态。

[![管理员端 · 教师管理](screenshots/admin-teachers.png)](screenshots/admin-teachers.png?raw=true)

</details>

<details>
<summary>课程、排课与学生选课（3 张）</summary>

**课程管理**　对照上课时间和容量进度，找出已满的课程。

[![管理员端 · 课程管理](screenshots/admin-courses.png)](screenshots/admin-courses.png?raw=true)

**排课管理**　按教师查看周课表，已排课程和空闲时段在同一张表中显示。

[![管理员端 · 排课管理](screenshots/admin-schedule.png)](screenshots/admin-schedule.png?raw=true)

**学生选课管理**　按学生查找选课记录，办理换课或退课。

[![管理员端 · 学生选课管理](screenshots/admin-enrollments.png)](screenshots/admin-enrollments.png?raw=true)

</details>

<details>
<summary>成绩复核与汇总（2 张）</summary>

**成绩复核**　按学期和申请类别筛选。图中没有待复核的成绩。

[![管理员端 · 成绩复核](screenshots/admin-approvals.png)](screenshots/admin-approvals.png?raw=true)

**成绩汇总**　核对平时成绩、考试成绩、综合成绩和发布状态。

[![管理员端 · 成绩汇总](screenshots/admin-grades.png)](screenshots/admin-grades.png?raw=true)

</details>

<details>
<summary>教评题目与统计（2 张）</summary>

**教评题目**　维护评价题目，查看每题的评分范围。

[![管理员端 · 教评题目](screenshots/admin-questions.png)](screenshots/admin-questions.png?raw=true)

**教师教评成绩**　按学期查看各位教师的参评人数和平均得分。

[![管理员端 · 教师教评成绩](screenshots/admin-ratings.png)](screenshots/admin-ratings.png?raw=true)

</details>

<details>
<summary>新闻、角色与权限（3 张）</summary>

**新闻管理**　查看校园公告的标题、作者和发布时间。

[![管理员端 · 新闻管理](screenshots/admin-news.png)](screenshots/admin-news.png?raw=true)

**权限管理**　按菜单层级查看各模块的权限和显示顺序。

[![管理员端 · 权限管理](screenshots/admin-menus.png)](screenshots/admin-menus.png?raw=true)

**角色授权**　展开学生角色的权限树，预览授权范围和变更。

[![管理员端 · 角色授权](screenshots/admin-permissions.png)](screenshots/admin-permissions.png?raw=true)

</details>

### 教师端

教师可以从本周课表进入教学班，按课程跟进成绩录入进度。图中《中国现代文学》已录完，《大学写作》还有 4 人待录。

[![教师工作台的本周授课安排和两个教学班的录分进度](screenshots/teacher-dashboard.png)](screenshots/teacher-dashboard.png?raw=true)

<details>
<summary>授课表与成绩录入（3 张）</summary>

**我的授课表**　按星期和节次查看授课安排，也可以直接进入成绩录入。

[![教师端 · 我的授课表](screenshots/teacher-timetable.png)](screenshots/teacher-timetable.png?raw=true)

**待录成绩**　为《大学写作》设置平时成绩占比，逐行录入或批量粘贴分数。

[![教师端 · 待录成绩](screenshots/teacher-entry.png)](screenshots/teacher-entry.png?raw=true)

**已提交成绩**　查看《中国现代文学》的平时成绩、考试成绩和综合成绩。

[![教师端 · 已提交成绩](screenshots/teacher-submitted.png)](screenshots/teacher-submitted.png?raw=true)

</details>

<details>
<summary>成绩查询、更正与教评反馈（3 张）</summary>

**学生成绩**　按课程、班级或学期查找已发布的成绩和历史记录。

[![教师端 · 学生成绩](screenshots/teacher-grades.png)](screenshots/teacher-grades.png?raw=true)

**申请更正成绩**　对照原综合成绩核对分数，填写更正原因。

[![教师端 · 申请更正成绩](screenshots/teacher-correction.png)](screenshots/teacher-correction.png?raw=true)

**教师教评成绩**　查看本人各学期的参评人数和平均得分。

[![教师端 · 教师教评成绩](screenshots/teacher-ratings.png)](screenshots/teacher-ratings.png?raw=true)

</details>

### 学生端

学生登录后可以查看今天的课、本周安排、已选学分和最近成绩。点击课表中的课程即可查看上课时间和授课教师。

[![学生工作台的本周课程、学分、待办提醒和最近成绩](screenshots/student-dashboard.png)](screenshots/student-dashboard.png?raw=true)

<details>
<summary>周课表与课程详情（2 张）</summary>

**我的课表**　按周查看每天 12 个节次的课程安排。

[![学生端 · 我的课表](screenshots/student-timetable.png)](screenshots/student-timetable.png?raw=true)

**课程详情**　从工作台打开《大学写作》，查看教师、教学班、上课时间、教室和学分。

[![学生端 · 课程详情](screenshots/student-detail.png)](screenshots/student-detail.png?raw=true)

</details>

<details>
<summary>在线选课、课表预览与退课（4 张）</summary>

**在线选课 · 卡片视图**　对比课程、教师、学分和余量，底部显示已选课程数和总学分。

[![学生端 · 在线选课 · 卡片视图](screenshots/student-cards.png)](screenshots/student-cards.png?raw=true)

**在线选课 · 列表视图**　逐行对比教学班、上课时间、容量和选课状态。

[![学生端 · 在线选课 · 列表视图](screenshots/student-courses.png)](screenshots/student-courses.png?raw=true)

**课表预览**　在选课页展开周课表，对照各门课的上课时段。

[![学生端 · 课表预览](screenshots/student-preview.png)](screenshots/student-preview.png?raw=true)

**退课**　单独列出可以退选的课程。图中可退选《大学写作》。

[![学生端 · 退课](screenshots/student-drop.png)](screenshots/student-drop.png?raw=true)

</details>

<details>
<summary>成绩查询与教学评价（2 张）</summary>

**我的成绩**　按学期查看已发布的成绩明细和累计学分。

[![学生端 · 我的成绩](screenshots/student-grades.png)](screenshots/student-grades.png?raw=true)

**教学评价**　按授课教师和课程查看参评状态。图中 3 门课都已完成评价。

[![学生端 · 教学评价](screenshots/student-evaluations.png)](screenshots/student-evaluations.png?raw=true)

</details>

### 外观与快捷访问

<details>
<summary>配色、深色模式与快捷搜索（3 张）</summary>

**外观设置**　选择配色、显示模式、中文字体、图标线宽和表格密度。

[![外观与快捷访问 · 外观设置](screenshots/appearance.png)](screenshots/appearance.png?raw=true)

**深色模式**　同一位学生使用校园蓝深色模式时的工作台。

[![外观与快捷访问 · 深色模式](screenshots/student-dashboard-dark.png)](screenshots/student-dashboard-dark.png?raw=true)

**快捷访问**　按 `Ctrl+K` 或 `⌘K` 搜索功能，星标常用入口。

[![外观与快捷访问 · 快捷访问](screenshots/quick-search.png)](screenshots/quick-search.png?raw=true)

</details>

### 校园门户与登录

<details>
<summary>校园公告、作息时间与中文登录页（2 张）</summary>

**校园门户**　查看各节课的起止时间和校园公告。

[![校园门户与登录 · 校园门户](screenshots/portal.png)](screenshots/portal.png?raw=true)

**登录页**　从校园门户进入登录页，右上角可切换外观。

[![校园门户与登录 · 登录页](screenshots/login.png)](screenshots/login.png?raw=true)

</details>
