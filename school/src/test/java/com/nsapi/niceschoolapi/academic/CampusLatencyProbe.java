package com.nsapi.niceschoolapi.academic;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.google.code.kaptcha.impl.DefaultKaptcha;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.junit4.SpringRunner;

import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;
import static org.mockito.Mockito.doReturn;

/**
 * Explicit opt-in only. Measures real HTTP requests on a disposable, already migrated
 * copy of a synthetic campus. It commits preflight reports, audit entries and notices.
 * Never point this probe at an operational database. See docs/performance.md.
 */
@RunWith(SpringRunner.class)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "server.address=127.0.0.1","school.bootstrap-admin=false","school.seat-recovery=false",
        "spring.flyway.enabled=false","spring.datasource.hikari.maximum-pool-size=8",
        "spring.datasource.hikari.minimum-idle=2","server.tomcat.threads.max=160"})
public class CampusLatencyProbe {
    private static final String SCHEMA = System.getenv("PERF_SCHEMA");
    private static final int PORT = Integer.parseInt(System.getenv().getOrDefault("MYSQL_IT_PORT","3306"));
    private static final String URL = "jdbc:mysql://127.0.0.1:"+PORT+"/";

    @DynamicPropertySource
    static void isolate(DynamicPropertyRegistry registry) {
        if (SCHEMA==null || !SCHEMA.matches("ns_perf_[a-z0-9_]{3,40}"))
            throw new IllegalArgumentException("Set PERF_SCHEMA to a disposable ns_perf_ database copy");
        registry.add("spring.datasource.url",()->URL+SCHEMA+"?characterEncoding=UTF-8&serverTimezone=Asia/Shanghai");
    }

    @LocalServerPort int port;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @MockitoSpyBean(name="captchaProducer") DefaultKaptcha captcha;
    private final HttpClient client=HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    private final List<Map<String,Object>> runs=new ArrayList<>();
    private final Map<String,String> checksums=new TreeMap<>();
    private final Map<String,Object> report=new LinkedHashMap<>();
    private JdbcTemplate observer;
    private String origin;
    private String session;
    private JsonNode workspace;
    private final Path output=Path.of(System.getenv().getOrDefault("PERF_REPORT","target/latency.json")).toAbsolutePath();

    @Test
    public void measureOnCopy() throws Exception {
        assertEquals(SCHEMA,db.queryForObject("select database()",String.class));
        assertEquals("Use the expanded synthetic campus only",3,count("sys_user"));
        assertEquals(1,db.queryForObject("select count(*) from sys_user where id='sample-demo-admin' and login_name='demo-admin'",
                Integer.class).intValue());
        List<Integer> ids=db.queryForList("""
                select sid from student where is_del=0 and stustate=0 order by sid limit 100
                """,Integer.class);
        assertEquals(100,ids.size());
        observer=new JdbcTemplate(new DriverManagerDataSource(URL+"performance_schema",
                System.getenv("DB_USERNAME"),System.getenv("DB_PASSWORD")));
        var sizes=new LinkedHashMap<String,Integer>();
        for (String table:List.of("student","course","tch_course","academic_slot","stu_course","stu_exam","degree_review"))
            sizes.put(table,count(table));
        report.put("rows",sizes);
        report.put("logicalCPUs",Runtime.getRuntime().availableProcessors());
        report.put("maxHeap",Runtime.getRuntime().maxMemory());
        report.put("mysql",db.queryForObject("select version()",String.class));
        report.put("bufferPool",db.queryForObject("select @@innodb_buffer_pool_size",Long.class));
        report.put("runs",runs);
        report.put("checksums",checksums);
        origin="http://127.0.0.1:"+port;
        login();
        int repetitions=Integer.parseInt(System.getenv().getOrDefault("PERF_REPEATS","20"));
        assertTrue(repetitions>0 && repetitions<=100);
        Files.createDirectories(output.getParent());
        for (int size : List.of(0,1,25,100)) {
            for (int index=0;index<=repetitions;index++) measure(ids.subList(0,size),index);
        }
        if ("1".equals(System.getenv("PERF_BROWSER"))) browser(repetitions);
        if ("1".equals(System.getenv("PERF_BURST"))) {
            burst("workspaceBurst",List.of(),8);
            burst("preflightBurst",ids.subList(0,25),4);
            if ("1".equals(System.getenv("PERF_STRESS"))) burst("workspaceStress",List.of(),64);
        }
        save();
    }

