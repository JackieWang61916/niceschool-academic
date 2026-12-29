package com.nsapi.niceschoolapi;

import com.nsapi.niceschoolapi.service.CourseEnrollmentService;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.IntFunction;

import static org.junit.Assert.*;
import com.nsapi.niceschoolapi.academic.SeatQueue;
import com.nsapi.niceschoolapi.academic.EnrollmentCommands;
import static org.awaitility.Awaitility.await;

/** Opt in on the empty integration schema only. Competing transactions must see committed fixtures. */
@RunWith(SpringRunner.class)
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:${MYSQL_IT_PORT:3306}/niceschool_academic_it?characterEncoding=UTF-8&serverTimezone=Asia/Shanghai",
        "spring.datasource.hikari.maximum-pool-size=8", "spring.datasource.hikari.minimum-idle=1",
        "school.bootstrap-admin=false", "school.seat-recovery=true"
})
public class MySqlSeatRaceIT {
    private static final int CLIENTS = 64;
    private static final int CAPACITY = 7;
    private static final int KEY = -9701;
    @Autowired private JdbcTemplate db;
    @Autowired private EnrollmentCommands commands;
    @Autowired private SeatQueue queue;
    @Autowired private CourseEnrollmentService enrollment;
    @Autowired private PlatformTransactionManager manager;

    @Test
    public void noOversellOrDoubleReleaseWhenClientsSubmitTogether() throws Exception {
        assertEquals("niceschool_academic_it",db.queryForObject("select database()",String.class));
        for (String table : List.of("sys_user","department","course","teacher","student","stu_course"))
            assertEquals("Use the empty IT schema",0,db.queryForObject("select count(*) from "+table,Integer.class).intValue());
        var transaction = new TransactionTemplate(manager);
        transaction.executeWithoutResult(status -> seed());
        try {
            var added = race(i -> enrollment.enroll("it-student-"+i,KEY,KEY));
            assertEquals(CAPACITY,Collections.frequency(added,"已选择"));
            assertEquals(CLIENTS-CAPACITY,Collections.frequency(added,"该课程已满或未开放"));
            verifyCounts(CAPACITY);
            int winner = added.indexOf("已选择");
            var dropped = race(i -> enrollment.dropOwnCourse("it-student-"+winner,KEY));
            assertEquals(1,Collections.frequency(dropped,"退课成功"));
            assertEquals(CLIENTS-1,Collections.frequency(dropped,"没有可退的选课记录"));
            verifyCounts(CAPACITY-1);
            var duplicates = race(i -> enrollment.enroll("it-student-"+winner,KEY,KEY));
            assertEquals(1,Collections.frequency(duplicates,"已选择"));
            assertEquals(CLIENTS-1,Collections.frequency(duplicates,"您已选择过该课程"));
            verifyCounts(CAPACITY);
        } finally {
            transaction.executeWithoutResult(status -> cleanup());
        }
    }

    @Test
    public void duplicateCommandsAndCompetingDropsPromoteOnlyOneWaiter() throws Exception {
        assertEquals("niceschool_academic_it",db.queryForObject("select database()",String.class));
        for (String table : List.of("sys_user","department","course","teacher","student","stu_course","seat_wait"))
            assertEquals(0,db.queryForObject("select count(*) from "+table,Integer.class).intValue());
        var transaction = new TransactionTemplate(manager);
        transaction.executeWithoutResult(status -> seed());
        try {
            var duplicate=race(i->commands.command("it-student-0",KEY,KEY,false,"same-key-1",1));
            assertEquals(CLIENTS,Collections.frequency(duplicate,"已选择"));
            verifyCounts(1);
            for (int i=1;i<CAPACITY;i++) assertEquals("已选择",enrollment.enroll("it-student-"+i,KEY,KEY));
            for (int i=CAPACITY;i<CAPACITY+3;i++) queue.join("it-student-"+i,new SeatQueue.Join(1,KEY,KEY));
            var drops=race(i->enrollment.dropOwnCourse("it-student-0",KEY));
            assertEquals(1,Collections.frequency(drops,"退课成功"));
            await().atMost(20,TimeUnit.SECONDS).untilAsserted(()->{
                verifyCounts(CAPACITY);
                assertEquals(List.of("PROMOTED","WAITING","WAITING"),
                        db.queryForList("select state from seat_wait where cid=? order by ticket",String.class,KEY));
            });
            assertEquals(1,db.queryForObject("select count(*) from enrollment_receipt where sid=?",Integer.class,KEY).intValue());
        } finally {
            transaction.executeWithoutResult(status -> cleanup());
        }
    }

