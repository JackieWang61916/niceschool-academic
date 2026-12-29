package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.Assert.*;

public class DegreeIT extends AcademicFixture {
    @Autowired DegreeService degrees;
    @Autowired CurriculumService curricula;
    @Autowired Insights insights;

    private void release() {
        int id=curricula.create(new CurriculumService.Draft(1,"软件",new BigDecimal("3"),new BigDecimal("20"),
                new BigDecimal("60"),List.of(new CurriculumService.Module("必修",new BigDecimal("3"))),
                List.of(new CurriculumService.Unit(1,"必修",1,true,null,null)),4,"BEST",new BigDecimal("2")),"A");
        curricula.decide(new CurriculumService.Decision(id,true),"R");
        int sec=publish(task(1,1,1,15,0,2),1,1,"A101");
        for(int i=1;i<=3;i++) assertEquals("已选择",enrollment.enroll("S"+i,1,sec));
        db.update("""
                insert into stu_exam(sid,scid,normalexam,testexam,sumexam,stime,studynature)
                select sid,scid,80,80,case sid when 1 then 80 when 2 then 50 else 61 end,1,0
                from stu_course where cid=1
                """);
    }
    private DegreeService.Decision action(int id,int version,String outcome) {
        return new DegreeService.Decision(List.of(new DegreeService.Pick(id,version)),outcome,"核对无误");
    }
    @Test
    public void publishedCorrectionsInvalidateOldEvidenceAndArchivedReportsStayFixed() {
        release();
        assertEquals(1,degrees.preflight(new DegreeService.Batch(List.of(1,2,3)),"A"));
        int id=degrees.file(1).latest().id();
        assertFalse(degrees.inspect(2).alerts().isEmpty());
        assertTrue(degrees.inspect(3).blockers().stream().anyMatch(s->s.contains("绩点")));
        assertEquals(4L,degrees.roster(1,null,"").get("count"));
        db.update("update stu_exam set sumexam=90,grade_version=2 where sid=1");
        assertThrows(WorkflowException.class,()->degrees.decide(action(id,1,"APPROVED"),"R"));
        assertEquals(1,degrees.preflight(new DegreeService.Batch(List.of(1)),"A"));
        int current=degrees.file(1).latest().id();
        assertThrows(WorkflowException.class,()->degrees.decide(action(id,1,"APPROVED"),"R"));
        degrees.decide(action(current,1,"APPROVED"),"R");
        degrees.decide(action(current,2,"ARCHIVED"),"R");
        assertEquals(3,db.queryForObject("select stustate from student where sid=1",Integer.class).intValue());
        assertEquals(2,degrees.history(1).size());
        db.update("update student set sname='Changed' where sid=1");
        assertEquals("学生1",degrees.file(1).report().student().name());
        assertEquals("ARCHIVED",degrees.file(1).latest().state());
        assertThrows(WorkflowException.class,()->degrees.preflight(new DegreeService.Batch(List.of(1)),"A"));
    }

    @Test
    public void roleStatisticsDoNotLeakOtherClasses() {
        release();
        var all=insights.charts("admin","registrar");
        assertTrue(all.size()>=8);
        assertTrue(insights.charts("teacher","T2").stream().allMatch(s->s.values().isEmpty()));
        assertEquals(63.67,insights.charts("teacher","T1").get(0).values().get(0).value().doubleValue(),0.001);
        assertEquals(50,insights.charts("student","S2").get(0).values().get(0).value().intValue());
    }
}
