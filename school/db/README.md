# MySQL 8 数据库升级与核查

新建空库可导入主项目的 `school/school.sql`，其中已包含业务表、基础字典、菜单、角色及索引。该文件仅适合新建的空数据库。已有数据的数据库请使用本目录的 `upgrade-access-indexes.sql`。

## 已有库升级

从项目根目录（含 `school/` 的目录）打开 MySQL 客户端并选择目标库。示例中的用户名和库名按实际环境替换。

```powershell
mysql --host=127.0.0.1 --port=3306 --user=operator --password --database=niceschool_vue --default-character-set=utf8mb4
```

```sql
SELECT DATABASE(), VERSION();
SOURCE school/db/check-integrity.sql
SOURCE school/db/explain-access.sql
SOURCE school/db/upgrade-access-indexes.sql
SOURCE school/db/explain-access.sql
```

升级账号需要能对目标表执行 `ALTER TABLE ... ADD INDEX`，并具有该库的 `CREATE TEMPORARY TABLES` 权限。脚本先列出各表待执行的 `ALTER TABLE`，再按表建立普通索引。MySQL 在线建索引仍需在开始和结束时取得元数据锁，大库可安排在低峰时段运行。若中途退出，重新执行即可补齐其余索引。已有可见 B-tree 索引具有相同完整列前缀时会跳过。如果预定索引名已被其他定义占用，请先核对报错表的 `SHOW INDEX`。重跑时，空的 DDL 列表表示所有索引均已覆盖。

## 执行计划对照

在升级前后的两个数据库副本分别运行 `explain-access.sql`。脚本只输出查询计划，示例参数可替换为各自测试库内的数据。重点核对选课余量、重复选课检查、学期成绩、教师授课与学生教评查询所用索引及估算扫描行数。空库上的执行计划不能代表实际业务负载。

## 历史数据核查

`check-integrity.sql` 在只读事务中列出待核对的记录。主项目种子数据中有 4 门课的缓存人数与有效选课明细不一致，有 10 条有效选课缺少该班级的有效授课安排。重复有效选课、同一选课同学期重复成绩、重复有效教评、成绩归属异常和有效账号间的登录标识冲突均返回空集。

修复人数时，先暂停教务系统和其他客户端的业务写入，再运行 `check-integrity.sql`。核对第一组结果的课程编号、缓存人数与有效人数后，在已确认的库执行 `SOURCE school/db/repair-course-counts.sql`。脚本只更新两项人数不一致的有效课程，返回变更行数。复查第一组结果后即可恢复写入。若有效人数超过容量，仍会列在核查结果中。

缺少授课安排时，按返回的 `scid`、`classid` 和 `cid` 核实教师及其排课。这些关系需结合真实教务记录处理。

## MySQL 工作流测试

仅使用本机的独立测试库。测试会创建临时用户并走真实的 MyBatis、Shiro 和事务逻辑，验证码生成器由测试替身控制。业务写入在测试事务结束时回滚。MySQL 自增计数器仍可能前进。

先在 MySQL 客户端里创建测试库并导入表结构。若已完成这一步且测试库中的账号表仍为空，可直接重跑测试。

```sql
CREATE DATABASE niceschool_vue_it CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE niceschool_vue_it;
SOURCE school/school.sql
```

使用拥有测试库读写权限的专用账号，在项目根目录运行以下 PowerShell 7 命令。

```powershell
$env:MYSQL_IT_PORT = '3306'
$env:DB_USERNAME = 'niceschool_test'
$env:DB_PASSWORD = Read-Host '测试库密码' -MaskInput
mvn -f school/pom.xml '-Dtest=MySqlWorkflowIT' test
```

测试只连接 `127.0.0.1` 上的 `niceschool_vue_it`，账号表必须为空。不要将测试账号授予生产库权限。