    private void verifyCounts(int expected) {
        assertEquals(expected,db.queryForObject("select cselcount from course where cid=?",Integer.class,KEY).intValue());
        assertEquals(expected,db.queryForObject("select count(*) from stu_course where tcid=?",Integer.class,KEY).intValue());
        assertEquals(expected,db.queryForObject("select count(distinct sid) from stu_course where tcid=?",Integer.class,KEY).intValue());
    }

    private List<String> race(IntFunction<String> request) throws Exception {
        var pool = Executors.newFixedThreadPool(CLIENTS);
        var ready = new CountDownLatch(CLIENTS);
        var start = new CountDownLatch(1);
        List<Future<String>> responses = new ArrayList<>();
        try {
            for (int i=0;i<CLIENTS;i++) {
                int id=i;
                responses.add(pool.submit(() -> { ready.countDown(); start.await(); return request.apply(id); }));
            }
            assertTrue(ready.await(15,TimeUnit.SECONDS));
            start.countDown();
            List<String> replies = new ArrayList<>();
            for (var response : responses) replies.add(response.get(30,TimeUnit.SECONDS));
            return replies;
        } finally {
            start.countDown();
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(15,TimeUnit.SECONDS));
        }
    }

    private void seed() {
        db.update("insert into department(did,dname) values(?,'IT')",KEY);
        db.update("insert into major(mid,mname,did) values(?,'IT',?)",KEY,KEY);
        db.update("insert into grade(gid,gname,mid) values(?,'IT',?)",KEY,KEY);
        db.update("insert into classinfo(classid,classname,gid) values(?,'IT',?)",KEY,KEY);
        db.update("""
             insert into teacher(tid,tchid,tname,tgender,tbirthday,pid,tnation,tcardid,tphone,taddress,entertime)
             values(?,'it-teacher','IT','-','1990-01-01',1,'-','-','-','-','2010-01-01')
             """,KEY);
        db.update("""
             insert into course(cid,cname,ccredit,cperiod,cmaxcount,studytype,ctid,did)
             values(?,'IT',1,16,?,'选修',1,?)
             """,KEY,CAPACITY,KEY);
        db.update("insert into tch_course(tcid,tid,cid,wid,schid,gid,term_id) values(?,?,?,1,1,?,1)",KEY,KEY,KEY,KEY);
        db.update("insert into tch_class(tcsid,tid,classid,tcid) values(?,?,?,?)",KEY,KEY,KEY,KEY);
        for(int i=0;i<CLIENTS;i++) db.update("""
             insert into student(sid,stuid,sname,sgender,sbirthday,pid,snation,scardid,sphone,saddress,entertime,classid)
             values(?,?,'IT','-','2006-01-01',1,'-','-','-','-','2025-09-01',?)
             """,KEY-i,"it-student-"+i,KEY);
    }
    private void cleanup() {
        db.update("delete from seat_wait where cid=?",KEY);
        db.update("delete from enrollment_receipt where sid between ? and ?",KEY-CLIENTS+1,KEY);
        db.update("delete from stu_course where tcid=? and cid=?",KEY,KEY);
        db.update("delete from student where classid=? and sid between ? and ?",KEY,KEY-CLIENTS+1,KEY);
        db.update("delete from tch_class where tcsid=?",KEY);
        db.update("delete from tch_course where tcid=?",KEY);
        db.update("delete from teacher where tid=?",KEY);
        db.update("delete from course where cid=?",KEY);
        db.update("delete from classinfo where classid=?",KEY);
        db.update("delete from grade where gid=?",KEY);
        db.update("delete from major where mid=?",KEY);
        db.update("delete from department where did=?",KEY);
    }
}
