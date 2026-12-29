package com.nsapi.niceschoolapi.service;

import com.nsapi.niceschoolapi.common.metrics.PerformanceMetrics;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/** Read within the workspace transaction. All counts reflect that request's database snapshot. */
@Service
public class AdminOverview {
    // This prefix of idx_sc_section can be read without fetching every enrollment.
    // Handle null section IDs separately so an index lookup never re-reads the entire unassigned group.
    private static final String SECTIONS = """
            with sections as (
                select distinct term_id,tcid,is_del from stu_course where term_id=? and is_del=0 and tcid is not null
            )
            """;
    private final JdbcTemplate db;
    private final ActivityService activity;
    private final PerformanceMetrics metrics;

    public AdminOverview(JdbcTemplate db, ActivityService activity, PerformanceMetrics metrics) {
        this.db = db;
        this.activity = activity;
        this.metrics = metrics;
    }

    public Map<String,Object> load(int term) {
        var out = new LinkedHashMap<String,Object>();
        // grade_correction has one row per seid. Keep the two indexed counts disjoint.
        out.put("pendingReviews", db.queryForObject("""
                select (select count(*) from stu_exam where publication='SUBMITTED' and is_del=0)
                     + (select count(*) from grade_correction g join stu_exam e on e.seid=g.seid
                        where e.is_del=0 and e.publication<>'SUBMITTED')
                """, Long.class));
        out.put("activity", activity.recent());
        out.put("stats", db.queryForMap(SECTIONS+"""
                select (select count(*) from student where is_del=0) students,
                  (select count(*) from teacher where is_del=0) teachers,
                  (select count(*) from course where is_del=0) courses,
                  (select count(*) from classinfo where is_del=0) classes,
                  (select count(*) from sections s left join tch_course tc on tc.tcid=s.tcid and tc.is_del=0
                   join stu_course sc on sc.term_id=s.term_id and sc.tcid=s.tcid and sc.is_del=0
                   where tc.tcid is null)
                  + (select count(*) from stu_course where term_id=? and tcid is null and is_del=0) unassigned
                """,term,term));
        // Count all registrations from the course index. Fetch details only for shared seats.
        out.put("issues", db.queryForList(SECTIONS+"""
                , shared_enrollments as (
                    select sc.cid from sections s left join tch_course t on t.tcid=s.tcid
                    join stu_course sc on sc.term_id=s.term_id and sc.tcid=s.tcid and sc.is_del=0
                    where t.task_id is null
                    union all
                    select cid from stu_course where term_id=? and tcid is null and is_del=0
                ), shared_seats as (
                    select cid,count(*) shared_cnt from shared_enrollments group by cid
                ), totals as (
                    select cid,count(*) taken from stu_course where term_id=? and is_del=0 group by cid
                )
                select c.cid,c.cname,case
                  when coalesce(s.shared_cnt,0)>c.cmaxcount then '容量不足'
                  when coalesce(n.taken,0)<>c.cselcount then '人数不一致'
                  when c.cstate=0 and c.cid not in (
                    select tc.cid from tch_course tc join teacher staff on staff.tid=tc.tid
                    where tc.term_id=? and tc.is_del=0 and staff.is_del=0 and staff.tchstate=0 and tc.cid is not null
                  ) then '待排课' end reason
                from course c left join totals n on n.cid=c.cid left join shared_seats s on s.cid=c.cid
                where c.is_del=0 having reason is not null order by c.cid limit 50
                """,term,term,term,term));
        // Materialize only active slots and resource matches before expanding the week/parity view.
        out.put("conflicts", db.queryForList("""
                with slots as (
                    select distinct m.tid,m.tcid,m.cid,m.wid,m.schid,m.room,cl.classid
                    from academic_slot m left join tch_class cl on cl.tcid=m.tcid and cl.is_del=0
                    where m.term_id=? and m.is_del=0
                ), candidates as (
                    select distinct a.tid,a.tcid,a.cid,a.wid,a.schid,b.tcid as other_section
                    from slots a join slots b on a.wid=b.wid and a.schid=b.schid and a.tcid<b.tcid
                    where a.tid=b.tid or a.room=b.room or a.classid=b.classid
                )
                select distinct a.tid,a.tcid,ta.tname,ca.cname,w.wname,z.schname
                from candidates a join overlapping_sections xref
                  on xref.left_section=a.tcid and xref.right_section=a.other_section
                  and xref.wid=a.wid and xref.schid=a.schid
                join teacher ta on ta.tid=a.tid join course ca on ca.cid=a.cid
                join weeks w on w.wid=a.wid join schedule z on z.schid=a.schid
                limit 50
                """,term));
        out.put("database", metrics.datasource());
        return out;
    }
}
