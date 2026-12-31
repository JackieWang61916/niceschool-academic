package com.nsapi.niceschoolapi.academic;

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

    private final TranscriptReader transcripts;
    private final CurriculumService plans;

    public CreditLedger(TranscriptReader transcripts,CurriculumService plans) {
        this.transcripts=transcripts;
        this.plans=plans;
    }

    public List<Attempt> attempts(int sid) {
        return TranscriptReader.attempts(transcripts.published(List.of(sid)).getOrDefault(sid,List.of()));
    }

    private static Map<Integer,Attempt> passed(CurriculumService.Plan plan,List<Attempt> rows,List<Attempt> recognized) {
        var mark=plan==null ? BigDecimal.valueOf(60) : plan.passMark();
        Map<Integer,Attempt> passed=new LinkedHashMap<>();
        for (var row:rows) {
            if (row.score().compareTo(mark)>=0) passed.putIfAbsent(row.cid(),row);
        }
        for (var row:recognized) passed.putIfAbsent(row.cid(),row);
        return passed;
    }

    public Set<Integer> completed(int sid) {
        var rules=plans.requirementsFor(List.of(sid)).get(sid);
        var plan=rules==null?null:rules.detail().plan();
        var recognized=transcripts.recognized(List.of(sid)).getOrDefault(sid,List.of());
        Set<Integer> ids=new HashSet<>(passed(plan,attempts(sid),recognized).keySet());
        if (rules!=null) {
            for (var unit:rules.detail().units()) {
                if (unit.substitute()!=null && ids.contains(unit.substitute())) ids.add(unit.cid());
            }
        }
        return ids;
    }

    public Progress progress(int sid) {
        return read(List.of(sid)).progress(sid);
    }

    record Records(Map<Integer,CurriculumService.Requirements> rules,
                   Map<Integer,List<TranscriptReader.Entry>> published,
                   Map<Integer,List<Attempt>> recognized,
                   Map<Integer,Map<Integer,BigDecimal>> current) {
        List<TranscriptReader.Entry> marks(int sid) { return published.getOrDefault(sid,List.of()); }

        Progress progress(int sid) {
            return calculate(rules.get(sid),TranscriptReader.attempts(marks(sid)),
                    recognized.getOrDefault(sid,List.of()),current.getOrDefault(sid,Collections.emptyMap()));
        }
    }

    Records read(Collection<Integer> students) {
        return new Records(plans.requirementsFor(students),transcripts.published(students),
                transcripts.recognized(students),transcripts.current(students));
    }

    private static Progress calculate(CurriculumService.Requirements rules,List<Attempt> rows,
                                      List<Attempt> recognized,Map<Integer,BigDecimal> taking) {
        var plan=rules==null?null:rules.detail().plan();
        var passed=passed(plan,rows,recognized);
        var active=taking.values().stream().reduce(ZERO,BigDecimal::add);
        List<Course> courses=new ArrayList<>();
        List<Module> modules=new ArrayList<>();
        List<String> gaps=new ArrayList<>();
        Map<String,BigDecimal> earned=new LinkedHashMap<>();
        if (plan==null) gaps.add("暂未分配培养方案，请联系教务老师");
        else {
            var detail=rules.detail();
            var titles=rules.titles();
            var targets=rules.targets();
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
        var result=average(rows,plan);
        if (plan!=null && plan.minGpa().signum()>0 && (result.gpa()==null || result.gpa().compareTo(plan.minGpa())<0))
            gaps.add("平均绩点未达到 "+display(plan.minGpa()));
        return new Progress(plan,total,active,other,modules,courses,gaps,gaps.isEmpty(),result);
    }

    public record Estimate(int cid,BigDecimal score) {}

    /** Simulate one additional published attempt per course. Existing attempts and transcript stay immutable. */
    public Progress forecast(int sid,List<Estimate> input) {
        com.nsapi.niceschoolapi.common.exception.WorkflowException.require(input!=null && !input.isEmpty()
                && input.size()<=12 && input.stream().noneMatch(Objects::isNull)
                && input.stream().map(Estimate::cid).distinct().count()==input.size(),"请选择 1 至 12 门不同课程");
        var records=read(List.of(sid));
        var baseline=records.progress(sid);
        Map<Integer,Course> options=new HashMap<>();
        for (var c:baseline.courses()) options.put(c.cid(),c);
        var taking=new HashMap<>(records.current().getOrDefault(sid,Map.of()));
        var attempts=new ArrayList<>(TranscriptReader.attempts(records.marks(sid)));
        for (var guess:input) {
            var c=options.get(guess.cid());
            com.nsapi.niceschoolapi.common.exception.WorkflowException.require(c!=null &&
                    !"已认定".equals(c.state()) && !"替代修读".equals(c.state()),"请从个人学业报告选择可计分课程");
            BigDecimal score=Academics.amount(guess.score(),100,"预计成绩");
            var credit=taking.getOrDefault(c.cid(),c.credit());
            attempts.add(new Attempt(c.cid(),c.title(),credit,score,false));
            taking.remove(c.cid());
        }
        return calculate(records.rules().get(sid),attempts,records.recognized().getOrDefault(sid,List.of()),taking);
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
