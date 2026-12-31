package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.metrics.PerformanceMetrics;
import com.nsapi.niceschoolapi.service.TermService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

import static com.nsapi.niceschoolapi.academic.Insights.*;
import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Service
@Transactional(readOnly=true)
public class Operations {
    public record Demand(int cid,String name,int seats,int enrolled,int waiting,int interested,int shortage,
                         int pending,String roomType,int span) {}
    public record Suggestion(TeachingPlan.Request request,String group,String teacher,String room,int period) {}
    private final JdbcTemplate db;
    private final NamedParameterJdbcTemplate named;
    private final TermService terms;
    private final TeachingPlan plan;
    private final PerformanceMetrics metrics;
    public Operations(JdbcTemplate db,NamedParameterJdbcTemplate named,TermService terms,TeachingPlan plan,PerformanceMetrics metrics) {
        this.db=db;this.named=named;this.terms=terms;this.plan=plan;this.metrics=metrics;
    }

    // A student on the waitlist and the preference form still represents one request.
    private static final String REQUESTS="""
            with signals as (
                select sid,cid from seat_wait where live=1 and term_id=:term
                union
                select v.sid,o.cid from choice_vote v join choice_offering o on v.round_id=o.round_id and v.tcid=o.tcid
                  join choice_round r on r.round_id=v.round_id where r.state<>'CANCELLED' and r.term_id=:term
            ), unmet as (
                select q.sid,q.cid,s.classid from signals q join student s on q.sid=s.sid
                where s.is_del=0 and s.stustate=0 and not exists(select 1 from stu_course sc
                   where sc.term_id=:term and sc.sid=q.sid and sc.cid=q.cid and sc.is_del=0)
            )
            """;

    List<Demand> demand(int term) {
        return named.query(REQUESTS+"""
                , supply as (
                    select c.cid,c.cname,sum(coalesce(q.capacity,0))+
                        max(case when tc.task_id is null then c.cmaxcount else 0 end) seats,
                        coalesce(max(q.room_type),'普通教室') room_type,coalesce(max(q.span_count),1) span_len
                    from tch_course tc join course c on c.cid=tc.cid and c.cstate=0 and c.is_del=0
                    join teacher t on t.tid=tc.tid and t.tchstate=0 and t.is_del=0
                    left join teaching_task q on q.task_id=tc.task_id
                    where tc.term_id=:term and tc.is_del=0 group by c.cid,c.cname
                ), counts as (
                    select cid,count(*) n from stu_course where term_id=:term and is_del=0 group by cid
                ), need as (select cid,count(*) n from unmet group by cid),
                waiting as (select cid,count(*) n from seat_wait where live=1 and term_id=:term group by cid),
                draft as (select cid,sum(capacity) n from teaching_task where term_id=:term and state='DRAFT' group by cid)
                select s.*,coalesce(c.n,0) enrolled,coalesce(w.n,0) queue_size,coalesce(u.n,0) extra,
                    greatest(0,coalesce(c.n,0)+coalesce(u.n,0)-s.seats) shortage,coalesce(d.n,0) pending
                from supply s left join counts c on c.cid=s.cid left join need u on u.cid=s.cid
                left join waiting w on w.cid=s.cid left join draft d on d.cid=s.cid
                order by shortage desc,extra desc,enrolled desc,s.cid
                """,Map.of("term",term),(r,i)->new Demand(r.getInt("cid"),r.getString("cname"),r.getInt("seats"),
                r.getInt("enrolled"),r.getInt("queue_size"),r.getInt("enrolled")+r.getInt("extra"),
                r.getInt("shortage"),r.getInt("pending"),r.getString("room_type"),r.getInt("span_len")));
    }

