package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.Assert.*;

public class AffairsIT extends AcademicFixture {
    @Autowired AcademicAffairs service;
    @Autowired ExamOffice exams;
    @Autowired CreditLedger ledger;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactions;

    private int apply(String type,int target) {
        return service.submit("S1",new AcademicAffairs.Application(type,target,"申请测试"));
    }
    private void grant(int did,int tid,String role) {
        service.grant(new AcademicAffairs.Grant(did,tid,role,true));
    }
    private void pass(int id,int version,String actor) {
        service.decide(actor,actor.equals("registrar"),new AcademicAffairs.Decision(id,version,true,"核对通过"));
    }
    private int status() { return db.queryForObject("select stustate from student where sid=1",Integer.class); }

    @Test
    public void scopedTransferAndStaleApproval() {
        db.update("insert into department(did,dname) values(2,'Arts')");
        db.update("update major set did=2 where mid=2");
        grant(1,1,"FACULTY");
        grant(2,2,"FACULTY");
        int id=apply("TRANSFER",2);
        assertEquals(1L,service.board("teacher","T1",1).get("count"));
        assertEquals(0L,service.board("teacher","T2",1).get("count"));
        assertEquals(0L,service.board("student","S2",1).get("count"));
        assertThrows(WorkflowException.class,()->pass(id,1,"T2"));
        pass(id,1,"T1");
        assertThrows(WorkflowException.class,()->pass(id,1,"T1"));
        assertThrows(WorkflowException.class,()->pass(id,2,"registrar"));
        pass(id,2,"T2");
        assertEquals(1,db.queryForObject("select classid from student where sid=1",Integer.class).intValue());
        pass(id,3,"registrar");
        assertEquals(2,db.queryForObject("select classid from student where sid=1",Integer.class).intValue());
        assertEquals(0,db.queryForObject("select gcount from grade where gid=1",Integer.class).intValue());
        assertEquals(1,db.queryForObject("select gcount from grade where gid=2",Integer.class).intValue());
        assertEquals(4,db.queryForObject("select count(*) from academic_case_event",Integer.class).intValue());
        assertEquals(List.of(2,2),db.queryForList("select ccount from classinfo order by classid",Integer.class));
        assertEquals(1L,service.board("registrar","registrar",1).get("count"));
    }

    @Test
    public void missingDestinationPlanRollsBackClassCountersAndApproval() {
        db.update("""
                insert into curriculum(plan_id,gid,edition,title,min_credits,term_limit,pass_mark,state,created_by)
                values(51,1,1,'Plan',100,30,60,'PUBLISHED','R')
                """);
        db.update("insert into student_curriculum(sid,plan_id) values(1,51)");
        grant(1,1,"FACULTY");
        grant(1,2,"FACULTY");
        int id=apply("TRANSFER",2);
        pass(id,1,"T1");
        pass(id,2,"T2");
        var operation=new org.springframework.transaction.support.TransactionTemplate(transactions);
        operation.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_NESTED);
        assertThrows(WorkflowException.class,()->operation.executeWithoutResult(s->pass(id,3,"registrar")));
        assertEquals(1,db.queryForObject("select classid from student where sid=1",Integer.class).intValue());
        assertEquals(List.of(3,1),db.queryForList("select ccount from classinfo order by classid",Integer.class));
        assertEquals("PENDING",db.queryForObject("select state from academic_case where case_id=?",String.class,id));
    }

    @Test
    public void resumeRequiresSuspensionAndAStudentCannotCancelAnotherCase() {
        grant(1,1,"ADVISER");
        grant(1,2,"FACULTY");
        assertThrows(WorkflowException.class,()->apply("RESUME",0));
        int id=apply("SUSPEND",0);
        assertThrows(WorkflowException.class,()->service.cancel("S2",new AcademicAffairs.Cancel(id,1)));
        pass(id,1,"T1");
        pass(id,2,"T2");
        assertEquals(0,status());
        pass(id,3,"registrar");
        assertEquals(1,status());
        int restore=apply("RESUME",0);
        pass(restore,1,"T2");
        pass(restore,2,"registrar");
        assertEquals(0,status());
    }

    @Test
    public void exemptionAndDeferralApplyOnlyAfterFinalApproval() {
        int section=publish(task(1,1,1,2,0,1),1,1,"A101");
        publish(task(2,2,1,2,0,1),2,1,"A101");
        grant(1,3,"FACULTY");
        int waiver=apply("WAIVER",2);
        assertThrows(WorkflowException.class,()->pass(waiver,1,"T1"));
        pass(waiver,1,"T2");
        pass(waiver,2,"T3");
        assertEquals(0,ledger.progress(1).earned().intValue());
        pass(waiver,3,"registrar");
        assertEquals(3,ledger.progress(1).earned().intValue());
        assertNull(ledger.progress(1).average().gpa());
        enrollment.enroll("S1",1,section);
        var when=LocalDateTime.of(2090,1,1,9,0);
        var request=new ExamOffice.Arrange(1,section,"REGULAR",when,when.plusHours(1),List.of(),List.of());
        int exam=exams.publish(new ExamOffice.Publish(request,exams.preview(request)),"R");
        int deferred=apply("DEFER",exam);
        pass(deferred,1,"T3");
        pass(deferred,2,"registrar");
        assertEquals("DEFERRED",exams.tickets("S1").get(0).get("attendance"));
    }
}
