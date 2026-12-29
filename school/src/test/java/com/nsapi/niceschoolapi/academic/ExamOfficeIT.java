package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.Assert.*;

public class ExamOfficeIT extends AcademicFixture {
    @Autowired ExamOffice exams;
    @Autowired CreditLedger credits;

    private ExamOffice.Arrange exam(int section,String kind, LocalDateTime start) {
        return new ExamOffice.Arrange(1,section,kind,start,start.plusHours(2),List.of(),List.of());
    }

    @Test
    public void assignsHallsRejectsStudentOverlapAndRechecksRoster() {
        int a=publish(task(1,1,1,4,0,1),1,1,"A101");
        int b=publish(task(2,2,2,4,0,1),2,2,"B201");
        assertEquals("已选择",enrollment.enroll("S1",1,a));
        assertEquals("已选择",enrollment.enroll("S1",2,b));
        var time=LocalDateTime.of(2090,1,1,8,30);
        var request=exam(a,"REGULAR",time);
        var first=exams.preview(request);
        assertEquals("已选择",enrollment.enroll("S2",1,a));
        assertThrows(WorkflowException.class,()->exams.publish(new ExamOffice.Publish(request,first),"R"));
        int id=exams.publish(new ExamOffice.Publish(request,exams.preview(request)),"R");
        assertEquals(1,exams.tickets("S1").size());
        assertEquals(0,exams.tickets("S3").size());
        assertEquals(2,db.queryForObject("select count(distinct seat_no) from exam_seat where exam_id=?",Integer.class,id).intValue());
        assertNotNull(exams.office().get("sessions"));
        assertThrows(WorkflowException.class,()->exams.preview(exam(b,"REGULAR",time)));
        assertTrue(enrollment.enroll("S3",1,a).contains("考试"));
        assertEquals("没有可退的选课记录",enrollment.dropOwnCourse("S1",1));
        exams.defer(1,id,"R");
        assertEquals(1,exams.preview(exam(a,"DEFERRED",time.plusDays(6))).candidates());
        assertEquals(1,exams.preview(exam(b,"REGULAR",time)).candidates());
    }

    @Test
    public void makeupScoresStayPrivateUntilPublishedAndRecomputeCreditAndGpa() {
        int a=publish(task(1,1,1,4,0,1),1,1,"A101");
        enrollment.enroll("S1",1,a);
        db.update("""
            insert into stu_exam(sid,scid,normalexam,testexam,sumexam,stime,studynature)
            select sid,scid,40,40,40,1,0 from stu_course where sid=1
            """);
        var request=exam(a,"MAKEUP",LocalDateTime.of(2020,9,1,8,30));
        int id=exams.publish(new ExamOffice.Publish(request,exams.preview(request)),"R");
        var input=new ExamOffice.Score(id,1,1,BigDecimal.valueOf(80));
        assertThrows(WorkflowException.class,()->exams.submit("T2",input));
        exams.submit("T1",input);
        assertNull(exams.tickets("S1").get(0).get("score"));
        assertEquals(0,credits.progress(1).earned().intValue());
        assertNotNull(exams.teaching("T1").get("roster"));
        exams.review("R",new ExamOffice.Review(id,1,2,true,null));
        assertEquals(3,credits.progress(1).earned().intValue());
        assertEquals(new BigDecimal("2.50"),credits.progress(1).average().gpa());
        assertEquals(new BigDecimal("80.00"),credits.progress(1).average().weighted());
        assertEquals(2,db.queryForObject("select count(*) from exam_change",Integer.class).intValue());
    }
}