    private void save() throws Exception {
        Files.writeString(output,json.writerWithDefaultPrettyPrinter().writeValueAsString(report));
    }

    private void login() throws Exception {
        String password=Objects.requireNonNull(System.getenv("PERF_DEMO_PASSWORD"));
        String code=UUID.randomUUID().toString().substring(0,4);
        doReturn(code).when(captcha).createText();
        var challenge=client.send(request("/getCaptcha").build(),HttpResponse.BodyHandlers.discarding());
        var login=client.send(request("/admin/login").header("Origin",origin).header("Cookie",cookie(challenge.headers()))
                .header("Content-Type","application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("username=demo-admin&code="+code+"&password="+
                        URLEncoder.encode(password,StandardCharsets.UTF_8))).build(),HttpResponse.BodyHandlers.ofString());
        assertTrue(json.readTree(login.body()).path("success").asBoolean());
        session=cookie(login.headers());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(origin+path)).timeout(Duration.ofMinutes(4));
    }
    private String cookie(HttpHeaders headers) {
        return headers.allValues("set-cookie").stream().flatMap(h->HttpCookie.parse(h).stream())
                .filter(c->"JSESSIONID".equals(c.getName()) && !c.hasExpired()).map(c->"JSESSIONID="+c.getValue())
                .reduce((a,b)->b).orElseThrow();
    }
    private int count(String table) { return db.queryForObject("select count(*) from "+table,Integer.class); }
    private long lastId(String table,String key) {
        return db.queryForObject("select coalesce(max("+key+"),0) from "+table,Long.class);
    }
    private long statements() {
        return observer.queryForObject("""
                select coalesce(sum(count_star),0) from events_statements_summary_by_digest
                where schema_name=? and digest_text regexp '^(SELECT|INSERT|UPDATE|DELETE|WITH) '
                """,Long.class,SCHEMA);
    }
    private static String checksum(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }
    private HttpRequest operation(List<Integer> ids) throws Exception {
        var builder=ids.isEmpty()?request("/api/workspace?role="+URLEncoder.encode("管理员",StandardCharsets.UTF_8)):
                request("/api/academic/degree/check").header("Origin",origin).header("Content-Type","application/json")
                        .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(Map.of("students",ids))));
        return builder.header("Cookie",session).build();
    }

    private void measure(List<Integer> ids,int index) throws Exception {
        int size=ids.size();
        String scenario=size==0?"workspace":"preflight-"+size;
        long lastReview=lastId("degree_review","review_id"),lastNotice=lastId("user_notice","notice_id");
        var input=operation(ids);
        long before=statements();
        long t=System.nanoTime();
        var response=client.send(input,HttpResponse.BodyHandlers.ofByteArray());
        long elapsed=System.nanoTime()-t;
        long sql=statements()-before;
        assertEquals(200,response.statusCode());
        JsonNode body=json.readTree(response.body());
        byte[] useful;
        if (size==0) {
            assertEquals(8,body.at("/database/maximum").asInt());
            assertEquals(count("student"),body.at("/stats/students").asInt());
            assertTrue(body.path("conflicts").isArray() && body.path("issues").isArray());
            // Pool occupancy and operation timestamps change independently of the data.
            ((ObjectNode)body.path("database")).remove(List.of("idle","active","waiting","total"));
            body.path("activity").forEach(row->((ObjectNode)row).remove("occurredAt"));
            workspace=body;
            useful=json.writeValueAsBytes(body);
        } else {
            assertTrue(body.path("success").asBoolean());
            var reviews=db.queryForList("""
                    select sid,plan_id,term_id,eligible,risk_count,earned,average_point,evidence,state,created_by
                    from degree_review where review_id>? order by review_id
                    """,lastReview);
            assertEquals(ids,reviews.stream().map(x->((Number)x.get("sid")).intValue()).toList());
            var notices=db.queryForList("select user_id,title,destination from user_notice where notice_id>? order by notice_id",lastNotice);
            assertEquals(1,notices.size());
            useful=json.writeValueAsBytes(List.of(body,reviews,notices));
        }
        String hash=checksum(useful);
        assertEquals(checksums.computeIfAbsent(scenario,k->hash),hash);
        var row=new LinkedHashMap<String,Object>();
        row.put("scenario",scenario);
        row.put("sample",index);
        row.put("ms",Math.round(elapsed/1000d)/1000d);
        row.put("statements",sql);
        runs.add(row);
        save();
        System.out.println("LATENCY "+row);
    }

    private void browser(int repetitions) throws Exception {
        Path root=Files.isDirectory(Path.of("qa")) ? Path.of(".") : Path.of("..");
        Path result=Files.createTempFile(output.getParent(),"navigation-",".json");
        var builder=new ProcessBuilder(System.getenv().getOrDefault("QA_PYTHON","python"),"qa/workspace.py")
                .directory(root.toFile()).inheritIO();
        var env=builder.environment();
        for (String key:List.of("DB_PASSWORD","MYSQL_PWD","INITIAL_ADMIN_PASSWORD","GITHUB_TOKEN","GH_TOKEN",
                "SCHOOL_METRICS_TOKEN","PERF_DEMO_PASSWORD")) env.remove(key);
        env.put("NS_TEST_URL",origin);
        env.put("NS_TEST_SESSION",session.substring("JSESSIONID=".length()));
        env.put("NS_TEST_SAMPLES",Integer.toString(repetitions));
        env.put("NS_TEST_OUTPUT",result.toString());
        var counts=List.of("/stats/students","/stats/teachers","/stats/courses","/stats/classes",
                "/pendingReviews","/stats/unassigned").stream().map(k->workspace.at(k).asInt()).toList();
        env.put("NS_TEST_METRICS",json.writeValueAsString(Map.of("counts",counts,"issues",workspace.path("issues").size())));
        var process=builder.start();
        try {
            assertTrue("Browser timed out",process.waitFor(6,TimeUnit.MINUTES));
            assertEquals("Browser checks failed",0,process.exitValue());
            report.put("navigation",json.readTree(Files.readString(result)));
            save();
        } finally {
            if (process.isAlive()) process.destroyForcibly();
            Files.deleteIfExists(result);
        }
    }

    private record Result(long micros,HttpResponse<byte[]> response) {}

    // One authenticated client, simultaneous requests. Check the committed evidence, not just HTTP status.
    private void burst(String name,List<Integer> ids,int parallelism) throws Exception {
        long review=lastId("degree_review","review_id"),notice=lastId("user_notice","notice_id");
        var input=operation(ids);
        List<CompletableFuture<Result>> pending=new ArrayList<>();
        long start=System.nanoTime();
        for (int k=0;k<parallelism;k++) {
            pending.add(client.sendAsync(input,HttpResponse.BodyHandlers.ofByteArray())
                    .thenApply(response->new Result((System.nanoTime()-start)/1000,response)));
        }
        var results=pending.stream().map(CompletableFuture::join).toList();
        for (var result:results) {
            assertEquals(200,result.response().statusCode());
            var body=json.readTree(result.response().body());
            if (ids.isEmpty()) {
                for (String key:List.of("stats","issues","conflicts","pendingReviews","term")) {
                    assertEquals(key,workspace.get(key),body.get(key));
                }
            } else assertTrue(body.path("success").asBoolean());
        }
        var blocks=db.queryForList("""
                select sid,plan_id,term_id,eligible,risk_count,earned,average_point,evidence,state,created_by
                from degree_review where review_id>? order by review_id
                """,review);
        var notices=db.queryForList("select user_id,title,destination from user_notice where notice_id>? order by notice_id",notice);
        assertEquals(parallelism*ids.size(),blocks.size());
        assertEquals(ids.isEmpty()?0:parallelism,notices.size());
        for (int k=0;k<notices.size();k++) {
            var body=json.readTree(results.get(k).response().body());
            byte[] evidence=json.writeValueAsBytes(List.of(body,blocks.subList(k*ids.size(),(k+1)*ids.size()),List.of(notices.get(k))));
            assertEquals(checksums.get("preflight-"+ids.size()),checksum(evidence));
        }
        report.put(name,Map.of(
                "parallel",parallelism,"size",ids.size(),"reports",blocks.size(),"notices",notices.size(),
                "ms",results.stream().map(r->r.micros()/1000d).sorted().toList()));
        save();
    }
}
