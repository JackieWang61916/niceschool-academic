package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import com.nsapi.niceschoolapi.service.GradeService;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import static org.junit.Assert.*;

@RunWith(SpringRunner.class)
@ActiveProfiles("test")
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:curriculum;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.sql.init.schema-locations=classpath:business-access-fixture.sql"
})
@Transactional
public class CurriculumTest {
    @Autowired private CurriculumService plans;
    @Autowired private CreditLedger ledger;
    @Autowired private GradeService grades;
    @Autowired private JdbcTemplate db;

    private static BigDecimal n(int value) { return BigDecimal.valueOf(value); }
    private CurriculumService.Draft draft(int semester) {
        return new CurriculumService.Draft(1,"方案",n(4),n(20),n(60),
                List.of(new CurriculumService.Module("基础",n(4))),
                List.of(new CurriculumService.Unit(30,"基础",1,true,null,null),
                        new CurriculumService.Unit(31,"基础",semester,true,30,32)));
    }
    @Test
    public void failureRetakeAndCatalogEditsDoNotInflateCredits() {
        db.update("update course_version set credit=3 where cid=30");
        db.update("update stu_exam set sumexam=55 where seid=60");
        assertEquals(0, grades.selCcredit("S001").intValue());
        db.update("insert into academic_term(term_id,name) values(2,'retake')");
        db.update("insert into stu_course(scid,sid,cid,is_del,term_id) values(110,10,30,0,2)");
        db.update("""
                insert into stu_exam(sid,scid,sumexam,stime,studynature,is_del,publication)
                values(10,110,85,2,0,0,'SUBMITTED')
                """);
        assertEquals(0,grades.selCcredit("S001").intValue());
        db.update("update stu_exam set publication='PUBLISHED' where scid=110");
        db.update("update course set edition=2,ccredit=4 where cid=30");
        assertEquals(3,grades.selCcredit("S001").intValue());
        db.update("update stu_exam set sumexam=95 where seid=60");
        assertEquals(3,grades.selCcredit("S001").intValue());
        assertFalse(ledger.progress(10).eligible());
    }

    @Test
    public void releasesArePinnedAndSubstitutionsAreConsumedOnce() {
        assertThrows(WorkflowException.class,()->plans.create(draft(1),"author"));
        int v1=plans.create(draft(2),"author");
        plans.decide(new CurriculumService.Decision(v1,true),"registrar");
        assertEquals(2,ledger.progress(10).earned().intValue());
        assertFalse(ledger.progress(10).eligible());
        int v2=plans.create(draft(3),"author");
        plans.decide(new CurriculumService.Decision(v2,true),"registrar");
        assertEquals(v1,plans.assigned(10).id());
        plans.bind(new CurriculumService.Binding(v2,"S001","变更培养方案"),"registrar");
        assertEquals(v2,plans.assigned(10).id());
        db.update("insert into credit_recognition(sid,cid,credits,reason,reviewer) values(10,32,2,'test','R')");
        assertTrue(ledger.progress(10).eligible());
        assertTrue(ledger.completed(10).contains(31));
        db.update("insert into credit_recognition(sid,cid,credits,reason,reviewer) values(10,31,2,'test','R')");
        assertEquals(4,ledger.progress(10).earned().intValue());
        assertEquals(2,ledger.progress(11).earned().intValue());
    }
}
