package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.Assert.*;

public class RegistrationIT extends AcademicFixture {
    @Autowired private SeatQueue queue;
    @Autowired private RegistrationRules rounds;
    @Autowired private EnrollmentCommands commands;
    @Autowired private CurriculumService plans;

    @Test
    public void queuedSeatsAreReservedAndRevalidatedInOrder() {
        int section=publish(task(1,1,1,1,0,1),1,1,"A101");
        int conflict=publish(task(2,2,2,10,0,1),1,1,"B201");
        assertEquals("已选择",enrollment.enroll("S1",1,section));
        var application=new SeatQueue.Join(1,1,section);
        queue.join("S2",application);
        queue.join("S3",application);
        var pool=queue.pool(1,1,section);
        assertEquals(2,queue.head(pool).sid());
        assertEquals("已选择",enrollment.enroll("S2",2,conflict));
        assertEquals("退课成功",enrollment.dropOwnCourse("S1",1));
        assertTrue(enrollment.enroll("S4",1,section).contains("候补"));
        assertTrue(queue.advance(pool));
        assertEquals(3,queue.head(pool).sid());
        assertTrue(queue.advance(pool));
        assertFalse(queue.advance(pool));
        assertEquals(3,db.queryForObject("select sid from stu_course where cid=1",Integer.class).intValue());
        assertEquals(1,db.queryForObject("select cselcount from course where cid=1",Integer.class).intValue());
        assertEquals(List.of("SKIPPED","PROMOTED"),db.queryForList("select state from seat_wait order by ticket",String.class));
        assertNotNull(rounds.monitor().get("pools"));
        assertNotNull(queue.mine("S2").get("rows"));
    }

    @Test
    public void windowAndReceiptProtectAgainstReplayedSubmissions() {
        int section=publish(task(1,1,1,1,0,1),1,1,"A101");
        rounds.create(new RegistrationRules.Round(1,"本专业",LocalDateTime.of(2000,1,1,0,0),
                LocalDateTime.of(2099,1,1,0,0),null,1));
        assertTrue(enrollment.enroll("S4",1,section).contains("轮次"));
        assertEquals("已选择",commands.command("S1",1,section,false,"request-1",1));
        assertEquals("退课成功",commands.command("S1",1,null,true,"request-2",1));
        assertEquals("已选择",commands.command("S1",1,section,false,"request-1",1));
        assertEquals(0,db.queryForObject("select count(*) from stu_course",Integer.class).intValue());
        assertThrows(WorkflowException.class,()->commands.command("S1",2,section,false,"request-1",1));
    }

    @Test
    public void prerequisitesAndTermLimitsAreCheckedServerSide() {
        int plan=plans.create(new CurriculumService.Draft(1,"方案",BigDecimal.valueOf(6),BigDecimal.valueOf(3),BigDecimal.valueOf(60),
                List.of(new CurriculumService.Module("必修",BigDecimal.valueOf(6))),
                List.of(new CurriculumService.Unit(1,"必修",1,true,null,null),new CurriculumService.Unit(2,"必修",2,true,1,null))),"admin");
        plans.decide(new CurriculumService.Decision(plan,true),"admin");
        int a=publish(task(1,1,1,2,0,1),1,1,"A101");
        int b=publish(task(2,1,1,2,0,1),1,2,"A101");
        int c=publish(task(3,1,1,2,0,1),1,3,"A101");
        assertTrue(enrollment.enroll("S1",2,b).contains("先修"));
        assertEquals("已选择",enrollment.enroll("S1",1,a));
        assertTrue(enrollment.enroll("S1",3,c).contains("上限"));
        db.update("insert into credit_recognition(sid,cid,credits,reason,reviewer) values(2,1,3,'免修','admin')");
        assertEquals("已选择",enrollment.enroll("S2",2,b));
    }
}
