package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.service.AdminOverview;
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
    private final AdminOverview overview;
    private final TermService terms;
    private final TimetableService schedule;

    public WorkspaceController(JdbcTemplate db, TermService terms, TimetableService schedule, AdminOverview overview) {
        this.overview = overview;
        this.db = db;
        this.terms = terms;
        this.schedule = schedule;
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
            case SchoolRoles.ADMIN -> result.putAll(overview.load(term.id()));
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

    @GetMapping("/schedule")
    @RequiresRoles(SchoolRoles.ADMIN)
    public List<Map<String,Object>> slots(@RequestParam(required=false) Integer tid, @RequestParam(required=false) Integer classid) {
        int term = terms.current().id();
        if (classid != null) return schedule.byClass(term, classid);
        return tid == null ? List.of() : schedule.byTeacher(term, tid);
    }
}
