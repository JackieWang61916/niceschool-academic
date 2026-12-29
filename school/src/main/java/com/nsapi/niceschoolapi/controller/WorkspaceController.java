package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.common.metrics.PerformanceMetrics;
import com.nsapi.niceschoolapi.service.ActivityService;
import com.nsapi.niceschoolapi.service.TermService;
import com.nsapi.niceschoolapi.service.TimetableService;
import org.apache.shiro.SecurityUtils;
import org.apache.shiro.authz.UnauthorizedException;
import org.apache.shiro.authz.annotation.RequiresAuthentication;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiresAuthentication
public class WorkspaceController {
    private final JdbcTemplate db;
    private final ActivityService activity;
    private final TermService terms;
    private final TimetableService schedule;
    private final PerformanceMetrics metrics;

    public WorkspaceController(JdbcTemplate db, TermService terms, TimetableService schedule, PerformanceMetrics metrics, ActivityService activity) {
        this.activity = activity;
        this.db = db;
        this.terms = terms;
        this.schedule = schedule;
        this.metrics = metrics;
    }

    @GetMapping("/workspace")
    @Transactional(readOnly = true)
    public Map<String,Object> workspace(@RequestParam String role) {
        if (!SchoolRoles.isBuiltIn(role) || !SecurityUtils.getSubject().hasRole(role)) throw new UnauthorizedException();
        var term = terms.current();
        String login = MySysUser.loginName();
        var result = new LinkedHashMap<String,Object>();
        result.put("term", term);
        result.put("today", LocalDate.now(ZoneId.of("Asia/Shanghai")).getDayOfWeek().getValue());
        switch (role) {
            case SchoolRoles.STUDENT -> student(result, term.id(), login);
            case SchoolRoles.TEACHER -> teacher(result, term.id(), login);
            case SchoolRoles.ADMIN -> admin(result, term.id());
        }
        return result;
    }

    private void student(Map<String,Object> out, int term, String login) {
        out.put("slots", schedule.forStudent(term, login));
        out.put("stats", db.queryForMap("""
                select count(*) courses,coalesce(sum(coalesce(v.credit,c.ccredit)),0) credits,
                   count(distinct case when t.tid is not null and er.erid is null then t.tid end) pending,
                   count(case when tc.tcid is null then 1 end) unassigned
                from student s join stu_course sc on sc.sid=s.sid and sc.is_del=0
                join course c on c.cid=sc.cid left join course_version v on v.cid=sc.cid and v.edition=sc.edition
                left join tch_course tc on tc.tcid=sc.tcid and tc.is_del=0
                left join teacher t on t.tid=tc.tid and t.is_del=0 and t.tchstate=0
                left join evaluate_record er on er.stuid=s.stuid and er.tchid=t.tchid and er.is_del=0 and er.term_id=sc.term_id
                where s.stuid=? and s.is_del=0 and sc.term_id=?
                """, login,term));
        out.put("recent", db.queryForList("""
                select c.cname,e.sumexam,e.stime from stu_exam e join student s on s.sid=e.sid
                join stu_course sc on sc.scid=e.scid and sc.sid=e.sid join course c on c.cid=sc.cid
                where s.stuid=? and s.is_del=0 and sc.is_del=0 and e.is_del=0 and e.publication='PUBLISHED'
                  and sc.term_id=? order by e.seid desc limit 5
                """,login,term));
    }

