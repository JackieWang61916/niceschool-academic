# 本机演示与面试路径

演示数据与正式初始化分开。脚本只接受本机回环上的 `niceschool_academic_demo`，要求账号、师生、组织、课程和教室为空。默认安装不含演示用户。演示安装器及测试验证码替身都在测试源码目录，正式 JAR 只使用真实图形验证码。

## 1. 准备独立演示库

在 MySQL 8 客户端执行以下语句。将该库的建表、建视图、索引、迁移和读写权限授予本机演示账号。不要为演示程序授予其他业务库权限。

```sql
CREATE DATABASE niceschool_academic_demo CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
```

## 2. 创建示例数据

下面使用 PowerShell 7，在仓库根目录运行。登录口令至少 16 位，仅用于该演示库。切勿使用真实用户的密码。首次执行前确认应用没有连接这个库。

```powershell
$env:DB_HOST = '127.0.0.1'
$env:DB_PORT = '3306'
$env:DB_NAME = 'niceschool_academic_demo'
$env:DB_USERNAME = Read-Host 'MySQL 演示库账号'
$env:DB_PASSWORD = Read-Host 'MySQL 演示库密码' -MaskInput
$env:ACADEMIC_DEMO_PASSWORD = Read-Host '三类演示账号的登录口令' -MaskInput
mvn -B -ntp -f school/pom.xml clean verify
if ($LASTEXITCODE -ne 0) { throw '构建失败' }
mvn -B -ntp -f school/pom.xml '-Dexec.skip=true' '-Dtest=DemoBootstrap' test
$env:ACADEMIC_DEMO_PASSWORD = $null
if ($LASTEXITCODE -ne 0) { throw '演示数据初始化失败' }
java -jar school/target/niceschool-academic-2.0.0.jar --server.address=127.0.0.1 --school.check-solver=true
```

后续使用同一库时直接启动 JAR，不再执行 `DemoBootstrap`。登录[统一入口](http://127.0.0.1:8080/#/login)，手动填写登录页显示的验证码。需要同时演示三个角色时请用三个独立浏览器上下文，避免共享同一会话。

| 身份 | 本机演示账号 | 重点操作 |
|---|---|---|
| 教务管理员 | `demo-admin` | 排课预览、考场分配、学籍终审、毕业预审 |
| 教师 | `2025001` | 课表、补考录分、学院审核、班级成绩分布 |
| 学生 | `20250001` | 课程、候补位置、学分差额、考试与缓考 |

演示学院、教师、学生和成绩均为合成数据。方案中的学分、及格线、绩点和流程只用来演示规则，不能当成任何学校的实际规定。

## 3. 五分钟走查

1. **管理员打开教学计划和智能排课。** 看三个待排教学任务，给一位教师设置禁排时段后生成预览。检查课表代价和期望星期满足数。放弃预览可重复演示，确认发布才写入课表。
2. **学生打开我的学业。** 核对课程要求、实践教学和通识选修差额。在“教务助手”提问“我还差多少学分”或“推荐选什么课”，点开依据并跳转到对应模块。学生已选的课程中有连堂安排，课表显示多节，学分不会重复累计。
3. **查看候补。** 在“我的候补”查看信息检索课的排队位置。管理员可在“学生选课管理”筛选这门课，按本人演示目标为其中一个已选同学退课。重新打开学生课表和通知，核对自动递补及人数变更。此操作会改变演示记录。
4. **完成一次真实审批。** 学生从“我的考试”打开缓考申请，在“学籍与审批”点击新建申请，确认场次后提交。教师处理学院节点，管理员终审。回到学生考试页查看“已缓考”。管理员随后可为同一教学班安排缓考。
5. **解释预审与归档。** 查看“毕业审核”的学业明细和预审快照。演示学生刻意保留未修课程，系统会列明缺口。完整的通过、退回、改分失效与归档测试见 [DegreeIT](../school/src/test/java/com/nsapi/niceschoolapi/academic/DegreeIT.java)。

## 教务助手的边界

在没有额外模型服务时即可使用。内置 21 条带角色的操作指引。系统以中文字符片段建立稀疏 TF-IDF 向量，按余弦相似度选取最多三条可读来源。管理员在知识库管理中添加有来源的制度条目，可指定可见身份并控制启停。课表、学业报告、考试、候补和选课建议经过后端身份校验，查无依据时会提示人工核实。

可选的本地模型用于精简内置指引。若服务器已有[兼容 Ollama 的本机接口](https://docs.ollama.com/api/chat)，可用环境变量 `ACADEMIC_LOCAL_MODEL` 指定已经安装的模型名，`ACADEMIC_MODEL_PORT` 默认 11434。目标固定为同机回环地址，容器内的回环地址指向容器自身。模型收到的是内置指引标题和正文，不包含问题原文、个人查询结果或校内知识条目。超时、响应格式无效、服务繁忙时直接返回检索原文。模型无选课、改分、审批或归档权限。模型摘要须以附带的手册原文为准。
