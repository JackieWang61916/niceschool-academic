# 构建、部署与验收

## 本机或 CI

使用 Java 17、Maven 3.9、Node.js 24、MySQL 8.4。前端依赖使用 `frontend/package-lock.json`。运行完整构建后再运行带 `-Dexec.skip=true` 的独立集成测试，以便浏览器能加载本次构建的资源。

```sh
npm --prefix frontend ci
npm --prefix frontend test
mvn -B -ntp -f school/pom.xml clean verify
```

MySQL 集成测试只使用回环地址。请为测试准备专用 MySQL 实例和专用账号，指定 `MYSQL_IT_PORT`、`DB_USERNAME` 和 `DB_PASSWORD`。在空的测试实例中建立数据库。

```sql
CREATE DATABASE niceschool_academic_it CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
```

测试账号需有上述库的结构和读写权限。迁移及 HTTP 验收用例另外创建随机名称的独立库，前缀分别为 `ns_ac_migrate_` 和 `ns_http_`，用例完成后会清理本次创建的库。不要在业务库运行测试。迁移测试涵盖拒绝未知旧库、重复选课检查、带历史成绩升级、约束验证和第二次启动。

```sh
python -m pip install -r qa/requirements.txt
python -m playwright install chromium
# 安装 k6 并确保其在 PATH 中
export QA_BROWSER=1 QA_VUS=128
mvn -B -ntp -f school/pom.xml -Dexec.skip=true '-Dtest=*IT' test
```

PowerShell 中用 `$env:QA_BROWSER='1'` 和 `$env:QA_VUS='128'` 代替 export。可通过 `QA_PYTHON`、`QA_CHROMIUM` 和 `QA_K6` 分别指定程序路径。在 Windows 下推荐使用 PowerShell 7。默认 `QA_VUS=0` 不启动外部压测，可配置 8 至 256。`QA_BROWSER` 缺省时仅保留 HTTP 冒烟测试及已启用的压测。不要并行执行几个共享 MySQL 测试库的测试进程。

[浏览器回归](../qa/browser.py)在三个独立上下文里登录，检查角色入口、单页渲染、可见错误、图表、排课求解、报告下载、权限跳转和五档视口。验证码生成器仅在隔离的 Spring 测试进程中替换，生产应用不包含测试用户或验证码开关。截图与明细写入 `school/target/acceptance`，下次 clean 之前请留存需要的报告。

[并发验收](../qa/enrollment.js) 由 [CampusHttpIT](../school/src/test/java/com/nsapi/niceschoolapi/academic/CampusHttpIT.java) 启动，只接受测试进程传入的回环地址和临时会话。先登录不同的学生账号，再由 k6 发起选课、同请求重试、列表和工作台读取。第二轮将成功选中的学生会话分给多个并发用户，竞争释放同一批名额并重试。每轮分别对照成功数、预期拒绝数、业务断言、数据库有效明细、去重学生数和课程缓存人数。登录准备不计入压测延迟。同机测试默认给 k6 设置 `GOMAXPROCS=4`，可通过 `QA_K6_PROCS` 调整压测端的并行处理配额，服务端 JVM 另用 `-XX:ActiveProcessorCount=4` 指定。两者均不限制并发连接数。每 10 毫秒采样 Tomcat 连接、活跃工作线程和数据库连接池峰值。默认所有虚拟用户按冷连接直接发起请求。设置 `QA_REUSE=1` 可对照测试提前建立连接的情况，预热时每名虚拟用户先访问一次自己的会话，统一时刻再提交。该模式的请求总数包含这些预热读取，吞吐量包含准备时间。结果 JSON 存在验收目录，禁止把会话、数据库连接信息或原始日志提交到 Git。

### 持续选退课与锁等待

在前面的完整构建和本地 MySQL 测试环境准备好后，从项目根目录执行。沿用同一个 `CampusHttpIT`，每个测试进程先创建随机库并准备临时账号。只允许在专用的本机测试实例运行，其他客户端的写入会污染 InnoDB 实例级计数。压测脚本只连接回环地址。

```sh
export QA_BROWSER=1 QA_VUS=256 QA_K6_PROCS=4
export QA_SOAK_SECONDS=1800 QA_LOCK_SECONDS=60
export JAVA_TOOL_OPTIONS='-Xms96m -Xmx896m -XX:ActiveProcessorCount=4 -Dfile.encoding=UTF-8'
mvn -B -ntp -f school/pom.xml -Dexec.skip=true '-Dtest=*IT' test
python qa/sustained_report.py school/target/acceptance/sustained.json --chart school/target/acceptance/sustained.svg
```

PowerShell 环境变量用 `$env:QA_SOAK_SECONDS = '1800'` 这样的写法。可单独选择 `-Dtest=CampusHttpIT` 执行 HTTP 验证，或用 `-Dtest=MixedDegreeIT` 只跑 100 人毕业审核。两个测试类各自使用独立的 `ns_http_` 临时库，结束时清理。混合审核用例无需启动 k6，也无需设置并发参数。