    public Map<String,Object> board() {
        var term=terms.current();
        var demand=demand(term.id());
        long filled=demand.stream().mapToLong(Demand::enrolled).sum();
        long requested=demand.stream().mapToLong(Demand::interested).sum();
        long waiting=demand.stream().mapToLong(Demand::waiting).sum();
        var metricsData=metrics.snapshot();
        var result=new LinkedHashMap<String,Object>();
        result.put("term",term);
        result.put("rows",demand);
        result.put("enrolled",filled);
        result.put("requested",requested);
        result.put("waiting",waiting);
        result.put("shortage",demand.stream().mapToLong(Demand::shortage).sum());
        result.put("database",metricsData.get("datasource"));
        result.put("phases",metricsData.get("phases"));
        result.put("requests",metricsData.get("requests"));
        return result;
    }
    private Series bars(String title,String unit,String caption,String query,Object... params) {
        return new Series(title,unit,"bar",db.query(query,(r,i)->new Bar(r.getString(1),r.getBigDecimal(2)),params),caption);
    }
    public List<Series> charts(int week) {
        int term=terms.current().id();
        require(week>0 && week<=32,"教学周须在 1 至 32 之间");
        var items=new ArrayList<Series>();
        items.add(bars("年级分布","人","在读学生按年级名称汇总","""
                select g.gname,count(*) from grade g join classinfo b on b.gid=g.gid
                join student s on s.classid=b.classid where s.stustate=0 and s.is_del=0 group by g.gname order by g.gname limit 16
                """));
        items.add(bars("学籍变动","次","本学期已通过的申请","""
                select case case_type when 'TRANSFER' then '转专业或转班' when 'SUSPEND' then '休学' else '复学' end,count(*)
                from academic_case where term_id=? and state='APPROVED' and case_type in ('TRANSFER','SUSPEND','RESUME')
                group by case_type
                """,term));
        items.add(bars("教师周课时","节","第 "+week+" 周课时最多的 12 名任课教师","""
                select t.tname,count(*) from academic_slot a join teacher t on t.tid=a.tid
                where a.term_id=? and a.is_del=0 and ? between a.first_week and a.last_week
                and (a.parity=0 or mod(?,2)=mod(a.parity,2)) group by a.tid,t.tname order by 2 desc,t.tname limit 12
                """,term,week,week));
        items.add(bars("教室利用率","%","含教室借用，每周按 84 个时段估算","""
                select r.name,round(100*count(distinct slots.wid,slots.schid)/84,1)
                from teaching_room r left join (
                  select room,wid,schid from academic_slot where is_del=0 and term_id=? and ? between first_week and last_week
                  and (parity=0 or mod(?,2)=mod(parity,2)) union all
                  select room,wid,schid from room_booking where term_id=? and week_no=?
                ) slots on slots.room=r.name where r.enabled=1 group by r.name order by 2 desc,r.name limit 12
                """,term,week,week,term,week));
        items.add(bars("考务安排","人次","当前学期按有效考试的考生人数统计","""
                select case e.exam_kind when 'REGULAR' then '正常考试' when 'RETAKE' then '重修考试'
                  when 'MAKEUP' then '补考' else '缓考' end,count(*)
                from exam_session e join exam_seat s on s.exam_id=e.exam_id
                where e.term_id=? and e.active=1 and s.attendance='ASSIGNED' group by e.exam_kind
                """,term));
        items.add(bars("学院课程通过率","%","本学期已发布的常规成绩，按个人及格线统计","""
                select d.dname,round(sum(e.sumexam>=coalesce(cu.pass_mark,60))*100/count(*),1)
                from stu_exam e join stu_course s on s.scid=e.scid and e.sid=s.sid join course c on c.cid=s.cid
                join department d on d.did=c.did left join student_curriculum p on p.sid=s.sid
                left join curriculum cu on cu.plan_id=p.plan_id
                where e.publication='PUBLISHED' and e.is_del=0 and s.is_del=0 and s.term_id=? and e.sumexam is not null
                group by d.did,d.dname order by 2 limit 20
                """,term));
        items.add(bars("补考安排比例","%","本学期安排补考的学生数占课程已选人数的比例，按课程去重","""
                select c.cname,round(100*count(distinct x.sid)/count(distinct s.sid),1)
                from stu_course s join course c on c.cid=s.cid
                left join exam_session e on e.tcid=s.tcid and e.term_id=s.term_id and e.active=1 and e.exam_kind='MAKEUP'
                left join exam_seat x on x.exam_id=e.exam_id and x.sid=s.sid and x.attendance='ASSIGNED'
                where s.term_id=? and s.is_del=0 group by c.cid,c.cname order by 2 desc,c.cid limit 15
                """,term));
        items.add(bars("毕业审核达标率","%","本学期最新预审达标人数占已预审人数的比例","""
                select d.dname,round(avg(r.eligible)*100,1)
                from degree_review r join student s on s.sid=r.sid join classinfo b on b.classid=s.classid
                join grade g on g.gid=b.gid join major m on m.mid=g.mid join department d on d.did=m.did
                where r.review_id in (select max(review_id) from degree_review where term_id=? group by sid)
                group by d.did,d.dname order by 2 desc limit 20
                """,term));
        items.add(bars("毕业学分缺口","学分","本学期每名学生最新预审，按培养方案计算平均缺口","""
                select d.dname,round(avg(greatest(0,c.min_credits-r.earned)),1)
                from degree_review r join curriculum c on r.plan_id=c.plan_id join grade g on g.gid=c.gid
                join major m on m.mid=g.mid join department d on d.did=m.did
                where r.review_id in (select max(review_id) from degree_review where term_id=? group by sid)
                group by d.did,d.dname order by 2 desc limit 20
                """,term));
        return items;
    }

