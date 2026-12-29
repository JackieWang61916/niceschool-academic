package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import com.nsapi.niceschoolapi.entity.SelectCourseVo;
import com.nsapi.niceschoolapi.service.SelectCourseService;
import com.nsapi.niceschoolapi.service.TimetableService;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.junit.Assert.*;

public class TeachingPlanIT extends AcademicFixture {
    @Autowired TimetableService timetable;
    @Autowired SelectCourseService catalog;

    @Test
    public void weeksSpansAndIndependentSeatLimits() {
        int odd=publish(task(1,1,1,1,1,2),1,1,"A101");
        int even=publish(task(1,1,1,2,2,2),1,1,"A101");
        assertEquals("已选择",enrollment.enroll("S1",1,odd));
        assertEquals("该课程已满或未开放",enrollment.enroll("S2",1,odd));
        assertEquals("已选择",enrollment.enroll("S2",1,even));
        assertEquals("已选择",enrollment.enroll("S3",1,even));
        assertEquals("目标课程已满或未开放",enrollment.transfer(1,1,1,even));
        assertEquals(2,timetable.forStudent(1,"S1").size());
        assertEquals(4,timetable.forTeacher(1,"T1").size());
        int other=publish(task(2,2,2,3,1,1),1,2,"B201");
        assertEquals("与已选课程上课时间冲突",enrollment.enroll("S1",2,other));
        assertEquals("已选择",enrollment.enroll("S2",2,other));
        SelectCourseVo filter=new SelectCourseVo();
        filter.setStuid("S1");
        var rows=catalog.sel(filter);
        assertEquals(3,rows.size());
        assertTrue(rows.stream().anyMatch(r->r.getCid()==2 && r.getConflict()!=null));
        assertTrue(rows.stream().anyMatch(r->r.getTcid()==even && r.getCselcount()==2 && r.getCmaxcount()==2));
    }

    @Test
    public void multipleMeetingsValidateTheEntirePeriodAndRoom() {
        int multi=plan.create(new TeachingPlan.Request(1,1,1,1,10,true,1,12,1,2,2,"普通教室",null));
        plan.place(List.of(new TeachingPlan.Placement(multi,1,List.of(
                new TeachingPlan.Meeting(1,2,"A101"),new TeachingPlan.Meeting(3,5,"B201")))));
        assertEquals(4,plan.busy(1).size());
        int colliding=task(2,2,2,10,0,1);
        assertThrows(WorkflowException.class,()->publish(colliding,3,6,"B201"));
        assertFalse(TeachingPlan.intersects(1,4,1,4,8,0));
        assertTrue(TeachingPlan.intersects(1,4,2,4,8,0));
    }
}
