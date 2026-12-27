package com.nsapi.niceschoolapi;

import com.nsapi.niceschoolapi.service.AppraiseService;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit4.SpringRunner;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

@RunWith(SpringRunner.class)
@SpringBootTest(classes = NiceschoolapiApplication.class, properties =
        "spring.datasource.url=jdbc:h2:mem:appraisal;MODE=MySQL;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
public class AppraiseServiceTest {
    @Autowired private AppraiseService service;
    @Autowired private JdbcTemplate db;

    @Before
    public void setUpSchool() {
        db.execute("DROP ALL OBJECTS");
        db.execute("create table student(sid int primary key, stuid varchar(20), classid int, is_del int, stustate int)");
        db.execute("create table teacher(tid int primary key, tchid varchar(20), tname varchar(20), is_del int, tchstate int)");
        db.execute("create table course(cid int primary key, cname varchar(20), is_del int)");
        db.execute("create table tch_course(tcid int primary key, cid int, tid int, is_del int)");
        db.execute("create table tch_class(tid int, classid int, tcid int, is_del int)");
        db.execute("create table stu_course(sid int, cid int, is_del int)");
        db.execute("create table evaluate_list(elid int)");
        db.execute("create table evaluate_record(stuid varchar(20), tchid varchar(20), erexam int, is_del int)");
        db.execute("create table tch_exam(tid int, exam int, pcount int, tetime date, semester int, is_del int)");
        db.update("insert into student values(1,'S1',50,0,0),(2,'S2',51,0,0),(3,'S3',50,0,0)");
        db.update("insert into teacher values(7,'T7','Teacher',0,0)");
        db.update("insert into course values(8,'Math',0)");
        db.update("insert into tch_course values(9,8,7,0)");
        db.update("insert into tch_class values(7,50,9,0)");
        db.update("insert into stu_course values(1,8,0),(2,8,0),(3,8,0)");
        db.execute("create table academic_term(term_id int primary key,is_current int,name varchar(70),starts_on date,ends_on date,"
                + "enrollment_open int default 1,grading_open int default 1,survey_open int default 1)");
        db.update("insert into academic_term(term_id,is_current) values(1,1)");
        db.execute("alter table stu_course add term_id int default 1");
        db.execute("alter table stu_course add tcid int");
        db.execute("alter table tch_course add term_id int default 1");
        db.update("update stu_course set tcid=9 where sid in (1,3)");
        db.update("insert into evaluate_list values(1),(2)");
        db.update("insert into tch_exam values(7,30,3,'2000-01-01',1,0)");
        db.execute("alter table tch_exam add term_id int default 1");
        db.execute("alter table evaluate_record add term_id int default 1");
    }

    @Test
    public void studentsEvaluateAnAssignedTeacherOnceAndOnlyInTheCurrentTotal() {
        assertEquals(1, service.findAllTch("S1").size());
        assertTrue(service.findAllTch("S2").isEmpty());
        assertFalse(service.submit("S2", "T7", 12));
        assertFalse(service.submit("S1", "T7", 22));
        assertFalse(service.submit("S1", "T7", 2));
        assertFalse(service.submit("S1", "T7", 9));
        assertTrue(service.submit("S1", "T7", 12));
        assertFalse(service.submit("S1", "T7", 12));
        assertTrue(service.submit("S3", "T7", 14));
        assertEquals(2, db.queryForObject("select count(*) from evaluate_record", Integer.class).intValue());
        assertEquals(26, db.queryForObject("select exam from tch_exam where pcount=2", Integer.class).intValue());
        assertEquals(30, db.queryForObject("select exam from tch_exam where pcount=3", Integer.class).intValue());
    }

    @Test
    public void nextTermReopensEvaluationWithoutTouchingEarlierRecords() {
        assertTrue(service.submit("S1","T7",12));
        db.update("update academic_term set is_current=null");
        db.update("insert into academic_term(term_id,is_current,survey_open) values (2,1,0)");
        db.update("update stu_course set term_id=2");
        db.update("update tch_course set term_id=2");
        assertFalse(service.alreadyEvaluated("S1","T7"));
        assertFalse(service.submit("S1","T7",16));
        db.update("update academic_term set survey_open=1");
        assertTrue(service.submit("S1","T7",16));
        assertFalse(service.submit("S1","T7",16));
        assertEquals(12,db.queryForObject("select erexam from evaluate_record where term_id=1",Integer.class).intValue());
        assertEquals(16,db.queryForObject("select exam from tch_exam where term_id=2",Integer.class).intValue());
    }

    @Test
    public void recordRollsBackIfScoreCannotBeSaved() {
        db.execute("alter table tch_exam add constraint test_write_failure check (pcount > 1)");
        try {
            service.submit("S1", "T7", 10);
            fail("Expected the database constraint to reject the score");
        } catch (org.springframework.dao.DataIntegrityViolationException expected) {
            assertEquals(0, db.queryForObject("select count(*) from evaluate_record", Integer.class).intValue());
        }
    }

    @Test
    public void duplicateCurrentTotalsRollBackTheSecondEvaluation() {
        assertTrue(service.submit("S1", "T7", 10));
        db.update("insert into tch_exam select * from tch_exam where pcount = 1");
        try {
            service.submit("S3", "T7", 14);
            fail("Expected duplicate totals to be rejected");
        } catch (IllegalStateException expected) {
            assertEquals(1, db.queryForObject("select count(*) from evaluate_record", Integer.class).intValue());
            assertEquals(2, db.queryForObject("select count(*) from tch_exam where exam=10 and pcount=1",
                    Integer.class).intValue());
        }
    }

    @Test
    public void simultaneousRequestsFromOneStudentRecordOnlyOneScore() throws Exception {
        ExecutorService workers = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        java.util.concurrent.Callable<Boolean> submit = () -> {
            ready.countDown();
            start.await();
            return service.submit("S1", "T7", 12);
        };
        try {
            Future<Boolean> first = workers.submit(submit);
            Future<Boolean> second = workers.submit(submit);
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            assertNotEquals(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
            assertEquals(1, db.queryForObject("select count(*) from evaluate_record", Integer.class).intValue());
            assertEquals(12, db.queryForObject("select exam from tch_exam where pcount=1", Integer.class).intValue());
        } finally {
            start.countDown();
            workers.shutdownNow();
        }
    }
}
