package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;
import java.util.List;
import static org.junit.Assert.*;

public class SolverIT extends AcademicFixture {
    @Autowired TimetableSolver engine;
    private TimetableSolver.Proposal solve(int first,int last,List<Integer> ids,List<TimetableSolver.Exclusion> blackouts) {
        var opts=new TimetableSolver.Options(1,ids,5,first,last,4,blackouts);
        return engine.preview(opts,plan.tasks(1),plan.rooms(),plan.busy(1));
    }
    @Test
    public void feasibleScheduleHasNoResourceClashesAndCannotBeReplayed() {
        publish(task(4,4,2,10,0,1),1,2,"B201");
        var result=solve(1,4,List.of(task(1,1,1,10,0,2),task(2,1,2,12,0,2),task(3,2,1,14,1,1)),
                List.of(new TimetableSolver.Exclusion(1,1,1,4)));
        assertTrue(result.issues().toString(),result.issues().isEmpty());
        assertEquals(3,result.placements().size());
        assertEquals(1,plan.busy(1).size());
        plan.place(result.placements());
        assertEquals(6,plan.busy(1).size());
        assertTrue(plan.busy(1).stream().noneMatch(b->b.day()==1 && b.tid()==1));
        assertThrows(WorkflowException.class,()->plan.place(result.placements()));
    }

    @Test
    public void explainsMissingRoomAndInconsistentWorkloadWithoutPartialPublication() {
        int missing=task(1,1,1,200,0,2);
        var impossible=solve(1,4,List.of(missing),List.of());
        assertTrue(impossible.issues().get(0).contains("200"));
        int a=task(2,1,1,15,0,1);
        int b=task(3,1,2,20,0,1);
        var overlap=solve(1,1,List.of(a,b),List.of(new TimetableSolver.Exclusion(1,2,1,1),
                new TimetableSolver.Exclusion(1,3,1,1),new TimetableSolver.Exclusion(1,4,1,1),
                new TimetableSolver.Exclusion(1,5,1,1)));
        assertEquals("INFEASIBLE",overlap.status());
        assertTrue(overlap.placements().isEmpty());
        assertEquals(0,plan.busy(1).size());
    }
}