    private void teacher(Map<String,Object> out, int term, String login) {
        out.put("slots", schedule.forTeacher(term, login));
        out.put("drafts",db.queryForList("""
                select d.tcid,d.stime,c.cname,count(*) as total
                from grade_draft d join teacher t on d.tid=t.tid and t.is_del=0 and t.tchstate=0
                join tch_course tc on tc.tcid=d.tcid and tc.term_id=d.term_id and tc.tid=t.tid and tc.is_del=0
                join course c on c.cid=tc.cid join stu_course sc on sc.scid=d.scid and sc.tcid=d.tcid
                where t.tchid=? and d.term_id=? and sc.is_del=0 and (d.normal_text<>'' or d.exam_text<>'')
                group by d.tcid,d.stime,c.cname order by max(d.updated_at) desc
                """,login,term));
        out.put("progress", db.queryForList("""
                select tc.tcid,tc.cid,c.cname, count(sc.scid) total, count(done.scid) recorded
                from teacher t join tch_course tc on tc.tid=t.tid and tc.is_del=0
                join course c on c.cid=tc.cid
                left join stu_course sc on sc.tcid=tc.tcid and sc.term_id=tc.term_id and sc.is_del=0
                    and exists(select 1 from student s where s.sid=sc.sid and s.stustate=0 and s.is_del=0)
                left join (select distinct scid from stu_exam where is_del=0) done on done.scid=sc.scid
                where t.tchid=? and tc.term_id=? and t.is_del=0 and t.tchstate=0
                group by tc.tcid,tc.cid,c.cname order by tc.tcid
                """, login,term));
        out.put("stats", db.queryForMap("""
                select coalesce(sum(e.pcount),0) ratings,round(sum(e.exam)/nullif(sum(e.pcount),0),2) average
                from tch_exam e join teacher t on t.tid=e.tid
                where t.tchid=? and e.term_id=? and e.is_del=0 and t.is_del=0
                """,login,term));
    }

    private void admin(Map<String,Object> out, int term) {
        out.put("pendingReviews",db.queryForObject("""
                select count(*) from stu_exam e left join grade_correction g on g.seid=e.seid
                where e.is_del=0 and (e.publication='SUBMITTED' or g.seid is not null)
                """,Long.class));
        out.put("activity",activity.recent());
        out.put("stats", db.queryForMap("""
                select (select count(*) from student where is_del=0) students,
                  (select count(*) from teacher where is_del=0) teachers,
                  (select count(*) from course where is_del=0) courses,
                  (select count(*) from classinfo where is_del=0) classes,
                  (select count(*) from stu_course sc left join tch_course tc on tc.tcid=sc.tcid and tc.is_del=0
                     where sc.term_id=? and sc.is_del=0 and tc.tcid is null) unassigned
                """,term));
        out.put("issues", db.queryForList("""
                select c.cid, c.cname, case when coalesce(s.shared_cnt,0)>c.cmaxcount then '容量不足'
                    when coalesce(s.taken,0)<>c.cselcount then '人数不一致' else '待排课' end reason
                from course c left join (select sc.cid,count(*) taken,
                    sum(case when t.task_id is null then 1 else 0 end) shared_cnt from stu_course sc
                    left join tch_course t on t.tcid=sc.tcid where sc.term_id=? and sc.is_del=0 group by sc.cid) s on s.cid=c.cid
                where c.is_del=0 and (coalesce(s.shared_cnt,0)>c.cmaxcount or coalesce(s.taken,0)<>c.cselcount
                  or (c.cstate=0 and not exists(select 1 from tch_course tc join teacher t on t.tid=tc.tid
                    where tc.cid=c.cid and tc.is_del=0 and tc.term_id=? and t.is_del=0 and t.tchstate=0)))
                order by c.cid limit 50
                """,term,term));
        out.put("conflicts", db.queryForList("""
                select distinct a.tid,a.tcid,ta.tname,ca.cname,w.wname,z.schname from overlapping_sections xref
                join academic_slot a on xref.left_section=a.tcid and a.wid=xref.wid and a.schid=xref.schid
                join academic_slot b on xref.right_section=b.tcid and b.wid=xref.wid and b.schid=xref.schid and a.tcid<b.tcid
                join teacher ta on ta.tid=a.tid join course ca on ca.cid=a.cid
                join weeks w on w.wid=a.wid join schedule z on z.schid=a.schid
                where a.is_del=0 and a.term_id=? and (a.tid=b.tid or (a.room is not null and a.room=b.room)
                   or exists(select 1 from tch_class x join tch_class y on x.classid=y.classid
                       where x.tcid=a.tcid and y.tcid=b.tcid and x.is_del=0 and y.is_del=0))
                limit 50
                """,term));
        out.put("database", metrics.snapshot().get("datasource"));
    }

    @GetMapping("/schedule")
    @RequiresRoles(SchoolRoles.ADMIN)
    public List<Map<String,Object>> slots(@RequestParam(required=false) Integer tid, @RequestParam(required=false) Integer classid) {
        int term = terms.current().id();
        if (classid != null) return schedule.byClass(term, classid);
        return tid == null ? List.of() : schedule.byTeacher(term, tid);
    }
}
