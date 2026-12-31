package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import com.nsapi.niceschoolapi.service.TimetableService;
import org.junit.Before;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.List;
import static com.nsapi.niceschoolapi.academic.WorkflowActions.*;
import static com.nsapi.niceschoolapi.academic.FlowTemplates.*;
import static com.nsapi.niceschoolapi.academic.LessonChanges.Time;
import static org.junit.Assert.*;

public class WorkflowIT extends AcademicFixture {
    @Autowired WorkflowService flows;
    @Autowired FlowTemplates templates;
    @Autowired AcademicAffairs affairs;
    @Autowired TimetableService timetable;
    @Autowired DegreeService degrees;

    @Before public void reviewers() {
        for (String login:List.of("T1","T2","T3","R","S1")) {
            db.update("insert into sys_user(id,login_name,del_flag,locked) values(?,?,0,0)",login,login);
            db.update("insert into sys_user_role(user_id,role_id) values(?,?)",login,
                    login.equals("R")?"admin":login.equals("S1")?"student":"teacher");
        }
        affairs.grant(new AcademicAffairs.Grant(1,2,"FACULTY",true));
        affairs.grant(new AcademicAffairs.Grant(1,3,"FACULTY",true));
    }
    private void pass(int id,int version,String login) {
        flows.decide(login,new WorkflowService.Decision(id,version,"APPROVE","材料核验",null,null));
    }
    private Stage stage(String role,boolean all) {return new Stage(role,all,24,"ALWAYS");}
    private int apply(String type,int target) {
        return flows.submit("S1",new Form(1,type,target,"需核对",BigDecimal.valueOf(3),null,null),false);
    }
    private int teaching(String type,int section,Time from,Time to) {
        return flows.submit("T1",new Form(1,type,section,"教学调整",null,from,to),true);
    }

    @Test public void versionPinnedCountersignAndCrossClassPermission() {
        int section=plan.create(new TeachingPlan.Request(1,1,1,2,8,false,1,16,0,1,1,"普通教室",1));
        int id=publish(section,1,1,"A101");
        assertTrue(enrollment.enroll("S1",1,id).contains("开放"));
        templates.publish(new Definition("CROSS",0,List.of(stage("FACULTY",true),stage("REGISTRAR",false))),"R");
        int request=apply("CROSS",id);
        templates.publish(new Definition("CROSS",1,List.of(stage("FACULTY",false),stage("REGISTRAR",false))),"R");
        pass(request,1,"T2");
        assertEquals(0,flows.detail("R",true,request).get("stage"));
        pass(request,2,"T3");
        assertEquals(1,flows.detail("R",true,request).get("stage"));
        pass(request,3,"R");
        assertEquals("已选择",enrollment.enroll("S1",1,id));
        assertTrue(enrollment.enroll("S2",1,id).contains("开放"));
        assertThrows(WorkflowException.class,()->flows.detail("S2",false,request));
        assertThrows(WorkflowException.class,()->pass(request,3,"R"));
    }

    @Test public void perWeekChangeCancellationMakeupAndRoomConflicts() {
        int id=publish(task(1,1,1,7,0,1),1,1,"A101");
        enrollment.enroll("S1",1,id);
        var original=new Time(3,1,1,"A101");
        var replacement=new Time(3,2,2,"B201");
        pass(teaching("MOVE",id,original,replacement),1,"R");
        assertEquals(3,timetable.forStudent(1,"S1").size());
        assertEquals(1,db.queryForObject("select count(*) from academic_slot where tcid=? and wid=2 and first_week=3 and last_week=3",
                Integer.class,id).intValue());
        pass(teaching("CANCEL_LESSON",id,replacement,null),1,"R");
        assertEquals(2,timetable.forStudent(1,"S1").size());
        pass(teaching("MAKEUP",id,null,new Time(6,4,4,"B201")),1,"R");
        assertEquals(3,timetable.forTeacher(1,"T1").size());
        pass(teaching("ROOM",0,null,replacement),1,"R");
        assertThrows(WorkflowException.class,()->teaching("ROOM",0,null,replacement));
    }

    @Test public void gradeRequiresInstructorAndFinalApproval() {
        int tcid=publish(task(1,1,1,7,0,1),2,3,"B201");
        enrollment.enroll("S1",1,tcid);
        db.update("""
                insert into stu_exam(sid,scid,normalexam,testexam,sumexam,stime,studynature)
                select sid,scid,50,50,50,1,0 from stu_course
                """);
        int id=apply("GRADE",db.queryForObject("select seid from stu_exam",Integer.class));
        flows.decide("T1",new WorkflowService.Decision(id,1,"APPROVE","登记错误",null,new Correction("80","80",40)));
        pass(id,2,"T2");
        assertEquals(50,db.queryForObject("select sumexam from stu_exam",Integer.class).intValue());
        pass(id,3,"R");
        assertEquals(80,db.queryForObject("select sumexam from stu_exam",Integer.class).intValue());
        assertEquals(2,db.queryForObject("select count(*) from grade_history",Integer.class).intValue());
        assertEquals("APPROVED",flows.detail("S1",false,id).get("state"));
    }