| 参数 | 缺省值 | 行为 |
| --- | ---: | --- |
| `QA_SOAK_SECONDS` | 0 | 0 关闭，10–3600 为持续负载秒数。使用全部 `QA_VUS` 会话，每人循环操作，轮间停顿 0.5 秒 |
| `QA_LOCK_SECONDS` | 0 | 0 关闭，10–3600 为每个对照阶段的秒数。用前 64 个会话，数量不足时全部使用。执行集中、分散、分散、集中四阶段 |

两项可单独启用，任一非零时 `QA_VUS` 需设为 8–256。保留原来的选课和退课短时突发，在已选人数归零后再运行长测。持续阶段和四个对照阶段各启动一次 k6，阶段结束后等待未完成的迭代收尾。GitHub Actions 使用 64 个会话、20 秒持续负载和每段 10 秒的对照，主要验证脚本、事务和采样链路。正式长测数据来自本机。

**采样权限。** 测试账号须能读取 `performance_schema.data_lock_waits`、`performance_schema.data_locks` 和 `information_schema.innodb_metrics`。启用 MySQL Performance Schema 并确保行锁等待次数、等待时间、死锁、锁超时四项计数均可读。缺失或重置计数、采样中断、出现死锁或锁超时都会使测试失败。观测连接只读，独立于应用连接池。不要向生产应用账号追加监控权限。

**验收与复核。** 每个阶段检查客户端断言、重复请求回执、选退配对、通知数、课程容量和余留记录。只在所有已启用阶段验证成功后生成 `school/target/acceptance/sustained.json`。单个阶段的 `*-client.json` 仅用于排错。请检查 Maven 退出状态，避免把上次构建的文件当成本轮结果。图表需要至少两分钟的整分钟持续负载，短测时省略 `--chart`。

也可用 Python 3.10 以上版本直接复核仓库随附数据，无需连接 MySQL。

```sh
python qa/sustained_report.py docs/validation/sustained.json
```

参见[实测数据与分析](sustained.md)、[持续压测脚本](../qa/sustained-enrollment.js)和[混合毕业审核测试](../school/src/test/java/com/nsapi/niceschoolapi/academic/MixedDegreeIT.java)。

### 只读连接对照

在自己的隔离实例启动后，可对作息表接口发起 256 个并发读取。下列例子使用 PowerShell，`QA_PORT` 应为本地测试服务端口。这一用例不涉及选课写入，便于区分建连失败和事务失败。

```powershell
$env:QA_PORT = '18094'
$env:GOMAXPROCS = '4'
k6 run --no-usage-report qa/socket-burst.js
```

## Docker Compose

Compose 使用独立的 MySQL 卷和应用数据卷。只将应用端口绑定到宿主机回环地址。反向代理上线时应使用 HTTPS、正确传递来源并配置可信代理。应用镜像使用非 root 用户运行。原生库需与运行架构匹配，镜像内 Maven 针对目标平台构建。

1. 复制根目录的 `.env.example` 为本机 `.env`，填写随机数据库密码。数据库初始化后变更密码须同步更新库内账号。不要提交 `.env`。
2. 首次安装从空数据卷开始。先在终端设置临时环境变量 `INITIAL_ADMIN_PASSWORD`，使用至少 12 位的独立口令。不要把口令写入命令行历史。
3. 运行以下命令。等待首次管理员创建和服务启动，按 Ctrl+C 结束一次性容器。清除临时环境变量，再启动常驻服务。

```sh
docker compose config --quiet
docker compose build app
docker compose run --rm -e INITIAL_ADMIN_PASSWORD app --school.bootstrap-admin=true
docker compose up -d --wait
```

常规访问[校园门户](http://127.0.0.1:8080/)和[登录页](http://127.0.0.1:8080/admin)。管理员账号为 `admin`。已有账号时禁止再次初始化。停止时运行 `docker compose down`，保留数据库和头像卷。更新前请先做[备份与迁移验证](../school/db/README.md)。

## 可观测性

管理员会话可访问 `/internal/metrics`，查看请求汇总、连接池使用、JVM 与缓存。耗时统计只使用路由模板，P50、P95 和 P99 取每个路由最近 512 个样本。HTTP 错误统计只涵盖状态码 400 及以上，选课满额等业务拒绝在压测中单独断言。

如需额外的监控容器，请在本机 `.env` 中配置至少 32 字符的独立随机令牌 `SCHOOL_METRICS_TOKEN`，再设置独立的 `GRAFANA_PASSWORD`。使用支持环境变量型 secrets 的 Docker Compose。

```sh
docker compose --profile monitoring config --quiet
docker compose --profile monitoring up -d --wait
```

[Grafana](http://127.0.0.1:3000) 使用管理员 `admin` 和配置的 Grafana 口令。[Prometheus](http://127.0.0.1:9090) 每 15 秒读取受 Bearer 令牌保护的 `/internal/scrape`。未配置有效令牌时该端点返回 404。不要把 Grafana、Prometheus 或数据库直接暴露到公网。仓库附带[仪表板](../deploy/dashboards/academic.json)和[自动化验收工作流](../.github/workflows/verify.yml)。工作流执行测试、构建和临时容器冒烟验证，不向任何生产服务器部署。
