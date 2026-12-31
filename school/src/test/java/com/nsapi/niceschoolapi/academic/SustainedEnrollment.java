package com.nsapi.niceschoolapi.academic;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.IntStream;

import static org.junit.Assert.*;

/** Additional workload on the isolated CampusHttpIT schema, after all burst seats have been released. */
final class SustainedEnrollment {
    @FunctionalInterface
    interface Runner { void run(List<String> command,Map<String,String> env,int minutes) throws Exception; }

    private final JdbcTemplate db,server;
    private final ObjectMapper json;
    private final Path output;
    private final Runner runner;
    private final String schema;
    private final List<Map<String,Object>> results=new ArrayList<>();

    SustainedEnrollment(JdbcTemplate db,JdbcTemplate server,ObjectMapper json,Path output,Runner runner,String schema) {
        this.db=db;
        this.server=server;
        this.json=json;
        this.output=output;
        this.runner=runner;
        this.schema=schema;
    }

    static int seconds(String variable) {
        int seconds=Integer.parseInt(System.getenv().getOrDefault(variable,"0"));
        if (seconds!=0 && (seconds<10 || seconds>3600))
            throw new IllegalArgumentException(variable+" must be zero or 10 to 3600 seconds");
        return seconds;
    }

    void exercise(SampleCampus campus,List<String> sessions,int capacity,int soak,int control) throws Exception {
        assertTrue(schema.matches("ns_http_[a-f0-9]{32}"));
        assertEquals(schema,db.queryForObject("select database()",String.class));
        Files.deleteIfExists(output.resolve("sustained.json"));
        if (soak>0) phase("soak",sessions,99,1,capacity,soak);
        if (control>0) {
            // Equal work per iteration: all students can enroll, regardless of the number of course rows.
            var group=sessions.subList(0,Math.min(64,sessions.size()));
            campus.controlCourses(group.size());
            phase("hot1",group,100,1,group.size(),control);
            phase("spread1",group,100,8,group.size(),control);
            phase("spread2",group,100,8,group.size(),control);
            phase("hot2",group,100,1,group.size(),control);
        }
        // Publish one complete set only after all requested phases and database postconditions pass.
        write("sustained",Map.of("java",System.getProperty("java.version"),"maxHeap",Runtime.getRuntime().maxMemory(),
                "mysql",db.queryForObject("select version()",String.class),
                "bufferPool",db.queryForObject("select @@innodb_buffer_pool_size",Long.class),"phases",results));
    }

    private long notices() {
        return db.queryForObject("select count(*) from user_notice",Long.class);
    }

