package com.nsapi.niceschoolapi.academic;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import com.nsapi.niceschoolapi.service.ActivityService;
import com.nsapi.niceschoolapi.service.GradePublication;
import org.junit.AfterClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.junit4.SpringRunner;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.IntStream;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;

/** No enclosing test transaction: observe real commits and rollbacks from separate service calls. */
@RunWith(SpringRunner.class)
@SpringBootTest(properties={"school.bootstrap-admin=false","school.seat-recovery=false"})
public class MixedDegreeIT {
    private static final TemporaryCampus CAMPUS=new TemporaryCampus();
    private static final List<Integer> STUDENTS=IntStream.rangeClosed(1001,1100).boxed().toList();
    private static final String CHANGED="成绩、学籍或方案已变化，请重新预审";
    private enum Case {
        PASS, EXEMPT, SUBSTITUTE, MISSING, FAILED, LOW_GPA, UNPUBLISHED, NO_PLAN, PENDING_CHANGE, CHANGE_LATER
    }
    private static Case group(int sid) { return Case.values()[(sid-1001)%10]; }

    @DynamicPropertySource public static void register(DynamicPropertyRegistry registry) { CAMPUS.register(registry); }
    @AfterClass public static void cleanup() { CAMPUS.close(); }

    @Autowired ApplicationContext context;
    @Autowired JdbcTemplate db;
    @Autowired CurriculumService plans;
    @Autowired DegreeService degrees;
    @Autowired GradePublication grades;
    @MockitoSpyBean ActivityService notifications;
    @Autowired ObjectMapper json;

    private void seed() {
        assertEquals(CAMPUS.schema,db.queryForObject("select database()",String.class));
        var campus=new SampleCampus(context);
        var password=UUID.randomUUID().toString();
        campus.install(password);
        campus.loadStudents(password,100,100);
        campus.controlCourses(100);
        int plan=plans.create(new CurriculumService.Draft(2,"本科毕业要求",BigDecimal.valueOf(4),
                BigDecimal.valueOf(20),BigDecimal.valueOf(60),
                List.of(new CurriculumService.Module("必修",BigDecimal.valueOf(4))),
                List.of(new CurriculumService.Unit(99,"必修",1,true,null,null),
                        new CurriculumService.Unit(100,"必修",2,true,null,101)),
                4,"BEST",BigDecimal.valueOf(2)),"planner");
        plans.decide(new CurriculumService.Decision(plan,true),"registrar");
        for (int sid:STUDENTS) {
            var scenario=group(sid);
            mark(sid,99,scenario==Case.LOW_GPA?60:80,"PUBLISHED");
            switch (scenario) {
                case EXEMPT, SUBSTITUTE -> db.update("""
                        insert into credit_recognition(sid,cid,credits,reason,reviewer) values(?,?,?,'已审核','R')
                        """,sid,scenario==Case.EXEMPT?100:101,scenario==Case.EXEMPT?2:3);
                case MISSING -> { }
                case FAILED -> mark(sid,100,40,"PUBLISHED");
                case LOW_GPA -> mark(sid,100,60,"PUBLISHED");
                case UNPUBLISHED -> mark(sid,100,90,"SUBMITTED");
                default -> mark(sid,100,80,"PUBLISHED");
            }
            if (scenario==Case.NO_PLAN) db.update("delete from student_curriculum where sid=?",sid);
            if (scenario==Case.PENDING_CHANGE) requestChange(sid,"83");
        }
        db.update("""
                update course c set cselcount=(select count(*) from stu_course s where s.cid=c.cid and s.is_del=0)
                where c.cid in (99,100)
                """);
    }

    private void mark(int sid,int cid,int score,String state) {
        db.update("insert into stu_course(sid,cid,tcid,term_id) values(?,?,?,1)",sid,cid,cid);
        assertEquals(1,db.update("""
                insert into stu_exam(sid,scid,normalexam,testexam,sumexam,stime,studynature,publication)
                select sid,scid,?,?,?,1,0,? from stu_course where sid=? and cid=?
                """,score,score,score,state,sid,cid));
    }