    public List<TeachingPlan.Room> free(int week,int day,int period) {
        require(week>=1 && week<=32 && day>=1 && day<=7 && period>=1 && period<=12,"时段无效");
        var busy=plan.busy(terms.current().id());
        return plan.rooms().stream().filter(r->r.enabled() && busy.stream().noneMatch(b->r.name().equalsIgnoreCase(b.room())
                && b.day()==day && b.period()==period && TeachingPlan.intersects(week,week,0,b.firstWeek(),b.lastWeek(),b.parity()))).toList();
    }

    public List<Suggestion> suggest(int cid) {
        int term=terms.current().id();
        var d=demand(term).stream().filter(row->row.cid==cid).findFirst().orElse(null);
        require(d!=null && d.shortage>d.pending,"当前没有超出已计划容量的需求");
        var groups=named.query(REQUESTS+"""
                select b.classid,b.classname from unmet u join classinfo b on u.classid=b.classid and b.is_del=0
                where u.cid=:cid group by b.classid,b.classname order by count(*) desc,b.classid limit 1
                """,Map.of("term",term,"cid",cid),(r,i)->new Academics.Choice(r.getInt(1),r.getString(2)));
        require(!groups.isEmpty(),"没有可归属的需求班级");
        var group=groups.get(0);
        var teachers=dataTeachers(term,cid);
        var rooms=plan.rooms().stream().filter(r->r.enabled() && r.type().equals(d.roomType))
                .sorted(Comparator.comparingInt((TeachingPlan.Room r)->-Math.min(r.capacity(),d.shortage-d.pending))
                        .thenComparingInt(TeachingPlan.Room::capacity)).toList();
        var busy=plan.busy(term);
        List<Suggestion> result=new ArrayList<>();
        for (var teacher:teachers) {
            boolean found=false;
            for (int day=1;day<=5 && !found;day++) for (int p=1;p+d.span-1<=10 && !found;p++) {
                for (var room:rooms) {
                    boolean taken=false;
                    for (var b:busy) {
                        if (b.day()==day && b.period()>=p && b.period()<p+d.span &&
                                (teacher.id()==b.tid() || group.id()==b.classid() || room.name().equalsIgnoreCase(b.room()))) {
                            taken=true;
                            break;
                        }
                    }
                    if (!taken) {
                        var request=new TeachingPlan.Request(term,cid,teacher.id(),group.id(),
                                Math.min(room.capacity(),d.shortage-d.pending),true,1,16,0,d.span,1,d.roomType,day);
                        result.add(new Suggestion(request,group.name(),teacher.name(),room.name(),p));
                        found=true;
                        break;
                    }
                }
            }
            if (result.size()==3) break;
        }
        return result;
    }

    private List<Academics.Choice> dataTeachers(int term,int cid) {
        return db.query("""
                select distinct t.tid,t.tname from teacher t join tch_course tc on tc.tid=t.tid
                where t.tchstate=0 and t.is_del=0 and tc.cid=? and tc.term_id=? and tc.is_del=0 order by t.tid
                """,(r,i)->new Academics.Choice(r.getInt(1),r.getString(2)),cid,term);
    }
}
