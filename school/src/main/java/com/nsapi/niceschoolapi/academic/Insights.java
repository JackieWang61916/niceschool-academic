package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.service.TermService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@Transactional(readOnly=true)
public class Insights {
    public record Bar(String name,BigDecimal value) {}
    public record Series(String title,String unit,String type,List<Bar> values,String caption) {}
    private final JdbcTemplate db;
    private final Academics data;
    private final TermService terms;

    public Insights(JdbcTemplate db, Academics data,TermService terms) {
        this.db=db; this.data=data; this.terms=terms;
    }

    private List<Bar> rows(String sql,Object... params) {
        return db.query(sql,(r,i)->new Bar(r.getString(1),r.getBigDecimal(2)),params);
    }

    public List<Series> charts(String role,String login) {
        boolean student="student".equals(role);
        boolean staff="teacher".equals(role);
        Integer sid=student?data.student(login):null;
        Integer tid=staff?data.teacher(login):null;
        var term=terms.current();
        List<Series> result=new ArrayList<>();
        if (!student && !staff) {
            result.add(new Series("各学院在读人数","人","bar",rows("""
                    select d.dname,count(*) from student s join classinfo b on b.classid=s.classid
                    join grade g on b.gid=g.gid join major m on m.mid=g.mid join department d on m.did=d.did
                    where s.is_del=0 and s.stustate=0 group by d.did,d.dname order by count(*) desc limit 20
                    """),"注册学籍学生 · 人数最多的 20 个学院"));
            result.add(new Series("选课热度","人","bar",rows("""
                    select c.cname,count(*) from course c join stu_course s on s.cid=c.cid
                    where s.term_id=? and s.is_del=0 group by c.cid,c.cname order by count(*) desc,c.cid limit 12
                    """,term.id()),term.name()+" · 已选人数最多的 12 门课程"));
            var today=LocalDate.now(ZoneId.of("Asia/Shanghai"));
            var start=term.start();
            int week=start==null?1:1+(int)ChronoUnit.WEEKS.between(start.minusDays(start.getDayOfWeek().getValue()-1),today);
            result.add(new Series("教室周使用率","%","bar",rows("""
                    select r.name,round(100*count(distinct s.wid,s.schid)/84,1)
                    from teaching_room r left join academic_slot s on s.room=r.name and s.term_id=? and s.is_del=0
                    and s.first_week<=? and s.last_week>=? and (s.parity=0 or mod(s.parity,2)=mod(?,2))
                    where r.enabled=1 group by r.name order by 2 desc,r.name limit 12
                    """,term.id(),week,week,week),"第 "+week+" 周 · 已排节次占全周 84 节的比例"));
            result.add(new Series("毕业审核进度","人","bar",rows("""
                    select case h.state when 'READY' then '待终审' when 'APPROVED' then '终审通过'
                    when 'ARCHIVED' then '已归档' when 'RETURNED' then '已退回' else '待补齐' end,count(*)
                    from degree_review h join (select sid,max(review_id) id from degree_review group by sid) m on m.id=h.review_id
                    group by h.state
                    """),"每位学生只统计最近一次审核"));
        }
        // Scope follows the persisted teaching relationship, never a caller-supplied pupil or teacher ID.
        String source="""
                from published_attempt p join academic_term a on a.term_id=p.term_id
                join stu_course sc on p.scid=sc.scid left join tch_course t on p.tcid=t.tcid
                left join student_curriculum sp on sp.sid=p.sid left join curriculum cr on cr.plan_id=sp.plan_id
                where (? is null or p.sid=?) and (? is null or t.tid=?)
                """;
        result.add(new Series("历学期成绩均分","分","line",rows("select a.name,round(avg(p.score),2) "+source+
                " group by a.term_id,a.name,a.starts_on order by a.starts_on,a.term_id",sid,sid,tid,tid),
                "按已发布修读记录统计，含补缓考，不折算绩点"));
        result.add(new Series("历学期不及格率","%","line",rows("""
                select a.name,round(100*sum(case when p.score<coalesce(cr.pass_mark,60) then 1 else 0 end)/count(*),2)
                """+source+" group by a.term_id,a.name,a.starts_on order by a.starts_on,a.term_id",sid,sid,tid,tid),
                "依据个人培养方案及格线，未分配方案时采用 60 分"));
        result.add(new Series("成绩分布","条","bar",rows("""
                select case when p.score<60 then '0–59' when p.score<70 then '60–69'
                when p.score<80 then '70–79' when p.score<90 then '80–89' else '90–100' end band,count(*)
                """+source+" and p.term_id=? group by band order by min(p.score)",sid,sid,tid,tid,term.id()),
                term.name()+" · 按区间下限分组"));
        if (!student) {
            result.add(new Series("教学班平均分","分","bar",rows("""
                    select concat(p.title,' #',p.tcid),round(avg(p.score),2)
                    """+source+" and p.term_id=? and p.tcid is not null group by p.title,p.tcid order by p.tcid limit 20",
                    sid,sid,tid,tid,term.id()),term.name()+" · 按教学班比较已发布成绩"));
            result.add(new Series("教学评价趋势","分","line",rows("""
                    select a.name,round(sum(e.exam)/nullif(sum(e.pcount),0),2)
                    from tch_exam e join academic_term a on e.term_id=a.term_id
                    where e.is_del=0 and e.pcount>0 and (? is null or e.tid=?)
                    group by a.term_id,a.name,a.starts_on order by a.starts_on,a.term_id
                    """,tid,tid),"按实际参评人数加权，未参评学期不参与计算"));
        } else {
            result.add(new Series("各学期已选学分","学分","bar",rows("""
                    select a.name,sum(coalesce(v.credit,c.ccredit)) from stu_course s join course c on c.cid=s.cid
                    join academic_term a on a.term_id=s.term_id left join course_version v on v.cid=s.cid and v.edition=s.edition
                    where s.sid=? and s.is_del=0 group by a.term_id,a.name,a.starts_on order by a.starts_on,a.term_id
                    """,sid),"含在修和重修学分，最终认定见我的学业"));
        }
        return result;
    }
}
