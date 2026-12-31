package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.service.TermService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.util.*;
import java.math.BigDecimal;
import java.util.regex.Pattern;
import static com.nsapi.niceschoolapi.academic.Advisor.*;

/** Read-only business tools selected only after the caller's Shiro role is checked. */
@Service
public class AdvisorActions {
    private final Academics data;
    private final CreditLedger ledger;
    private final StudyPlanner planner;
    private final TermService terms;
    private final Operations operations;
    private final Insights insights;
    private final JdbcTemplate db;
    public AdvisorActions(Academics data,CreditLedger ledger,StudyPlanner planner,TermService terms,
                          Operations operations,Insights insights,JdbcTemplate db) {
        this.data=data;this.ledger=ledger;this.planner=planner;this.terms=terms;this.operations=operations;this.insights=insights;this.db=db;
    }
    private static final Pattern SCORE=Pattern.compile("(?<![0-9.])([0-9]{1,3}(?:[.][0-9]{1,2})?)\\s*分(?!学)");
    private static final Pattern GOAL=Pattern.compile("([0-9]{1,3}(?:[.][0-9]{1,2})?)\\s*学分");

    public Answer route(String login,String role,String question) {
        if ("admin".equals(role) && question.matches(".*(供需|扩班|名额缺口|增开).*")) {
            var rows=operations.demand(terms.current().id());
            List<String> lines=rows.stream().filter(d->d.shortage()>0).limit(10)
                    .map(d->d.name()+" · 需求 "+d.interested()+" 人，名额 "+d.seats()+" 个，缺口 "+d.shortage()+" 个，另有待排 "+d.pending()+" 个").toList();
            return Advisor.live("课程供需报告",lines.isEmpty()?"当前未发现容量缺口。":"请先核对志愿与候补需求，再到运行看板查看扩班建议。",
                    lines,"/home/operations","本学期选课与志愿汇总");
        }
        if ("teacher".equals(role) && question.matches(".*(成绩分析|成绩分布|教学班均分|教学分析).*")) {
            var lines=insights.charts("teacher",login).stream().filter(s->Set.of("教学班平均分","成绩分布").contains(s.title()))
                    .flatMap(s->s.values().stream().map(b->s.title()+" · "+b.name()+"　"+b.value()+s.unit())).toList();
            return Advisor.live("授课成绩分析",lines.isEmpty()?"本人授课范围内还没有已发布成绩。":"仅统计本人教学班的已发布记录。",
                    lines,"/home/insights","本人教学班成绩");
        }
        if (!"student".equals(role)) return null;
        if (question.matches(".*(起草|帮我申请|帮我填写|写一份|拟一份).*")) {
            String type=question.contains("复查") || question.contains("申诉")?"GRADE":question.contains("超学分")?"EXTRA":
                    question.contains("跨专业")?"CROSS":question.contains("延期毕业")?"DELAY":
                    question.contains("毕业复议")?"RECONSIDER":question.contains("特殊选课")?"SPECIAL":"";
            if (!type.isEmpty()) {
                String note=switch(type) {
                    case "GRADE" -> "申请核对课程成绩。希望复查的项目和理由为【请填写】，相关依据为【请填写】。";
                    case "DELAY" -> "因【请填写实际情况】申请本学期暂缓毕业，后续修读安排为【请填写】。";
                    case "RECONSIDER" -> "申请复议最近一次毕业预审，需核实的学分或课程记录为【请填写】。";
                    default -> "申请修读指定教学班，原因是【请填写】。已核对先修条件、上课时间和学分要求。";
                };
                return Advisor.live("申请草稿","请进入表单选择对象、补齐事实并自行确认。尚未提交。",List.of(note),
                        "/home/workflows?kind="+type,"办事大厅表单");
            }
            return Advisor.live("申请指引","请选择学籍事项，核对本人信息并填写申请理由。",List.of(),"/home/requests","学籍审批流程");
        }
        if (question.matches(".*(生成.*课表|选课方案|规划.*选课|帮我排课).*")) {
            int sid=data.student(login);
            var plan=ledger.progress(sid).plan();
            var goal=GOAL.matcher(question);
            BigDecimal target=goal.find()?new BigDecimal(goal.group(1)):plan==null?BigDecimal.valueOf(20):plan.limit();
            var preferences=new PersonalPlanSolver.Preferences(target,6,question.contains("避开早八")||question.contains("不要早八"),
                    question.contains("周五下午"));
            var result=planner.preview(login,new StudyPlanner.Request(new StudyPlanner.Cart(terms.current().id(),List.of()),preferences));
            var plans=(List<?>)result.get("plans");
            var lines=plans.stream().map(PersonalPlanSolver.Plan.class::cast).map(p->
                    p.title()+" · "+p.credits()+" 学分 · "+String.join("、",p.choices().stream().map(o->o.name()+" #"+o.tcid()).toList())).toList();
            return Advisor.live("选课方案",lines.isEmpty()?"没有符合全部偏好的组合，请在规划页调整条件。":"试算不占名额。请在选课规划中核对并确认。",
                    lines,"/home/planner","教学班、已选课表和学分限制");
        }
        if (question.contains("替代") || question.contains("抵扣")) {
            var rows=db.queryForList("""
                    select concat(b.cname,' 可替代 ',a.cname,'，最多计 ',i.planned_credit,' 学分')
                    from student_curriculum s join curriculum_course i on s.plan_id=i.plan_id
                    join course a on a.cid=i.cid join course b on b.cid=i.substitute where s.sid=? order by i.semester,i.cid
                    """,String.class,data.student(login));
            return Advisor.live("课程替代规则",rows.isEmpty()?"本人的培养方案未配置替代课程。":"同一要求只计算一次学分。",
                    rows,"/home/progress","本人适用的培养方案");
        }
        var marks=SCORE.matcher(question);
        if ((question.contains("绩点") || question.toLowerCase(Locale.ROOT).contains("gpa")) && marks.find()) {
            int sid=data.student(login);
            var before=ledger.progress(sid);
            var match=before.courses().stream().filter(c->question.contains(c.title())).toList();
            if (match.size()!=1) return Advisor.live("绩点试算","请在学业规划中选择一门具体课程，或在问题里写出完整课程名称。",
                    List.of(),"/home/care","个人学业记录");
            var grade=new BigDecimal(marks.group(1));
            var after=ledger.forecast(sid,List.of(new CreditLedger.Estimate(match.get(0).cid(),grade)));
            return Advisor.live("绩点试算","按新增一次修读模拟，正式成绩未变更。",
                    List.of("课程："+match.get(0).title()+"，预计 "+grade+" 分","现有绩点 "+Objects.toString(before.average().gpa(),"暂无")+
                            "，预计绩点 "+Objects.toString(after.average().gpa(),"暂无")+"，预计已获学分 "+after.earned()),
                    "/home/care","个人培养方案和已发布成绩");
        }
        return null;
    }
}
