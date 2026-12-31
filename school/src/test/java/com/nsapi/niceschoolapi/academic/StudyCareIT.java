package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import static org.junit.Assert.*;

public class StudyCareIT extends AcademicFixture {
    @Autowired StudyCare care;
    @Autowired CreditLedger ledger;
    @Autowired CurriculumService plans;
    @Autowired AcademicAffairs affairs;

    @Test public void whatIfUsesTheRealRepeatPolicyWithoutWritingScores() {
        int id=plans.create(new CurriculumService.Draft(1,"计划",BigDecimal.valueOf(3),BigDecimal.valueOf(12),
                BigDecimal.valueOf(60),List.of(new CurriculumService.Module("专业",BigDecimal.valueOf(3))),
                List.of(new CurriculumService.Unit(1,"专业",1,true,null,null))),"author");
        plans.decide(new CurriculumService.Decision(id,true),"registrar");
        int section=publish(task(1,1,1,5,0,1),1,1,"A101");
        enrollment.enroll("S1",1,section);
        db.update("""
                insert into stu_exam(sid,scid,normalexam,testexam,sumexam,stime,studynature)
                select sid,scid,45,45,45,1,0 from stu_course
                """);
        assertEquals(0,ledger.progress(1).earned().intValue());
        var trial=ledger.forecast(1,List.of(new CreditLedger.Estimate(1,BigDecimal.valueOf(80))));
        assertEquals(3,trial.earned().intValue());
        assertEquals(2.5,trial.average().gpa().doubleValue(),.01);
        assertEquals(0,ledger.progress(1).earned().intValue());
        assertEquals(1,((List<?>)care.personal("S1").get("next")).size());
        assertThrows(WorkflowException.class,()->ledger.forecast(1,List.of(new CreditLedger.Estimate(2,BigDecimal.valueOf(90)))));
    }
    @Test public void onlyAssignedStaffCanTrackAndClearWithAHistory() {
        assertEquals(0L,care.overview("T2",false,1,"","",null).get("count"));
        affairs.grant(new AcademicAffairs.Grant(1,2,"ADVISER",true));
        care.configure(new StudyCare.Threshold(1,1,BigDecimal.TEN));
        var rows=care.overview("T2",false,1,"S1","",1);
        assertEquals(1L,rows.get("count"));
        var row=(StudyCare.Row)((List<?>)rows.get("rows")).get(0);
        assertTrue(row.alerts().stream().anyMatch(s->s.contains("提醒线")));
        var note=new StudyCare.Note(1,0,"PLANNED","协助补修",LocalDate.now().plusDays(3));
        care.follow("T2",false,note);
        care.follow("admin",true,new StudyCare.Note(1,1,"FOLLOWING","已跟进",LocalDate.now().plusDays(5)));
        care.follow("T2",false,new StudyCare.Note(1,2,"CLOSED","已完成",null));
        assertEquals(3,care.history("T2",false,1).size());
        assertEquals(3,((List<?>)care.personal("S1").get("notes")).size());
        assertEquals(0,((List<?>)care.personal("S2").get("notes")).size());
        assertThrows(WorkflowException.class,()->care.follow("T2",false,note));
        assertThrows(WorkflowException.class,()->care.history("T1",false,1));
    }
}