    private void phase(String name,List<String> sessions,int first,int courses,int seats,int seconds) throws Exception {
        int processors=Integer.parseInt(System.getenv().getOrDefault("QA_K6_PROCS","4"));
        var args=Map.of("GOMAXPROCS",Integer.toString(processors),"NS_PHASE",name,
                "NS_SECONDS",Integer.toString(seconds),"NS_CAPACITY",Integer.toString(seats),
                "NS_SESSIONS",json.writeValueAsString(sessions),
                "NS_COURSES",json.writeValueAsString(IntStream.range(first,first+courses).toArray()));
        var command=List.of(System.getenv().getOrDefault("QA_K6","k6"),"run","--quiet","--no-usage-report",
                "qa/sustained-enrollment.js");
        var clientFile=output.resolve(name+"-client.json");
        Files.deleteIfExists(clientFile);
        long prior=notices();
        System.out.printf("Starting %s: %d students, %d course(s), %ds%n",name,sessions.size(),courses,seconds);
        Map<String,Object> observed;
        try (var connection=server.getDataSource().getConnection()) {
            var monitor=new EnrollmentMonitor(connection,(HikariDataSource)db.getDataSource(),schema,first,courses,seats);
            observed=monitor.measure(()->runner.run(command,args,(seconds+59)/60+4));
        }
        JsonNode client=json.readTree(Files.readString(clientFile));
        assertEquals(name,client.get("phase").asText());
        assertEquals(sessions.size(),client.get("users").asInt());
        assertEquals(seconds,client.get("seconds").asInt());
        assertTrue(client.get("elapsedMs").asDouble()>=seconds*1000L);
        long enrolled=client.get("enrolled").asLong();
        long full=client.get("full").asLong();
        long attempts=client.get("iterations").asLong();
        long requests=client.get("requests").asLong();
        assertTrue(enrolled>0);
        assertEquals(attempts,enrolled+full);
        assertEquals(enrolled,client.get("released").asLong());
        if (!"soak".equals(name)) assertEquals(0,full);
        assertEquals(4*attempts+3*enrolled,requests);
        assertEquals(requests,client.get("checks").get("passes").asLong());
        assertEquals(0,client.get("checks").get("fails").asLong());
        assertEquals(0,client.get("failureRate").asDouble(),0);
        assertEquals((seconds+59)/60,client.get("minutes").size());
        long counted=client.get("drainRequests").asLong();
        for (var window:client.get("minutes")) {
            assertTrue("Empty observation window",window.get("count").asLong()>0);
            counted+=window.get("count").asLong();
        }
        assertEquals(requests,counted);
        assertEquals(0,observed.get("invalidSeatSamples"));
        assertTrue((int)observed.get("samples")>=seconds);
        var counters=(Map<?,?>)observed.get("innodb");
        assertEquals(0L,counters.get("lock_deadlocks"));
        assertEquals(0L,counters.get("lock_timeouts"));

        // Every original command creates one receipt, every success one student notice. Retries create neither.
        String prefix="run-"+name+"-%";
        var receipts=db.queryForMap("""
                select count(*) total,count(distinct sid) participants,
                    count(case when outcome='已选择' then 1 end) wins,
                    count(case when outcome='该课程已满或未开放' then 1 end) refused,
                    count(case when outcome='退课成功' then 1 end) drops
                from enrollment_receipt where term_id=1 and nonce like ?
                """,prefix);
        assertEquals(attempts+enrolled,receipts.get("total"));
        assertEquals((long)sessions.size(),receipts.get("participants"));
        assertEquals(enrolled,receipts.get("wins"));
        assertEquals(full,receipts.get("refused"));
        assertEquals(enrolled,receipts.get("drops"));
        assertEquals(0L,db.queryForObject("""
                select count(*) from enrollment_receipt e left join enrollment_receipt d
                  on d.sid=e.sid and d.term_id=e.term_id and d.nonce=concat(left(e.nonce,length(e.nonce)-1),'d')
                where e.term_id=1 and e.nonce like ? and e.outcome='已选择'
                  and (d.sid is null or d.outcome<>'退课成功'
                    or d.fingerprint<>concat('drop/',substring_index(substring_index(e.fingerprint,'/',2),'/',-1),'/null'))
                """,Long.class,prefix).longValue());
        long added=notices()-prior;
        assertEquals(2*enrolled,added);
        long remaining=db.queryForObject("""
                select count(*) from stu_course where sid>=1001 and term_id=1 and is_del=0
                """,Long.class);
        assertEquals(0,remaining);
        assertEquals(courses,db.queryForObject("""
                select count(*) from course where cid between ? and ? and cselcount=0
                """,Integer.class,first,first+courses-1).intValue());
        var verified=Map.of("receipts",receipts,"newNotices",added,"remaining",remaining,
                "javaProcessors",Runtime.getRuntime().availableProcessors(),"k6Processors",processors);
        results.add(Map.of("client",client,"server",observed,"verified",verified));
        System.out.printf("Verified %s: %d requests, %d successful pairs, %d full, %s%n",
                name,requests,enrolled,full,counters);
    }

    private void write(String name,Object value) throws Exception {
        Files.writeString(output.resolve(name+".json"),json.writerWithDefaultPrettyPrinter().writeValueAsString(value));
    }
}
