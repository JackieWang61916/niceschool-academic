package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;

import static org.junit.Assert.*;

public class AttendanceIT extends AcademicFixture {
    @Autowired Attendance attendance;

    @Test public void checksRosterTeacherWeekAndTokenThenCountsAttendanceOnce() {
        int id=publish(task(1,1,1,4,1,1),1,1,"A101");
        enrollment.enroll("S1",1,id); enrollment.enroll("S2",1,id);
        int session=attendance.start("T1",new Attendance.Start(1,id,3,1,1,10));
        assertEquals(1,attendance.mine("S1").size());
        var token=attendance.code("T1",session);
        assertEquals(token,attendance.code("T1",session));
        attendance.sign("S1",new Attendance.Sign(session,token.code()));
        attendance.sign("S1",new Attendance.Sign(session,token.code()));
        assertEquals(1,db.queryForObject("select count(*) from attendance_event",Integer.class).intValue());
        assertEquals(2,attendance.roster("T1",session).size());
        assertNotNull(attendance.teaching("T1").get("sessions"));
        db.update("update attendance_session set code_end_ms=0");
        assertThrows(WorkflowException.class,()->attendance.sign("S2",new Attendance.Sign(session,token.code())));
        assertThrows(WorkflowException.class,()->attendance.roster("T2",session));
        assertThrows(WorkflowException.class,()->attendance.sign("S3",new Attendance.Sign(session,token.code())));
        assertThrows(WorkflowException.class,()->attendance.start("T1",new Attendance.Start(1,id,4,1,1,10)));
    }

    @Test public void leaveReviewAndCorrectionAffectOnlyClosedSessionsAndNeverPublishGrades() {
        int id=publish(task(1,1,1,4,0,1),2,2,"A101");
        enrollment.enroll("S1",1,id);
        int session=attendance.start("T1",new Attendance.Start(1,id,2,2,2,10));
        attendance.leave("S1",new Attendance.Leave(session,1,"请假"));
        assertTrue(attendance.scores("T1",id).isEmpty());
        attendance.finish("T1",session);
        assertNull(attendance.scores("T1",id).get(0).get("score"));
        attendance.review("T1",new Attendance.Review(session,1,2,"EXCUSED","同意"));
        int second=attendance.start("T1",new Attendance.Start(1,id,3,2,2,10));
        attendance.finish("T1",second);
        attendance.review("T1",new Attendance.Review(second,1,1,"MANUAL","已核实到课"));
        var result=attendance.scores("T1",id).get(0);
        assertEquals(100,((BigDecimal)result.get("score")).intValueExact());
        assertEquals(1,((Number)result.get("excused")).intValue());
        assertEquals(0,db.queryForObject("select count(*) from stu_exam",Integer.class).intValue());
        assertThrows(WorkflowException.class,()->attendance.review("T1",new Attendance.Review(second,1,1,"ABSENT","旧版本")));
        assertThrows(WorkflowException.class,()->attendance.code("T1",session));
    }
}
