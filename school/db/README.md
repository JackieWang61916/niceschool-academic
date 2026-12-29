# MySQL 8 · 安装和升级

新建空库 `niceschool_academic` 后，首次启动使用仅有该库 DDL 和 DML 权限的迁移账号。Flyway 从随包发布的 `school.sql` 安装 v1.0.0 基线，按版本执行 `src/main/resources/db/migration`。常规运行可通过独立账号只授业务表读写和迁移历史查询权限。不要修改已执行的迁移。

## 已有 v1.0.0

1. 停止写入，备份原库、上传文件和旧版 JAR。在隔离的数据库副本上核对库名并运行 `school/db/check-integrity.sql`，特别是当前学期、重复选课、成绩和教学班归属。发现冲突时先人工核对。
2. 将 `DB_NAME` 指向副本。首次启动显式加 `--school.upgrade-v1=true`，确认已验证基线后再执行增量迁移。不要在旧实例上原地升级。原有成绩状态、修读学期和课程版本来源见[架构说明](../../docs/architecture.md)。
3. 去掉一次性参数重启，确认历史校验通过，对比学生数、选课数、各成绩状态数量和合计。MySQL DDL 隐式提交，遇到失败请用备份创建新副本排查。旧版回退时先处理切换后新增的业务数据，再切回原库、旧 JAR 和对应的上传目录。
4. 独立测试可运行 `mvn -f school/pom.xml -Dtest=MigrationIT test`。该用例只使用本机 MySQL，创建随机名称的测试库并在结束后清理。其专用账号需要对应的建库、删库及读写权限。

## MySQL 8 默认排序规则

旧版教室名称和授课记录使用 `utf8mb4_general_ci`。若新库默认使用 `utf8mb4_0900_ai_ci`，V11 迁移会对齐新增的时段教室字段，使合并课表中的教室比较保持兼容。无需变更 MySQL 服务器或整库的排序规则。已有 V10 实例应在库副本上执行升级，保留 Flyway 历史表。迁移测试分别覆盖旧版 general_ci 数据及新建的 0900_ai_ci 库。

## Academic 升级后的数据核验

在目标副本上执行 `SOURCE school/db/check-academic.sql`，核对迁移失败记录、实际选课人数、教学周冲突、独立容量、候补、考场与归档记录。结果为非零时需先核查对应明细。旧版 `check-integrity.sql` 只适合 v1 迁移前使用，其容量和时段统计不区分独立教学班或单双周。

## 从更早的 Vue 版本迁至 v1.0.0

以下流程针对首版 Vue 项目 `4b13f91` 的数据库。保留原应用、独立数据库备份和上传目录，在副本上先演练。DDL 会隐式提交，请勿依赖整份 SQL 的事务回滚。正式切换前先暂停旧应用写入，避免在两份库中同时修改业务数据。

从项目根目录启动 MySQL 客户端，连接待升级的副本并核对库名。升级账号需要建表、建索引、修改表结构和读写数据的权限。

```powershell
mysql --host=127.0.0.1 --port=3306 --user=operator --password --database=school_copy --default-character-set=utf8mb4
```

```sql
SELECT DATABASE(), VERSION();
SELECT COUNT(*), SUM(normalexam), SUM(testexam), SUM(sumexam) FROM stu_exam;
SOURCE school/db/upgrade-workflows.sql
SOURCE school/db/check-integrity.sql
SOURCE school/db/explain-access.sql
SELECT COUNT(*), SUM(normalexam), SUM(testexam), SUM(sumexam) FROM stu_exam;
```

[工作流脚本](upgrade-workflows.sql)为原选课和授课关系指定默认学期，只自动匹配班级和课程能唯一确定的有效教学班。旧成绩默认为已发布，原修读学期、分数和教评统计保留。默认学期暂不限定起止日期，三项业务开关保持开启。请在开放使用前核对校历和教务开关。原系统没有可信的校历编号，脚本不推测历史记录具体属于哪一年。

重复运行会跳过已有表、字段和同名索引。管理员菜单只在新建相应菜单时授权。若使用定制菜单或角色，请检查“学期管理”“成绩复核”“操作记录”是否存在及其所属分组。仅缺旧版访问索引时，可另行运行 [upgrade-access-indexes.sql](upgrade-access-indexes.sql)，该脚本需要创建临时表的权限。

## 历史数据核查

[只读检查](check-integrity.sql)返回的是待核对记录。复核当前学期数量、教学班归属、重复选课、重复成绩、重复教评、未匹配授课、草稿关联、教室与学生冲突等。未排课的必修课可以暂时没有教学班，排课后再检查。在管理端核对学生选课关系，避免根据姓名或同名课程猜测匹配。执行计划示例请按副本数据调整参数。

当课程缓存人数与实际明细不符时，先确认目标库且暂停写入，再按需执行 `SOURCE school/db/repair-course-counts.sql`。该脚本只重算当前学期有效课程的缓存人数，不扩大容量。处理完后复跑检查，并对照升级前后成绩数量与合计。

## 切换与回退

新版应用指向已验证的库副本，使用只具备业务读写权限的账号。核对三类角色的登录、课表、成绩和教评。若要回退，先停止新应用写入，核对切换后的新增记录，再将原应用指向其原数据库与上传目录。不要在新表上反向执行未经验证的删列脚本。

## MySQL 工作流测试

仅使用本机的独立测试库。测试会创建临时用户并走真实的 MyBatis、Shiro 和事务逻辑，验证码生成器由测试替身控制。业务写入在测试事务结束时回滚。MySQL 自增计数器仍可能前进。

先在 MySQL 客户端里创建空测试库，首次测试自动迁移。若已完成这一步且测试库中的账号表仍为空，可直接重跑测试。

```sql
CREATE DATABASE niceschool_academic_it CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;

```

使用拥有测试库读写权限的专用账号，在项目根目录运行以下 PowerShell 7 命令。

```powershell
$env:MYSQL_IT_PORT = '3306'
$env:DB_USERNAME = 'niceschool_test'
$env:DB_PASSWORD = Read-Host '测试库密码' -MaskInput
mvn -f school/pom.xml '-Dtest=MySqlWorkflowIT' test
```

测试只连接 `127.0.0.1` 上的 `niceschool_academic_it`，账号表必须为空。不要将测试账号授予生产库权限。

## 并发选课验证

在同一专用测试库和环境变量下，单独运行以下命令。该测试要求账号、人员、机构、课程和选课表均为空，禁止与工作流测试并行。

```powershell
mvn -f school/pom.xml '-Dtest=MySqlSeatRaceIT' test
```

第一组测试在 8 个数据库连接下启动 64 个客户端线程，共三轮。第一轮不同学生争抢 7 个名额，第二轮同一人重复退课，第三轮重复选回。第二组在同一配置下检验同编号请求的回执和并发退课后顺序递补。每轮校验实际记录数、不同学生数和缓存人数。为验证真实提交与锁竞争，测试会在空库内提交临时数据，结束时按专用标识清理。进程意外中断后请在新的空测试库重跑。该验证用于检查事务一致性，吞吐量与 HTTP 测量范围请参见[验收记录](../../docs/validation.md)。
