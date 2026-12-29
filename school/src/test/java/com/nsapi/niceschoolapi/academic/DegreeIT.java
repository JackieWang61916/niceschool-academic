package com.nsapi.niceschoolapi.academic;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class DegreeIT extends AcademicFixture {
    @Autowired DegreeService degrees;
    @Autowired CurriculumService curricula;
    @Autowired Insights insights;
    @Autowired ObjectMapper json;
    @Autowired TranscriptReader transcripts;

    private void release() {
        int id=curricula.create(new CurriculumService.Draft(1,"软件",new BigDecimal("3"),new BigDecimal("20"),
                new BigDecimal("60"),List.of(new CurriculumService.Module("必修",new BigDecimal("3"))),
                List.of(new CurriculumService.Unit(1,"必修",1,true,null,null)),4,"BEST",new BigDecimal("2")),"A");
        curricula.decide(new CurriculumService.Decision(id,true),"R");
        int sec=publish(task(1,1,1,15,0,2),1,1,"A101");
        for(int i=1;i<=3;i++) assertEquals("已选择",enrollment.enroll("S"+i,1,sec));
        db.update("""
                insert into stu_exam(sid,scid,normalexam,testexam,sumexam,stime,studynature)
                select sid,scid,80,80,case sid when 1 then 80 when 2 then 50 else 61 end,1,0
                from stu_course where cid=1
                """);
    }
    private DegreeService.Decision action(int id,int version,String outcome) {
        return new DegreeService.Decision(List.of(new DegreeService.Pick(id,version)),outcome,"核对无误");
    }
    @Test
    public void publishedCorrectionsInvalidateOldEvidenceAndArchivedReportsStayFixed() {
        release();
        assertEquals(1,degrees.preflight(new DegreeService.Batch(List.of(1,2,3)),"A"));
        int id=degrees.file(1).latest().id();
        assertFalse(degrees.inspect(2).alerts().isEmpty());
        assertTrue(degrees.inspect(3).blockers().stream().anyMatch(s->s.contains("绩点")));
        assertEquals(4L,degrees.roster(1,null,"").get("count"));
        db.update("update stu_exam set sumexam=90,grade_version=2 where sid=1");
        assertThrows(WorkflowException.class,()->degrees.decide(action(id,1,"APPROVED"),"R"));
        assertEquals(1,degrees.preflight(new DegreeService.Batch(List.of(1)),"A"));
        int current=degrees.file(1).latest().id();
        assertThrows(WorkflowException.class,()->degrees.decide(action(id,1,"APPROVED"),"R"));
        degrees.decide(action(current,1,"APPROVED"),"R");
        degrees.decide(action(current,2,"ARCHIVED"),"R");
        assertEquals(3,db.queryForObject("select stustate from student where sid=1",Integer.class).intValue());
        assertEquals(2,degrees.history(1).size());
        db.update("update student set sname='Changed' where sid=1");
        assertEquals("学生1",degrees.file(1).report().student().name());
        assertEquals("ARCHIVED",degrees.file(1).latest().state());
        assertThrows(WorkflowException.class,()->degrees.preflight(new DegreeService.Batch(List.of(1)),"A"));
    }

    @Test
    public void roleStatisticsDoNotLeakOtherClasses() {
        release();
        var all=insights.charts("admin","registrar");
        assertTrue(all.size()>=8);
        assertTrue(insights.charts("teacher","T2").stream().allMatch(s->s.values().isEmpty()));
        assertEquals(63.67,insights.charts("teacher","T1").get(0).values().get(0).value().doubleValue(),0.001);
        assertEquals(50,insights.charts("student","S2").get(0).values().get(0).value().intValue());
    }

    private long sessionReads() {
        return db.queryForObject("show session status like 'Com_select'",(r,i)->r.getLong(2));
    }

    @Test
    public void batchesEditionsAndUniqueRecipientsWithFixedReadsAndIdenticalEvidence() throws Exception {
        release();
        int other=curricula.create(new CurriculumService.Draft(2,"人工智能",new BigDecimal("3"),new BigDecimal("20"),
                new BigDecimal("70"),List.of(new CurriculumService.Module("实践",new BigDecimal("3"))),
                List.of(new CurriculumService.Unit(2,"实践",1,true,null,3)),5,"ALL",BigDecimal.ZERO),"A");
        curricula.decide(new CurriculumService.Decision(other,true),"R");
        db.update("insert into credit_recognition(sid,cid,credits,reason,reviewer) values(4,3,4,'课程替代','R')");
        db.update("delete from student_curriculum where sid=3");
        db.update("""
                insert into sys_user(id,login_name,locked,del_flag) values
                  ('u1','S1',0,0),('u2','S2',1,0),('u3','S3',0,1),('u4','S4',0,0)
                """);
        long before=sessionReads();
        assertEquals(2,degrees.preflight(new DegreeService.Batch(List.of(4,3,2,1,4,1)),"A"));
        long batchReads=sessionReads()-before;
        assertEquals(List.of(1,2,3,4),db.queryForList("select sid from degree_review order by review_id",Integer.class));
        var evidence=db.queryForList("select evidence from degree_review order by review_id",String.class);
        for (int sid=1;sid<=4;sid++) assertEquals(json.writeValueAsString(degrees.inspect(sid)),evidence.get(sid-1));
        assertNull(degrees.inspect(3).progress().plan());
        assertEquals(other,degrees.inspect(4).progress().plan().id());
        assertEquals("替代修读",degrees.inspect(4).progress().courses().get(0).state());
        assertEquals(List.of("u1","u2","u4"),db.queryForList("select user_id from user_notice order by notice_id",String.class));
        assertEquals(List.of("毕业预审通过，等待教务终审","毕业预审有待补项目，请核对学业明细","毕业预审通过，等待教务终审"),
                db.queryForList("select title from user_notice where destination='/home/progress' order by notice_id",String.class));
        before=sessionReads();
        assertEquals(1,degrees.preflight(new DegreeService.Batch(List.of(1)),"A"));
        long singleReads=sessionReads()-before;
        assertTrue(singleReads>0);
        assertEquals("Reads must not scale with student or plan count",singleReads,batchReads);
    }

    @Test
    public void invalidBatchDoesNotWritePartialReviewsOrNotifications() {
        release();
        db.update("insert into sys_user(id,login_name,del_flag) values('u1','S1',0)");
        db.update("update student set stustate=3 where sid=3");
        for (var invalid:List.of(List.of(1,3),List.of(1,999),Collections.nCopies(101,1))) {
            assertThrows(WorkflowException.class,()->degrees.preflight(new DegreeService.Batch(invalid),"A"));
            assertTrue(degrees.history(1).isEmpty());
            assertEquals(0,db.queryForObject("select count(*) from user_notice where user_id='u1'",Integer.class).intValue());
        }
    }

    @Test
    public void filteredTranscriptMatchesPublishedViewForRetakesMakeupAndInactiveSources() {
        release();
        int section=db.queryForObject("select tcid from tch_course where cid=1",Integer.class);
        db.update("update academic_term set starts_on='2026-09-01' where term_id=1");
        db.update("insert into academic_term(term_id,name,starts_on) values(2,'上学期','2026-02-01')");
        db.update("insert into course_version(cid,edition,title,credit,hours,study_type) values(1,2,'历史课名',4,32,'选修')");
        db.update("insert into stu_course(sid,cid,term_id,edition) values(1,1,2,2)");
        db.update("""
                insert into stu_exam(sid,scid,normalexam,testexam,sumexam,stime,studynature)
                select sid,scid,90,90,90,2,0 from stu_course where term_id=2
                """);
        db.update("""
                insert into exam_session(exam_id,term_id,tcid,exam_kind,begins_at,ends_at,active,created_by) values
                  (100,1,?,'MAKEUP','2026-12-01 10:00','2026-12-01 12:00',1,'A'),
                  (101,1,?,'DEFERRED','2026-12-02 10:00','2026-12-02 12:00',null,'A')
                """,section,section);
        db.update("insert into exam_hall(exam_id,room,proctor) values(100,'A101',2),(101,'A101',2)");
        db.update("""
                insert into exam_seat(exam_id,sid,scid,room,seat_no,score,publication,revision)
                select ex.exam_id,sc.sid,sc.scid,'A101',sc.sid,85,if(sc.sid=3,'SUBMITTED','PUBLISHED'),4
                from exam_session ex cross join stu_course sc where sc.term_id=1
                """);
        db.update("update stu_exam set is_del=1 where sid=3");
        var entries=transcripts.published(List.of(1,3));
        assertEquals(1,entries.size());
        var reference=db.query("""
                select x.record_id,x.revision,x.term_id,t.name,x.title,x.score,x.credit,x.source_type
                from published_attempt x join academic_term t on x.term_id=t.term_id
                where x.sid=1 order by coalesce(t.starts_on,'1000-01-01'),t.term_id,x.cid,x.source_type,x.record_id
                """,(r,i)->new DegreeService.Mark(r.getInt(1),r.getInt(2),r.getInt(3),r.getString(4),
                r.getString(5),r.getBigDecimal(6),r.getBigDecimal(7),r.getString(8)));
        var file=degrees.inspect(1);
        assertEquals(reference,file.marks());
        assertEquals(List.of("COURSE","COURSE","MAKEUP"),file.marks().stream().map(DegreeService.Mark::type).toList());
        assertEquals("历史课名",file.marks().get(0).course());
        assertEquals(3,file.progress().earned().intValue());
        assertEquals(90,file.progress().average().weighted().intValue());
        assertTrue(degrees.inspect(3).marks().isEmpty());
        assertTrue(degrees.inspect(3).blockers().stream().anyMatch(s->s.contains("尚有 1 项")));
    }
}
