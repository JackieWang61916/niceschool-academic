package com.nsapi.niceschoolapi.academic;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

import static java.math.BigDecimal.ZERO;

/** A transcript is derived, never a counter. Only published attempts or approved recognitions earn credit. */
@Service
@Transactional(readOnly=true)
public class CreditLedger {
    public record Attempt(int cid,String title,BigDecimal credit,BigDecimal score,boolean recognized) {}
    public record Module(String name, BigDecimal required, BigDecimal earned) {}
    public record Course(int cid,String title,String module,int semester,boolean required,
                         BigDecimal credit,BigDecimal earned,String state,String source,String prerequisite) {}
    public record Average(BigDecimal gpa,BigDecimal weighted,int scale,String repeatRule,int attempts) {}
    public record Progress(CurriculumService.Plan plan, BigDecimal earned, BigDecimal inProgress,
                           BigDecimal outside, List<Module> modules, List<Course> courses,
                           List<String> gaps, boolean eligible, Average average) {}

    private final JdbcTemplate db;
    private final CurriculumService plans;

    public CreditLedger(JdbcTemplate db,CurriculumService plans) { this.db=db; this.plans=plans; }

    public List<Attempt> attempts(int sid) {
        var regular=db.query("""
                select sc.cid, coalesce(v.title,c.cname), coalesce(v.credit,c.ccredit), e.sumexam
                from stu_course sc join stu_exam e on sc.scid=e.scid and sc.sid=e.sid
                join course c on c.cid=sc.cid
                left join course_version v on v.cid=sc.cid and v.edition=sc.edition
                where sc.sid=? and sc.is_del=0 and e.is_del=0 and e.publication='PUBLISHED'
                  and e.sumexam is not null order by e.seid
                """,(r,i)->new Attempt(r.getInt(1),r.getString(2),r.getBigDecimal(3),r.getBigDecimal(4),false),sid);
        regular.addAll(db.query("""
                select sc.cid,coalesce(v.title,c.cname),coalesce(v.credit,c.ccredit),x.score
                from exam_seat x join exam_session e on e.exam_id=x.exam_id and e.active=1
                join stu_course sc on x.scid=sc.scid and sc.sid=x.sid and sc.is_del=0
                join course c on c.cid=sc.cid left join course_version v on v.cid=sc.cid and v.edition=sc.edition
                where x.sid=? and x.publication='PUBLISHED' and x.score is not null order by e.begins_at
                """,(r,i)->new Attempt(r.getInt(1),r.getString(2),r.getBigDecimal(3),r.getBigDecimal(4),false),sid));
        return regular;
    }

    private Map<Integer,Attempt> passed(int sid, CurriculumService.Plan plan,List<Attempt> rows) {
        var mark=plan==null ? BigDecimal.valueOf(60) : plan.passMark();
        Map<Integer,Attempt> passed=new LinkedHashMap<>();
        for (var row:rows) {
            if (row.score().compareTo(mark)>=0) passed.putIfAbsent(row.cid(),row);
        }
        db.query("""
                select a.cid,c.cname,a.credits from credit_recognition a join course c on c.cid=a.cid
                where a.sid=?
                """,r->{
            passed.putIfAbsent(r.getInt(1),new Attempt(r.getInt(1),r.getString(2),r.getBigDecimal(3),null,true));
        },sid);
        return passed;
    }

    public Set<Integer> completed(int sid) {
        var plan=plans.assigned(sid);
        Set<Integer> ids=new HashSet<>(passed(sid,plan,attempts(sid)).keySet());
        if (plan!=null) {
            for (var unit:plans.detail(plan.id()).units()) {
                if (unit.substitute()!=null && ids.contains(unit.substitute())) ids.add(unit.cid());
            }
        }
        return ids;
    }

