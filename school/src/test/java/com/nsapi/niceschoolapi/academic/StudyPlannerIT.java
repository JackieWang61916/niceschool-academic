package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;
import java.math.BigDecimal;
import java.util.List;
import static org.junit.Assert.*;

public class StudyPlannerIT extends AcademicFixture {
    @Autowired StudyPlanner planner;

    private PersonalPlanSolver.Preferences preferences(int credits,boolean mornings) {
        return new PersonalPlanSolver.Preferences(BigDecimal.valueOf(credits),6,mornings,false);
    }

    @Test public void combinationsRespectActualWeeksCreditsAndTimeRules() {
        int a=publish(task(1,1,1,4,1,1),1,1,"A101");
        int b=publish(task(2,2,1,4,2,1),1,1,"A101");
        var cart=new StudyPlanner.Cart(1,List.of(a,b));
        planner.save("S1",cart);
        assertEquals(List.of(a,b),planner.page("S1").get("cart"));
        assertEquals(List.of(),planner.page("S2").get("cart"));
        var plan=planner.preview("S1",new StudyPlanner.Request(cart,preferences(6,false)));
        var options=(List<?>)plan.get("plans");
        assertEquals(3,options.size());
        for (var item:options) assertEquals(2,((PersonalPlanSolver.Plan)item).choices().size());
        assertEquals(List.of(),planner.preview("S1",new StudyPlanner.Request(cart,preferences(6,true))).get("plans"));
        var limited=(List<?>)planner.preview("S1",new StudyPlanner.Request(cart,preferences(3,false))).get("plans");
        assertEquals(1,((PersonalPlanSolver.Plan)limited.get(0)).choices().size());
        assertEquals(0,db.queryForObject("select count(*) from stu_course",Integer.class).intValue());
        assertThrows(WorkflowException.class,()->planner.save("S2",new StudyPlanner.Cart(2,List.of(a))));
    }

    @Test public void fullSectionUsesOnlyApprovedAlternativeAndReplaysOnce() {
        int first=publish(task(1,1,1,1,0,1),1,2,"A101");
        int spare=publish(task(1,2,1,1,0,1),2,1,"B201");
        assertEquals("已选择",enrollment.enroll("S2",1,first));
        var submit=new StudyPlanner.Submit(1,"plan-10001",preferences(3,false),
                List.of(new StudyPlanner.Pick(1,first,List.of(spare))));
        String result=planner.submit("S1",submit);
        assertTrue(result.contains("#"+spare));
        assertEquals(result,planner.submit("S1",submit));
        assertEquals(1,db.queryForObject("select count(*) from stu_course where sid=1",Integer.class).intValue());
        assertThrows(WorkflowException.class,()->planner.submit("S1",new StudyPlanner.Submit(1,"plan-10001",
                preferences(6,false),submit.selections())));
    }
}
