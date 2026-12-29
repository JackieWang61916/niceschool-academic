package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.service.AdminOverview;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

/** Exercise the data anomalies the administrator is expected to find, including legacy rows. */
public class AdminOverviewIT extends AcademicFixture {
    @Autowired AdminOverview overview;

    private void section(int id,int cid,int tid,int day,String room,Integer task) {
        db.update("""
                insert into tch_course(tcid,cid,tid,wid,schid,gid,room,task_id) values(?,?,?,?,1,1,?,?)
                """,id,cid,tid,day,room,task);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String,Object>> rows(Map<String,Object> result,String name) {
        return (List<Map<String,Object>>)result.get(name);
    }

    @Test
    public void countsEachReviewOnceAndSeparatesSharedCapacityFromSectionSeats() {
        section(101,1,1,1,"A101",null);
        section(102,2,2,2,"B201",task(2,2,2,5,0,1));
        section(104,4,4,4,"B201",null);
        db.update("update tch_course set is_del=1 where tcid=104");
        db.update("update course set cstate=0,cselcount=case cid when 2 then 2 when 4 then 1 else 0 end");
        db.update("insert into academic_term(term_id,name) values(2,'上学期')");
        db.update("""
                insert into stu_course(sid,cid,tcid,term_id,is_del) values
                  (1,1,null,1,0),(2,1,101,1,0),(3,1,null,1,1),(4,1,null,2,0),
                  (1,2,102,1,0),(2,2,102,1,0),(3,3,9999,1,0),(4,4,104,1,0)
                """);
        db.update("""
                insert into stu_exam(sid,scid,normalexam,testexam,sumexam,stime,studynature,publication,is_del)
                select sid,scid,85,85,85,1,0,if(cid=1,'SUBMITTED','PUBLISHED'),is_del
                from stu_course where term_id=1
                """);
        db.update("""
                insert into grade_correction(seid,requested_by,reason,new_stime,new_normal,new_exam,new_total)
                select seid,'T1','复核',1,87,87,87 from stu_exam where sid=1 or is_del=1
                """);
        var result=overview.load(1);
        assertEquals(3L,result.get("pendingReviews"));
        assertEquals(3L,((Map<?,?>)result.get("stats")).get("unassigned"));
        assertEquals(List.of("1:容量不足","3:人数不一致","4:待排课"),rows(result,"issues").stream()
                .map(row->row.get("cid")+":"+row.get("reason")).toList());
        // The next request must see the change. No TTL or in-memory aggregate is involved.
        db.update("update course set cselcount=2,cmaxcount=2 where cid=1");
        db.update("update stu_exam set publication='PUBLISHED'");
        var updated=overview.load(1);
        assertEquals(1L,((Map<?,?>)overview.load(2).get("stats")).get("unassigned"));
        assertEquals(2L,updated.get("pendingReviews"));
        assertEquals(2,rows(updated,"issues").size());
    }

    @Test
    public void matchesExistingWeekRulesRoomCollationTeacherAndMultipleClassesWithoutDuplicates() {
        int first=task(1,1,1,5,1,1), second=task(2,2,2,5,2,1);
        section(101,1,1,1,"A101",first);
        section(102,2,2,1,"a101",second);
        section(103,3,3,1,"B201",null);
        section(104,4,4,1,"A101",null);
        db.update("update tch_course set is_del=1 where tcid=104");
        db.update("insert into academic_term(term_id,name) values(2,'其他学期')");
        section(105,1,1,1,"A101",null);
        db.update("update tch_course set term_id=2 where tcid=105");
        db.update("insert into tch_class(tcid,tid,classid,is_del) values(101,1,1,0),(101,1,2,0),(103,3,2,1)");
        assertTrue(rows(overview.load(1),"conflicts").isEmpty());

        // The overlap is a single even week. The first section only meets on odd weeks.
        db.update("update teaching_task set last_week=4 where task_id=?",first);
        db.update("update teaching_task set first_week=4,parity=0 where task_id=?",second);
        assertTrue(rows(overview.load(1),"conflicts").isEmpty());
        db.update("update teaching_task set first_week=3 where task_id=?",second);
        assertEquals(101,rows(overview.load(1),"conflicts").get(0).get("tcid"));

        db.update("update tch_course set room=null where tcid in (101,102)");
        assertTrue(rows(overview.load(1),"conflicts").isEmpty());
        db.update("update tch_class set is_del=0 where tcid=103");
        assertEquals(101,rows(overview.load(1),"conflicts").get(0).get("tcid"));
        db.update("update tch_course set tid=1 where tcid=102");
        db.update("insert into lesson_slot(tcid,wid,schid,room) values (101,1,1,'A101'),(101,1,2,'A101'),(102,1,1,'A101'),(102,1,2,'A101')");
        var actual=rows(overview.load(1),"conflicts");
        assertEquals(2,actual.size());
        assertTrue(actual.stream().allMatch(row->row.get("tcid").equals(101)));
        assertEquals(2,actual.stream().map(row->row.get("schname")).distinct().count());
    }
}
