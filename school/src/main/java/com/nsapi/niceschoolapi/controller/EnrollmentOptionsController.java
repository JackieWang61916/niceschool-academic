package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.service.TermService;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/enrollments")
@RequiresRoles(SchoolRoles.ADMIN)
public class EnrollmentOptionsController {
    private final JdbcTemplate db;
    private final TermService terms;

    public EnrollmentOptionsController(JdbcTemplate db, TermService terms) {
        this.db = db;
        this.terms = terms;
    }

    @GetMapping("/options")
    public List<Map<String, Object>> eligible(@RequestParam int sid) {
        return db.queryForList("""
                select distinct tc.tcid,c.cid,c.cname,t.tname,concat(w.wname,z.schname) slot,tc.room
                from student s join tch_course tc on tc.is_del=0 and tc.term_id=?
                join course c on c.cid=tc.cid and c.cstate=0 and c.is_del=0
                join teacher t on t.tid=tc.tid and t.tchstate=0 and t.is_del=0
                join tch_class cl on cl.tcid=tc.tcid and cl.tid=t.tid and cl.is_del=0
                join weeks w on w.wid=tc.wid join schedule z on z.schid=tc.schid
                where s.sid=? and s.stustate=0 and s.is_del=0 and (cl.classid=s.classid or tc.open_to_all=1)
                order by c.cid,tc.tcid
                """, terms.current().id(), sid);
    }

    @GetMapping("/impact")
    public Map<String, Object> impact(@RequestParam String stuid) {
        return db.queryForMap("""
                select s.stuid,s.sname,ci.classname,
                (select count(*) from stu_course sc where sc.sid=s.sid and sc.is_del=0) courses,
                (select count(*) from stu_exam e where e.sid=s.sid and e.is_del=0) grades,
                (select count(*) from evaluate_record er where er.stuid=s.stuid and er.is_del=0) evaluations
                from student s join classinfo ci on ci.classid=s.classid where s.stuid=? and s.is_del=0
                """, stuid);
    }
}
