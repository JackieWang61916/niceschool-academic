package com.nsapi.niceschoolapi.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Map;

@Service
public class TimetableService {
    private final JdbcTemplate db;

    public TimetableService(JdbcTemplate db) { this.db = db; }

    private static final String SLOTS = """
            select distinct tc.tcid,tc.cid,tc.tid,tc.wid,tc.schid,tc.room,tc.open_to_all as openToAll,
              ci.gid,tc.task_id as taskId,tc.first_week as firstWeek,tc.last_week as lastWeek,tc.parity,tc.term_id as termId,c.cname,c.ccredit,t.tname,w.wname,z.schname,z.summer,z.winter,
              cl.classid,cl.tcsid,ci.classname,g.mid,m.did
            from academic_slot tc join teacher t on t.tid=tc.tid
            join course c on c.cid=tc.cid join weeks w on w.wid=tc.wid join schedule z on z.schid=tc.schid
            join tch_class cl on cl.tcid=tc.tcid and cl.tid=tc.tid and cl.is_del=0
            join classinfo ci on ci.classid=cl.classid join grade g on g.gid=ci.gid join major m on m.mid=g.mid
            where tc.term_id=? and tc.is_del=0 and t.is_del=0 and t.tchstate=0 and c.is_del=0
            """;
    private static final String ORDER = " order by tc.wid,tc.schid,tc.tcid,cl.classid";

    public List<Map<String,Object>> forTeacher(int term, String login) {
        return db.queryForList(SLOTS + " and t.tchid=?" + ORDER, term, login);
    }
    public List<Map<String,Object>> forStudent(int term, String login) {
        return db.queryForList(SLOTS + """
                and exists(select 1 from stu_course sc join student s on s.sid=sc.sid
                    where sc.tcid=tc.tcid and sc.cid=tc.cid and sc.term_id=tc.term_id and sc.is_del=0
                    and s.stuid=? and s.is_del=0)
                and cl.tcsid=(select min(link.tcsid) from tch_class link where link.tcid=tc.tcid and link.is_del=0)
                """ + ORDER, term, login);
    }
    public List<Map<String,Object>> byTeacher(int term, int tid) {
        return db.queryForList(SLOTS + " and t.tid=?" + ORDER, term, tid);
    }
    public List<Map<String,Object>> byClass(int term, int classId) {
        return db.queryForList(SLOTS + " and cl.classid=?" + ORDER, term, classId);
    }
}