    @Test public void delegateAndSupplementCannotSkipOtherApprovers() {
        int id=apply("DELAY",0);
        flows.decide("T2",new WorkflowService.Decision(id,1,"TRANSFER","转交同事","T3",null));
        pass(id,2,"T3");
        pass(id,3,"R");
        assertEquals(1,db.queryForObject("select count(*) from graduation_delay where sid=1",Integer.class).intValue());
        int tcid=publish(task(2,1,1,3,0,1),3,1,"A101");
        int special=apply("SPECIAL",tcid);
        flows.decide("T2",new WorkflowService.Decision(special,1,"ADD","需共同确认","T3",null));
        pass(special,2,"T3");
        assertEquals(0,flows.detail("R",true,special).get("stage"));
        pass(special,3,"T2");
        pass(special,4,"R");
        assertEquals(1,db.queryForObject("select count(*) from study_permit",Integer.class).intValue());
        assertTrue(degrees.inspect(1).blockers().stream().anyMatch(s->s.contains("延期毕业")));
    }

    @Test public void extraCreditAndConditionalApprovalStayWithinTheNamedSection() {
        affairs.grant(new AcademicAffairs.Grant(1,1,"ADVISER",true));
        templates.publish(new Definition("EXTRA",0,List.of(new Stage("ADVISER",false,5,"HIGH_CREDIT"),
                stage("FACULTY",false),stage("REGISTRAR",false))),"R");
        db.update("""
                insert into curriculum(plan_id,gid,edition,title,min_credits,term_limit,pass_mark,state,created_by)
                values(99,1,1,'毕业要求',9,3,60,'PUBLISHED','R')
                """);
        db.update("insert into student_curriculum(sid,plan_id) values(1,99)");
        int a=publish(task(1,1,1,7,0,1),1,1,"A101"), b=publish(task(2,2,1,7,0,1),2,1,"A101");
        assertEquals("已选择",enrollment.enroll("S1",1,a));
        assertTrue(enrollment.enroll("S1",2,b).contains("上限"));
        int id=apply("EXTRA",b);
        pass(id,1,"T1"); pass(id,2,"T2"); pass(id,3,"R");
        assertEquals("已选择",enrollment.enroll("S1",2,b));
    }
    @Test public void reviewDoesNotOverrideGraduationRequirements() {
        degrees.preflight(new DegreeService.Batch(List.of(1)),"R");
        int id=apply("RECONSIDER",degrees.file(1).latest().id());
        pass(id,1,"T3");pass(id,2,"R");
        assertEquals(2,degrees.history(1).size());
        assertEquals("INCOMPLETE",degrees.file(1).latest().state());
    }
    @Test public void classicCaseRetainsPathWhenANewTemplateIsPublished() {
        int id=affairs.submit("S1",new AcademicAffairs.Application("SUSPEND",0,"测试"));
        templates.publish(new Definition("SUSPEND",0,List.of(new Stage("FACULTY",false,48,"ALWAYS"),
                new Stage("ADVISER",false,48,"ALWAYS"),new Stage("REGISTRAR",false,48,"ALWAYS"))),"R");
        assertEquals("ADVISER,FACULTY,REGISTRAR",db.queryForObject(
                "select path_snapshot from academic_case where case_id=?",String.class,id));
        int second=affairs.submit("S2",new AcademicAffairs.Application("SUSPEND",0,"测试"));
        assertEquals("FACULTY",db.queryForObject("select step_name from academic_case where case_id=?",String.class,second));
    }

    @Test public void applicationVisibilityWithdrawalRejectionAndReminders() {
        int id=apply("DELAY",0);
        assertEquals(1L,flows.page("S1","student",1).get("count"));
        assertEquals(0L,flows.page("T1","teacher",1).get("count"));
        assertEquals(1L,flows.page("R","admin",1).get("count"));
        db.update("update wf_case set due_at='2021-01-01'");
        assertEquals(1,flows.overdue());
        assertEquals(0,flows.overdue());
        flows.decide("S1",new WorkflowService.Decision(id,1,"WITHDRAW",null,null,null));
        int again=apply("DELAY",0);
        flows.decide("T3",new WorkflowService.Decision(again,1,"REJECT","需补件",null,null));
        assertEquals("REJECTED",flows.detail("S1",false,again).get("state"));
    }
}
