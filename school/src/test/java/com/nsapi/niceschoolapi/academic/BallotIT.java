package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;
import java.time.*;
import java.util.List;
import static org.junit.Assert.*;
import static com.nsapi.niceschoolapi.academic.BallotService.*;

public class BallotIT extends AcademicFixture {
    @Autowired BallotService ballots;
    @Autowired StudyPlanner planner;

    private int create(int tcid) {
        return ballots.create(new Create(1,"实验课", "POINTS",
                LocalDateTime.now(ZoneId.of("Asia/Shanghai")).plusDays(1),1,null,false,List.of(tcid)),"admin");
    }
    @Test public void previewDoesNotEnrollAndPublicationGrantsOnlyTheWinnerAndWaiter() {
        int tcid=publish(task(1,1,1,1,0,1),3,3,"A101");
        int id=create(tcid);
        assertTrue(enrollment.enroll("S1",1,tcid).contains("志愿"));
        var board=(StudyOptions.Board)planner.page("S1").get("board");
        assertEquals("志愿选课",board.offers().get(0).blocked());
        ballots.vote("S1",new Vote(id,1,List.of(new Selection(tcid,20,true))));
        ballots.vote("S2",new Vote(id,1,List.of(new Selection(tcid,70,false))));
        ballots.act(new Action(id,1,"PREVIEW"),"admin");
        assertEquals(0,db.queryForObject("select count(*) from stu_course",Integer.class).intValue());
        assertEquals(0,db.queryForObject("select count(*) from seat_wait",Integer.class).intValue());
        assertEquals(0,db.queryForObject("select cselcount from course where cid=1",Integer.class).intValue());
        assertEquals("WON",db.queryForObject("select outcome from choice_vote where sid=2",String.class));
        assertEquals(1,((List<?>)ballots.page("S1",false).get("votes")).size());
        assertNotNull(ballots.page("admin",true).get("history"));
        ballots.act(new Action(id,2,"REOPEN"),"admin");
        ballots.act(new Action(id,3,"PREVIEW"),"admin");
        ballots.act(new Action(id,4,"PUBLISH"),"admin");
        assertEquals(2,db.queryForObject("select sid from stu_course",Integer.class).intValue());
        assertEquals(1,db.queryForObject("select sid from seat_wait where live=1",Integer.class).intValue());
        assertThrows(WorkflowException.class,()->ballots.act(new Action(id,4,"PUBLISH"),"admin"));
        assertEquals(0,db.queryForObject("select count(*) from choice_reservation",Integer.class).intValue());
    }

    @Test public void duplicatePoolAndOverspendingAreRejected() {
        int tcid=publish(task(1,1,1,1,0,1),3,3,"A101");
        int id=create(tcid);
        assertThrows(WorkflowException.class,()->create(tcid));
        assertThrows(WorkflowException.class,()->ballots.vote("S3",new Vote(id,1,List.of(new Selection(tcid,101,true)))));
    }
    @Test public void changingEligibilityInvalidatesThePreview() {
        int tcid=publish(task(1,1,1,1,0,1),3,3,"A101");
        int id=create(tcid);
        ballots.vote("S1",new Vote(id,1,List.of(new Selection(tcid,30,false))));
        ballots.act(new Action(id,1,"PREVIEW"),"admin");
        db.update("update student set stustate=1 where sid=1");
        assertThrows(WorkflowException.class,()->ballots.act(new Action(id,2,"PUBLISH"),"admin"));
        assertEquals("FROZEN",db.queryForObject("select state from choice_round",String.class));
        ballots.act(new Action(id,2,"CANCEL"),"admin");
        assertEquals("已选择",enrollment.enroll("S2",1,tcid));
    }

    @Test public void policiesUseStableLotteryTiesAndConfiguredPriorities() {
        var a=new Line(1,1,1,0,2,80,false,1,false);
        var b=new Line(2,1,1,0,1,20,false,2,true);
        var rows=List.of(a,b);
        assertEquals(a,order(rows,"POINTS",null,false,77).get(0));
        assertEquals(b,order(rows,"RANK",null,false,77).get(0));
        assertEquals(a,order(rows,"PRIORITY",1,true,77).get(0));
        assertEquals(b,order(rows,"PRIORITY",null,true,77).get(0));
        assertEquals(order(rows,"LOTTERY",null,false,77),order(List.of(b,a),"LOTTERY",null,false,77));
    }
}
