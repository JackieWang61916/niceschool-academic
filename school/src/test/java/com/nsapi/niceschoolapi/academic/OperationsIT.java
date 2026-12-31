package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;
import static org.junit.Assert.*;

public class OperationsIT extends AcademicFixture {
    @Autowired Operations operations;
    @Autowired SeatQueue queue;
    @Test public void identifiesUnmetDemandAndOffersVacantCapacityWithoutPublishing() {
        int section=publish(task(1,1,1,1,1,1),1,1,"A101");
        assertEquals(1,operations.free(1,1,1).size());
        assertEquals(2,operations.free(2,1,1).size());
        assertEquals("已选择",enrollment.enroll("S1",1,section));
        queue.join("S2",new SeatQueue.Join(1,1,section));
        queue.join("S3",new SeatQueue.Join(1,1,section));
        var row=operations.demand(1).get(0);
        assertEquals(1,row.seats());
        assertEquals(2,row.shortage());
        assertEquals(3,row.interested());
        var options=operations.suggest(1);
        assertEquals(1,options.size());
        assertEquals(2,options.get(0).request().capacity());
        assertTrue(options.get(0).period()>1);
        assertEquals(1,plan.tasks(1).size());
        assertNotNull(operations.board().get("phases"));
        assertEquals(9,operations.charts(1).size());
        plan.create(options.get(0).request());
        assertThrows(WorkflowException.class,()->operations.suggest(1));
    }
    @Test public void countsSharedSeatsOnceForMultipleTeachers() {
        db.update("insert into tch_course(tcid,tid,cid,wid,schid,gid) values(1,1,1,1,1,1),(2,2,1,1,2,1)");
        assertEquals(1,operations.demand(1).get(0).seats());
        assertEquals(0,operations.demand(1).get(0).shortage());
    }
}
