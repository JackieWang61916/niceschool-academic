package com.nsapi.niceschoolapi.academic;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.code.kaptcha.impl.DefaultKaptcha;
import org.junit.AfterClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.junit4.SpringRunner;

import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.Assert.*;
import static org.mockito.Mockito.doReturn;

/** Opt-in, loopback only. All identities live in a newly generated schema owned by this process. */
@RunWith(SpringRunner.class)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "server.address=127.0.0.1","school.bootstrap-admin=false","school.seat-recovery=false",
        "spring.datasource.hikari.maximum-pool-size=12","spring.datasource.hikari.minimum-idle=2",
        "spring.datasource.hikari.connection-timeout=10000","server.tomcat.threads.max=160","school.metrics.slow-request-ms=2500"})
public class CampusHttpIT {
    private static final String SCHEMA="ns_http_"+UUID.randomUUID().toString().replace("-","");
    private static final String JDBC="jdbc:mysql://127.0.0.1:"+Integer.parseInt(System.getenv().getOrDefault("MYSQL_IT_PORT","3306"))+"/";
    private static final String TOKEN=UUID.randomUUID().toString();
    private static JdbcTemplate server;
    private static boolean created;
    @DynamicPropertySource
    public static void database(DynamicPropertyRegistry registry) {
        server=new JdbcTemplate(new DriverManagerDataSource(JDBC,System.getenv("DB_USERNAME"),System.getenv("DB_PASSWORD")));
        // Exercise MySQL 8's default database collation alongside the shipped general_ci legacy tables.
        server.execute("create database "+SCHEMA+" character set utf8mb4 collate utf8mb4_0900_ai_ci");
        created=true;
        registry.add("spring.datasource.url",()->JDBC+SCHEMA+"?characterEncoding=UTF-8&serverTimezone=Asia/Shanghai");
        registry.add("school.metrics.token",()->TOKEN);
    }

    @AfterClass
    public static void cleanup() {
        if (created && SCHEMA.matches("ns_http_[a-f0-9]{32}")) server.execute("drop database "+SCHEMA);
    }