    private GradePublication.Target requestChange(int sid,String score) {
        var target=db.queryForObject("""
                select e.seid,e.grade_version from stu_exam e join stu_course c on e.scid=c.scid
                where e.sid=? and c.cid=100
                """,(r,i)->new GradePublication.Target(r.getInt(1),r.getInt(2)),sid);
        grades.revise("2025006",new GradePublication.Revision(target.seid(),target.version(),1,score,score,50,"成绩更正"));
        return new GradePublication.Target(target.seid(),target.version()+1);
    }

    private void publish(List<GradePublication.Target> changes) {
        assertEquals(changes.size(),grades.review("registrar",new GradePublication.Decision(changes,true,"复核通过")));
    }

    private List<DegreeService.Pick> latest(String state) {
        return db.query("""
                select review_id,revision from degree_review
                where review_id in (select max(review_id) from degree_review where sid>=1001 group by sid)
                  and state=? order by review_id
                """,(r,i)->new DegreeService.Pick(r.getInt(1),r.getInt(2)),state);
    }

    private void decide(List<DegreeService.Pick> rows,String action) {
        degrees.decide(new DegreeService.Decision(rows,action,"批量核对"),"registrar");
    }

    private record Stored(List<Map<String,Object>> reviews,List<Map<String,Object>> students,
                          List<Map<String,Object>> notices) {}

    private Stored stored() {
        return new Stored(db.queryForList("select * from degree_review where sid>=1001 order by review_id"),
                db.queryForList("select sid,stustate,leavetime from student where sid>=1001 order by sid"),
                db.queryForList("select * from user_notice order by notice_id"));
    }

    private void checkWriteFailure(DegreeService.Batch batch) {
        var before=stored();
        var fault=new IllegalStateException("Injected after writing all preflight notices");
        doAnswer(call->{
            call.callRealMethod();
            // The service transaction can already see the 100 rows and their notices.
            assertEquals(100,db.queryForObject("select count(*) from degree_review where sid>=1001",Integer.class).intValue());
            assertEquals(before.notices().size()+100,db.queryForObject("select count(*) from user_notice",Integer.class).intValue());
            throw fault;
        }).doCallRealMethod().when(notifications).notifyStudents(anyMap(),eq("/home/progress"));
        assertSame(fault,assertThrows(IllegalStateException.class,()->degrees.preflight(batch,"officer")));
        assertRolledBack(before);
    }

    private void rejected(List<DegreeService.Pick> rows,String action,String message) {
        var before=stored();
        var failure=assertThrows(WorkflowException.class,()->decide(rows,action));
        assertEquals(message,failure.getMessage());
        assertRolledBack(before);
    }

    private void assertRolledBack(Stored before) {
        var after=stored();
        assertUnchanged("review",before.reviews(),after.reviews());
        assertUnchanged("student",before.students(),after.students());
        assertUnchanged("notice",before.notices(),after.notices());
    }

    private void assertUnchanged(String table,List<Map<String,Object>> before,List<Map<String,Object>> after) {
        assertEquals(table+" row count changed on rollback",before.size(),after.size());
        for (int i=0;i<before.size();i++) assertEquals(table+" changed at row "+i,before.get(i),after.get(i));
    }