    public Progress progress(int sid) {
        var plan=plans.assigned(sid);
        var rows=attempts(sid);
        var passed=passed(sid,plan,rows);
        Map<Integer,BigDecimal> taking=new LinkedHashMap<>();
        db.query("""
                select sc.cid,coalesce(v.credit,c.ccredit) from stu_course sc
                join course c on c.cid=sc.cid join academic_term t on t.term_id=sc.term_id and t.is_current=1
                left join course_version v on v.cid=sc.cid and v.edition=sc.edition
                where sc.sid=? and sc.is_del=0
                  and not exists (select 1 from exam_seat x join exam_session ex on ex.exam_id=x.exam_id
                      where x.scid=sc.scid and x.publication='PUBLISHED' and ex.active=1)
                  and not exists (select 1 from stu_exam e where e.scid=sc.scid and e.is_del=0 and e.publication='PUBLISHED')
                """,r->{ taking.put(r.getInt(1),r.getBigDecimal(2)); },sid);
        var active=taking.values().stream().reduce(ZERO,BigDecimal::add);
        List<Course> courses=new ArrayList<>();
        List<Module> modules=new ArrayList<>();
        List<String> gaps=new ArrayList<>();
        Map<String,BigDecimal> earned=new LinkedHashMap<>();
        if (plan==null) gaps.add("暂未分配培养方案，请联系教务老师");
        else {
            var detail=plans.detail(plan.id());
            Map<Integer,String> titles=new HashMap<>();
            Map<Integer,BigDecimal> targets=new HashMap<>();
            db.query("""
                    select i.cid,c.cname,i.planned_credit from curriculum_course i
                    join course c on c.cid=i.cid where i.plan_id=?
                    """,r->{titles.put(r.getInt(1),r.getString(2)); targets.put(r.getInt(1),r.getBigDecimal(3));},plan.id());
            for (var item:detail.units()) {
                int cid=item.cid();
                var outcome=passed.remove(cid);
                // Neither two attempts nor two equivalent courses can pay for the same requirement twice.
                var substitute=item.substitute()==null?null:passed.remove(item.substitute());
                if (outcome==null) outcome=substitute;
                String state=taking.containsKey(cid) || taking.containsKey(item.substitute()) ? "在修" : "未完成";
                String source="";
                BigDecimal value=ZERO;
                if (outcome!=null) {
                    value=outcome.credit();
                    state=outcome.recognized()?"已认定":"已通过";
                    source=outcome.title();
                    if (outcome.cid()!=cid) {
                        value=value.min(targets.get(cid));
                        state="替代修读";
                    }
                }
                if (item.required() && value.compareTo(targets.get(cid))<0)
                    gaps.add("必修课《"+titles.get(cid)+"》还差 "+display(targets.get(cid).subtract(value))+" 学分");
                earned.merge(item.module(),value,BigDecimal::add);
                courses.add(new Course(cid,titles.get(cid),item.module(),item.semester(),item.required(),
                        targets.get(cid),value,state,source,titles.get(item.prerequisite())));
            }
            for (var rule:detail.modules()) {
                var amount=earned.getOrDefault(rule.name(),ZERO);
                modules.add(new Module(rule.name(),rule.minimum(),amount));
                if (amount.compareTo(rule.minimum())<0)
                    gaps.add(rule.name()+"还差 "+display(rule.minimum().subtract(amount))+" 学分");
            }
        }
        BigDecimal other=passed.values().stream().map(Attempt::credit).reduce(ZERO,BigDecimal::add);
        BigDecimal total=earned.values().stream().reduce(other,BigDecimal::add);
        for (var row:passed.values()) {
            courses.add(new Course(row.cid(),row.title(),"其他课程",0,false,row.credit(),row.credit(),
                    row.recognized()?"已认定":"已通过",row.title(),null));
        }
        if (plan!=null && total.compareTo(plan.minimum())<0)
            gaps.add("总学分还差 "+display(plan.minimum().subtract(total))+" 学分");
        return new Progress(plan,total,active,other,modules,courses,gaps,gaps.isEmpty(),average(rows,plan));
    }

    static Average average(List<Attempt> input,CurriculumService.Plan plan) {
        String rule=plan==null?"BEST":plan.repeatRule();
        int scale=plan==null?4:plan.scale();
        BigDecimal pass=plan==null?BigDecimal.valueOf(60):plan.passMark();
        var rounding=java.math.RoundingMode.HALF_UP;
        Collection<Attempt> results=input;
        if ("BEST".equals(rule)) {
            Map<Integer,Attempt> best=new LinkedHashMap<>();
            for (Attempt row:input) best.merge(row.cid(),row,(a,b)->a.score().compareTo(b.score())>=0?a:b);
            results=best.values();
        }
        BigDecimal weight=ZERO,points=ZERO,total=ZERO;
        for (Attempt row:results) {
            BigDecimal score=row.score(),credit=row.credit();
            BigDecimal point=ZERO;
            if (score.compareTo(pass)>=0) {
                BigDecimal range=BigDecimal.valueOf(100).subtract(pass);
                point=range.signum()==0 ? BigDecimal.valueOf(scale) : BigDecimal.ONE.add(score.subtract(pass)
                        .multiply(BigDecimal.valueOf(scale-1)).divide(range,8,rounding));
            }
            weight=weight.add(credit);
            total=total.add(credit.multiply(score));
            points=points.add(credit.multiply(point));
        }
        return weight.signum()==0 ? new Average(null,null,scale,rule,0) :
                new Average(points.divide(weight,2,rounding),total.divide(weight,2,rounding),scale,rule,results.size());
    }

    private static String display(BigDecimal value) { return value.stripTrailingZeros().toPlainString(); }
}