    @LocalServerPort private int port;
    @Autowired private ApplicationContext context;
    @Autowired private JdbcTemplate db;
    @Autowired private ObjectMapper json;
    @MockitoSpyBean(name="captchaProducer") private DefaultKaptcha captcha;
    private final HttpClient client=HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(15)).build();
    private final String password=UUID.randomUUID().toString();
    private final String code=UUID.randomUUID().toString().substring(0,4);
    private final Path root=Files.isDirectory(Path.of("school/src")) ? Path.of("").toAbsolutePath() : Path.of("..").toAbsolutePath().normalize();
    private final Path output=root.resolve("school/target/acceptance");
    private String base;

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(base+path)).timeout(Duration.ofSeconds(45));
    }
    private HttpResponse<String> fetch(HttpRequest.Builder request) throws Exception {
        return client.send(request.build(),HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }
    private String session(HttpHeaders headers) {
        return headers.allValues("set-cookie").stream().flatMap(h->HttpCookie.parse(h).stream())
                .filter(c->c.getName().equals("JSESSIONID") && !c.hasExpired())
                .map(HttpCookie::getValue).reduce((a,b)->b).orElseThrow();
    }
    private String login(String user) throws Exception {
        var challenge=client.send(request("/getCaptcha").build(),HttpResponse.BodyHandlers.discarding());
        assertEquals(200,challenge.statusCode());
        var response=fetch(request("/admin/login").header("Origin",base)
                .header("Content-Type","application/x-www-form-urlencoded")
                .header("Cookie","JSESSIONID="+session(challenge.headers()))
                .POST(HttpRequest.BodyPublishers.ofString("username="+user+"&password="+password+"&code="+code)));
        assertEquals(200,response.statusCode());
        assertTrue("Synthetic test account was not accepted",json.readTree(response.body()).path("success").asBoolean());
        return session(response.headers());
    }

    private void run(List<String> command,Map<String,String> options,int minutes) throws Exception {
        var builder=new ProcessBuilder(command).directory(root.toFile()).redirectErrorStream(true);
        var env=builder.environment();
        for (String key:List.of("DB_PASSWORD","MYSQL_PWD","INITIAL_ADMIN_PASSWORD","GITHUB_TOKEN","GH_TOKEN","SCHOOL_METRICS_TOKEN"))
            env.remove(key);
        env.putAll(options);
        env.put("NS_TEST_URL",base);
        env.put("NS_TEST_OUTPUT",output.toString());
        var process=builder.start();
        var outputReader=CompletableFuture.runAsync(()->{
            try (var lines=process.inputReader(StandardCharsets.UTF_8)) {
                lines.lines().forEach(System.out::println);
            } catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
        });
        try {
            assertTrue("External test timed out",process.waitFor(minutes,TimeUnit.MINUTES));
            outputReader.get(15,TimeUnit.SECONDS);
            assertEquals("External test exited with an error",0,process.exitValue());
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }

    @Test
    public void validateLiveSystem() throws Exception {
        base="http://127.0.0.1:"+port;
        assertEquals(SCHEMA,db.queryForObject("select database()",String.class));
        int users=Integer.parseInt(System.getenv().getOrDefault("QA_VUS","0"));
        assertTrue("Choose 0 or 8 to 256 clients",users==0 || users>=8 && users<=256);
        int capacity=1+users/8;
        var campus=new SampleCampus(context);
        campus.install(password);
        doReturn(code).when(captcha).createText();
        Files.createDirectories(output);
        assertEquals(401,fetch(request("/internal/scrape")).statusCode());
        var scrape=fetch(request("/internal/scrape").header("Authorization","Bearer "+TOKEN));
        assertEquals(200,scrape.statusCode());
        assertTrue(scrape.body().contains("school_db_maximum 12"));
        String admin=login(SampleCampus.ADMIN);
        String student=login(SampleCampus.STUDENT);
        assertEquals(403,fetch(request("/internal/metrics").header("Cookie","JSESSIONID="+student)).statusCode());
        var who=fetch(request("/api/session").header("Cookie","JSESSIONID="+student));
        assertEquals(SampleCampus.STUDENT,json.readTree(who.body()).at("/account/loginName").asText());

        if ("1".equals(System.getenv("QA_BROWSER"))) {
            run(List.of(System.getenv().getOrDefault("QA_PYTHON","python"),"qa/browser.py"),
                    Map.of("NS_TEST_PASSWORD",password,"NS_TEST_CODE",code),12);
        }
        if (users==0) return;
        campus.loadStudents(password,users,capacity);
        var sessions=new ArrayList<String>();
        var workers=Executors.newFixedThreadPool(4);
        try {
            List<Future<String>> logged=new ArrayList<>();
            for(int user=1;user<=users;user++) {
                String name="load-"+user;
                logged.add(workers.submit(()->login(name)));
            }
            for(var item:logged) sessions.add(item.get(120,TimeUnit.SECONDS));
        } finally { workers.shutdownNow(); }
        assertEquals(users,new HashSet<>(sessions).size());
        var web=(org.springframework.boot.web.embedded.tomcat.TomcatWebServer)
                ((org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext)context).getWebServer();
        var protocol=(org.apache.coyote.AbstractProtocol<?>)web.getTomcat().getConnector().getProtocolHandler();
        System.out.printf("Ready: %d independent local user sessions, capacity %d, backlog %d, threads %d%n",
                users,capacity,protocol.getAcceptCount(),protocol.getMaxThreads());
        runK6("enroll",sessions,capacity,protocol);
        verify(capacity);
        List<String> winners=db.queryForList("select sid from stu_course where tcid=99 order by sid",Integer.class)
                .stream().map(sid->sessions.get(sid-1001)).toList();
        assertEquals(capacity,winners.size());
        runK6("drop",winners,capacity,protocol);
        verify(0);
        var response=fetch(request("/internal/metrics").header("Cookie","JSESSIONID="+admin));
        assertEquals(200,response.statusCode());
        var metrics=json.readTree(response.body());
        assertEquals(12,metrics.at("/datasource/maximum").asInt());
        Files.writeString(output.resolve("service-metrics.json"),json.writerWithDefaultPrettyPrinter().writeValueAsString(metrics));
        System.out.println("Seat invariants verified before and after concurrent drops");
    }

    private void runK6(String mode,List<String> sessions,int capacity,org.apache.coyote.AbstractProtocol<?> protocol)
            throws Exception {
        // Keep the load generator and JVM processor budgets explicit on a shared machine. VUs and
        // thresholds are unchanged. Override with QA_K6_PROCS to study cold-connection saturation.
        int processors=Integer.parseInt(System.getenv().getOrDefault("QA_K6_PROCS","4"));
        assertTrue(processors>0 && processors<=256);
        var sampler=Executors.newSingleThreadScheduledExecutor();
        var pool=(com.zaxxer.hikari.HikariDataSource)db.getDataSource();
        var peaks=new java.util.concurrent.atomic.AtomicLongArray(4);
        long baseline=protocol.getConnectionCount();
        try {
            sampler.scheduleAtFixedRate(()->{
                peaks.accumulateAndGet(0,protocol.getConnectionCount(),Math::max);
                if (protocol.getExecutor() instanceof org.apache.tomcat.util.threads.ThreadPoolExecutor worker) {
                    peaks.accumulateAndGet(1,worker.getActiveCount(),Math::max);
                }
                var mysql=pool.getHikariPoolMXBean();
                peaks.accumulateAndGet(2,mysql.getActiveConnections(),Math::max);
                peaks.accumulateAndGet(3,mysql.getThreadsAwaitingConnection(),Math::max);
            },0,10,TimeUnit.MILLISECONDS);
            run(List.of(System.getenv().getOrDefault("QA_K6","k6"),"run","--quiet","--no-usage-report","qa/enrollment.js"),
                    Map.of("NS_PHASE",mode,"NS_CAPACITY",Integer.toString(capacity),"NS_SESSIONS",json.writeValueAsString(sessions),
                           "GOMAXPROCS",Integer.toString(processors)),6);
        } finally {
            sampler.shutdownNow();
            var peak=Map.of("k6Processors",processors,"javaProcessors",Runtime.getRuntime().availableProcessors(),
                    "baselineConnections",baseline,"peakConnections",peaks.get(0),"peakWorkers",peaks.get(1),
                    "peakJdbcActive",peaks.get(2),"peakJdbcWaiting",peaks.get(3),"backlog",protocol.getAcceptCount(),
                    "sampleMs",10);
            Files.writeString(output.resolve("peaks-"+mode+".json"),json.writerWithDefaultPrettyPrinter().writeValueAsString(peak));
            System.out.println(mode+" observed peaks "+peak);
        }
    }

    private void verify(int quantity) {
        assertEquals(quantity,db.queryForObject("select count(*) from stu_course where tcid=99 and is_del=0",Integer.class).intValue());
        assertEquals(quantity,db.queryForObject("select count(distinct sid) from stu_course where cid=99 and is_del=0",Integer.class).intValue());
        assertEquals(quantity,db.queryForObject("select cselcount from course where cid=99",Integer.class).intValue());
    }
}
