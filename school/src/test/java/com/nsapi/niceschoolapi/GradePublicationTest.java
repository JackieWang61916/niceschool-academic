package com.nsapi.niceschoolapi;

import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import com.nsapi.niceschoolapi.service.GradePublication;
import com.nsapi.niceschoolapi.service.GradePublication.*;
import com.nsapi.niceschoolapi.service.GradeService;
import com.nsapi.niceschoolapi.service.GradeWorkbook;
import com.nsapi.niceschoolapi.service.TermService;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit4.SpringRunner;

import java.util.List;
import java.util.concurrent.*;
import static org.junit.Assert.*;

/** No outer test transaction: verify commit, rollback and competing decisions as seen by another request. */
@RunWith(SpringRunner.class)
@ActiveProfiles("test")
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:publication;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.sql.init.schema-locations=classpath:business-access-fixture.sql"
})
public class GradePublicationTest {
    @Autowired private GradePublication publication;
    @Autowired private GradeService grades;
    @Autowired private TermService terms;
    @Autowired private GradeWorkbook book;
    @Autowired private JdbcTemplate db;

    @Before
    public void before() {
        db.update("delete from grade_correction");
        db.update("delete from grade_history");
        db.update("delete from user_notice");
        db.update("delete from grade_draft");
        db.update("update academic_term set starts_on=null,ends_on=null,grading_open=1");
        db.update("update stu_exam set publication='SUBMITTED',grade_version=1,review_note=null,sumexam=80");
    }

    private Decision decision(int version,boolean pass) {
        return new Decision(List.of(new Target(60,version)),pass,pass ? "" : "请核对平时成绩");
    }
    private int count(String table) { return db.queryForObject("select count(*) from " + table,Integer.class); }
    private String status() { return db.queryForObject("select publication from stu_exam where seid=60",String.class); }

    @Test
    public void staleSecondRowRollsBackPublicationNoticesAndHistoryForTheFirst() {
        var mixed = new Decision(List.of(new Target(60,1),new Target(61,9)),true,null);
        assertThrows(WorkflowException.class,() -> publication.review("admin",mixed));
        assertEquals("SUBMITTED",status());
        assertEquals(0,count("grade_history"));
        assertEquals(0,count("user_notice"));
        assertTrue(grades.selGrade("S001",1).isEmpty());
    }

    @Test
    public void returnedGradesMustBeResubmittedAndPublishedBeforeCorrections() {
        assertThrows(WorkflowException.class,() -> publication.review("admin",
                new Decision(List.of(new Target(60,1)),false," ")));
        publication.review("admin",decision(1,false));
        assertEquals("RETURNED",status());
        Revision retry = new Revision(60,2,1,"79","91",50,null);
        assertThrows(WorkflowException.class,() -> publication.revise("T002",retry));
        publication.revise("T001",retry);
        assertEquals("SUBMITTED",status());
        assertTrue(grades.selGrade("S001",1).isEmpty());
        publication.review("admin",decision(3,true));
        assertEquals("PUBLISHED",status());
        assertThrows(WorkflowException.class,() -> publication.revise("T001",new Revision(60,4,1,"82","92",50," ")));
        publication.revise("T001",new Revision(60,4,1,"82","92",50,"录入核对"));
        publication.review("admin",decision(5,false));
        assertEquals("PUBLISHED",status());
        assertEquals(85,((Number)grades.selGrade("S001",1).get(0).get("sumexam")).intValue());
        assertEquals(0,count("grade_correction"));
        assertEquals(5,count("grade_history"));
    }

    @Test
    public void onlyOneConcurrentReviewerCanPublishAVersion() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        Callable<Boolean> task = () -> {
            start.await();
            try { publication.review("admin",decision(1,true)); return true; }
            catch (WorkflowException rejected) { return false; }
        };
        try {
            Future<Boolean> first = pool.submit(task);
            Future<Boolean> second = pool.submit(task);
            start.countDown();
            assertNotEquals(first.get(10, TimeUnit.SECONDS),second.get(10,TimeUnit.SECONDS));
            assertEquals(1,count("grade_history"));
        } finally { pool.shutdownNow(); }
    }

    @Test
    public void gradeDraftRequiresMatchingSectionTermAndOpenDates() {
        var draft = new GradeWorkbook.Entry(50,40,"82.25","91",30,0);
        assertThrows(WorkflowException.class, () -> book.write("T002",1,2,draft,false));
        assertThrows(WorkflowException.class, () -> book.write("T001",2,2,draft,false));
        db.update("update academic_term set ends_on='2001-03-01'");
        assertFalse(terms.current().grading());
        assertFalse(terms.current().survey());
        assertFalse(terms.current().enrollment());
        assertThrows(WorkflowException.class, () -> book.write("T001",1,2,draft,false));
        assertEquals(0,count("grade_draft"));
    }
}