    private void verifyFirstBatch() throws Exception {
        var rows=db.queryForList("select * from degree_review where sid>=1001 order by review_id");
        var notices=db.queryForList("""
                select n.user_id,n.title from user_notice n where n.destination='/home/progress'
                and n.user_id like 'sample-load-%' order by n.notice_id
                """);
        assertEquals(100,rows.size());
        assertEquals(100,notices.size());
        for (int i=0;i<100;i++) {
            int sid=1001+i;
            var row=rows.get(i);
            var evidence=json.readValue((String)row.get("evidence"),DegreeService.Report.class);
            var reason=switch(group(sid)) {
                case PASS, EXEMPT, SUBSTITUTE, CHANGE_LATER -> "";
                case MISSING, FAILED -> "必修课";
                case LOW_GPA -> "平均绩点未达到";
                case UNPUBLISHED -> "未结课";
                case NO_PLAN -> "暂未分配";
                case PENDING_CHANGE -> "尚有 1 项";
            };
            boolean ready=reason.isEmpty();
            assertEquals(sid,row.get("sid"));
            assertEquals(sid,evidence.student().sid());
            assertEquals(ready,evidence.ready());
            assertEquals(ready?1:0,row.get("eligible"));
            assertEquals(ready?"READY":"INCOMPLETE",row.get("state"));
            assertEquals(evidence.alerts().size(),row.get("risk_count"));
            assertEquals("sample-load-"+(i+1),notices.get(i).get("user_id"));
            assertEquals(ready?"毕业预审通过，等待教务终审":"毕业预审有待补项目，请核对学业明细",notices.get(i).get("title"));
            if (!ready) assertTrue(String.join(" ",evidence.blockers()).contains(reason));
            int expected=switch(group(sid)) { case FAILED,MISSING,UNPUBLISHED -> 2; default -> 4; };
            assertEquals(expected,evidence.progress().earned().intValueExact());
            assertEquals(expected,((BigDecimal)row.get("earned")).intValueExact());
            if (group(sid)==Case.EXEMPT || group(sid)==Case.SUBSTITUTE) {
                assertEquals(group(sid)==Case.EXEMPT?"已认定":"替代修读",evidence.progress().courses().get(1).state());
                assertEquals(1,evidence.progress().average().attempts());
            }
            if (group(sid)==Case.LOW_GPA) assertEquals(1,evidence.progress().average().gpa().intValueExact());
        }
    }

    @Test
    public void mixedCohortBlocksStaleDecisionsAndRecoversAfterNewEvidence() throws Exception {
        seed();
        var shuffled=new ArrayList<>(STUDENTS);
        Collections.reverse(shuffled);
        var batch=new DegreeService.Batch(shuffled);
        checkWriteFailure(batch);
        assertEquals(40,degrees.preflight(batch,"officer"));
        verifyFirstBatch();
        var ready=latest("READY");
        assertEquals(40,ready.size());
        assertEquals(60,latest("INCOMPLETE").size());
        rejected(List.of(ready.get(0),latest("INCOMPLETE").get(0)),"APPROVED",
                "只允许终审通过后归档，未达标请先补齐要求");

        // The last review remains academically eligible. Its changed evidence must undo the first 39 writes.
        publish(List.of(requestChange(1100,"85")));
        assertTrue(degrees.inspect(1100).ready());
        rejected(ready,"APPROVED",CHANGED);
        var pending=db.query("""
                select p.seid,e.grade_version from grade_correction p join stu_exam e on e.seid=p.seid
                where e.sid>=1001
                """,(r,i)->new GradePublication.Target(r.getInt(1),r.getInt(2)));
        assertEquals(10,pending.size());
        publish(pending);
        assertEquals(50,degrees.preflight(new DegreeService.Batch(STUDENTS),"officer"));
        rejected(ready,"APPROVED","存在旧版预审结果，请刷新");
        decide(latest("READY"),"APPROVED");
        var approved=latest("APPROVED");
        assertEquals(50,approved.size());

        // Invalidate only the last record after approval, and verify the earlier 49 students did not graduate.
        publish(List.of(requestChange(1100,"88")));
        rejected(approved,"ARCHIVED",CHANGED);
        assertEquals(1,degrees.preflight(new DegreeService.Batch(List.of(1100)),"officer"));
        decide(latest("READY"),"APPROVED");
        decide(latest("APPROVED"),"ARCHIVED");
        assertEquals(50,latest("ARCHIVED").size());
        assertEquals(50,latest("INCOMPLETE").size());
        assertEquals(50,db.queryForObject("select count(*) from student where sid>=1001 and stustate=3 and leavetime is not null",
                Integer.class).intValue());
        assertEquals(50,db.queryForObject("select count(*) from student where sid>=1001 and stustate=0 and leavetime is null",
                Integer.class).intValue());
        assertEquals(50,db.queryForObject("select count(*) from user_notice where title='毕业学籍已归档'",
                Integer.class).intValue());
        assertEquals(88,degrees.file(1100).report().marks().get(1).score().intValueExact());
        assertEquals(80,degrees.snapshot(ready.get(39).id()).marks().get(1).score().intValueExact());
    }
}
