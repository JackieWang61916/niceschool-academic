package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.entity.SelectCourseVo;
import com.nsapi.niceschoolapi.service.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.*;
import java.time.temporal.*;
import java.util.*;
import java.util.regex.Pattern;

@Service
public class Advisor {
    public record Question(String role,String question) {}
    public record Source(String title,String origin,String path,String excerpt) {}
    public record Answer(String title,String message,List<String> lines,String path,String mode,List<Source> sources) {}
    private final KnowledgeIndex index;
    private final AdvisorActions actions;
    private final LocalGuideWriter writer;
    private final Academics data;
    private final TermService terms;
    private final TimetableService schedule;
    private final DegreeService degree;
    private final ExamOffice exams;
    private final RegistrationRules rules;
    private final SeatQueue queue;
    private final SelectCourseService catalog;
    private final JdbcTemplate db;

    private static final Pattern WEEKDAY=Pattern.compile("(?:周|星期|礼拜)([一二三四五六日天1-7])");
    private static final Pattern OTHER=Pattern.compile("[0-9]{6,}|他人|其他人|同学的|别人的|他的成绩|她的成绩|全班成绩");
    private static final ZoneId ZONE=ZoneId.of("Asia/Shanghai");

    public Advisor(KnowledgeIndex index,LocalGuideWriter writer,Academics data,TermService terms,TimetableService schedule,
                   DegreeService degree,ExamOffice exams,RegistrationRules rules,SeatQueue queue,
                   SelectCourseService catalog,JdbcTemplate db,AdvisorActions actions) {
        this.actions=actions;
        this.index=index;this.writer=writer;this.data=data;this.terms=terms;this.schedule=schedule;
        this.degree=degree;this.exams=exams;this.rules=rules;this.queue=queue;this.catalog=catalog;this.db=db;
    }

    static Answer live(String title,String message,List<String> lines,String path,String source) {
        return new Answer(title,message,lines,path,"LIVE",List.of(new Source(source,"登录账号授权范围内的实时记录",path,"")));
    }

    public Answer answer(String login,String role,String input) {
        String text=Academics.text(input,250,"问题");
        if (OTHER.matcher(text).find()) return new Answer("保护个人信息","请用“我的课表”或“我的学业”提问。助手不会按姓名或编号查询他人的个人记录。",
                List.of(),null,"GUIDE",List.of());
        var tool=actions.route(login,role,text);
        if (tool!=null) return tool;
        var hits=index.search(role,text);
        String top=hits.isEmpty()?"":hits.get(0).guide().id();
        if (!role.equals("admin") && ("schedule".equals(top) || WEEKDAY.matcher(text).find()
                || text.matches(".*(今天|明天|这周|下周|本周).*(上课|有课|什么课|哪门课|教室|课表|授课).*"))
                && !text.contains("考试") && !text.contains("监考")) return timetable(login,role,text);
        if (role.equals("student")) {
            if (top.equals("advice") || text.matches(".*(推荐|建议|应该选|适合选).*(课|修).*")) return recommend(login);
            if ((top.equals("progress") || top.equals("points") || text.matches(".*(我的学分|我的绩点|我还差|我能毕业).*"))
                    && !text.matches(".*(怎么算|如何计算|计算方法|重复|公式).*")) return progress(login);
            if (top.equals("queue") && text.matches(".*(排第|顺位|我的候补|还有几人|轮到我).*")) {
                var mine=queue.mine(login);
                var rows=db.queryForList("""
                    select c.cname,w.tcid,(select count(*) from seat_wait v where v.term_id=w.term_id
                    and v.cid=w.cid and v.pool_id=w.pool_id and v.ticket<=w.ticket and v.live=1) as ahead
                    from seat_wait w join course c on w.cid=c.cid where w.sid=? and w.term_id=? and w.live=1
                    """,data.student(login),terms.current().id());
                return live("我的候补",rows.isEmpty()?"目前没有正在排队的课程。":"按加入顺序自动递补。"+mine.get("block"),
                        rows.stream().map(r->r.get("cname")+" · 教学班 #"+r.get("tcid")+" · 第 "+r.get("ahead")+" 位").toList(),
                        "/home/waitlist","候补队列");
            }
        }
        if (role.equals("admin") && top.equals("pending")) {
            var counts=db.queryForMap("""
                    select (select count(*) from stu_exam where publication='SUBMITTED' and is_del=0) as scores,
                      (select count(*) from academic_case where live=1 and step_name='REGISTRAR') as decisions,
                      (select count(*) from teaching_task where term_id=? and state='DRAFT') as teaching,
                      (select count(*) from grade_correction) as corrections
                    """,terms.current().id());
            return live("教务待办","当前待处理记录",List.of("待复核成绩 "+counts.get("scores")+" 条",
                    "更正申请 "+counts.get("corrections")+" 条","待排课 "+counts.get("teaching")+" 项",
                    "教务终审 "+counts.get("decisions")+" 项"),"/home","教务工作台");
        }
        if (top.equals("exam") && text.matches(".*(我的|什么时候|几点|在哪|安排|何时|考场|几号).*")) {
            if (role.equals("student")) {
                var lines=exams.tickets(login).stream().filter(r->"ASSIGNED".equals(r.get("attendance")))
                        .filter(r->time(r.get("ends")).isAfter(LocalDateTime.now(ZONE)))
                        .sorted(Comparator.comparing(r->time(r.get("starts"))))
                        .limit(8).map(r->r.get("cname")+" · "+r.get("starts").toString().replace('T',' ')+" · "+r.get("room")+
                                " · "+r.get("seat")+" 号座位").toList();
                return live("我的考试",lines.isEmpty()?"当前没有待参加的考试。":"请核对准考证上的考试安排。",
                        lines,"/home/exam-desk","个人准考证");
            }
            if (role.equals("teacher")) {
                var lines=db.queryForList("""
                        select concat(c.cname,' · ',e.begins_at,' · ',h.room) from exam_hall h
                        join exam_session e on h.exam_id=e.exam_id join tch_course t on t.tcid=e.tcid
                        join course c on c.cid=t.cid where h.proctor=? and e.active=1 and e.ends_at>?
                        order by e.begins_at limit 8
                        """,String.class,data.teacher(login),LocalDateTime.now(ZONE));
                return live("我的监考",lines.isEmpty()?"暂无待监考场次。":"已安排的监考任务",lines,"/home/exam-desk","监考表");
            }
        }
        if (hits.isEmpty()) return new Answer("没有找到依据","请换一个教务相关问题，或联系学院教务老师核实。",List.of(),null,"GUIDE",List.of());
        var guide=hits.get(0).guide();
        var summary=writer.summarize(guide);
        List<Source> sources=hits.stream().map(h->new Source(h.guide().title(),
                h.guide().origin()==null?"教务系统操作手册":h.guide().origin(),h.guide().path(),h.guide().text())).toList();
        return new Answer(guide.title(),summary.orElse(guide.text()),List.of(),guide.path(),
                summary.isPresent()?"LOCAL_MODEL":"GUIDE",sources);
    }

    private static LocalDateTime time(Object value) {
        if (value instanceof java.sql.Timestamp stamp) return stamp.toLocalDateTime();
        return (LocalDateTime)value;
    }

    private Answer progress(String login) {
        var file=degree.file(data.student(login));
        var report=file.report();
        var progress=report.progress();
        var plan=progress.plan();
        var lines=new ArrayList<String>();
        if (plan!=null) lines.add(plan.title()+" · 第 "+plan.edition()+" 版，最低要求 "+plan.minimum()+" 学分");
        lines.add("已获 "+progress.earned()+" 学分，在修 "+progress.inProgress()+" 学分");
        if (progress.average().gpa()!=null) lines.add("平均绩点 "+progress.average().gpa()+"，加权均分 "+progress.average().weighted());
        lines.addAll(report.blockers().stream().limit(6).toList());
        boolean archived=file.latest()!=null && "ARCHIVED".equals(file.latest().state());
        return live("学业进度",archived?"毕业审核已归档。":report.ready()?"目前满足预审条件，正式结果须经教务审核。":"请核对以下修读记录和待完成事项。",
                lines,"/home/progress","学业报告");
    }

    private Answer timetable(String login,String role,String text) {
        var term=terms.current();
        LocalDate today=LocalDate.now(ZONE);
        LocalDate date=text.contains("明天")?today.plusDays(1):text.contains("后天")?today.plusDays(2):
                text.contains("下周")?today.plusWeeks(1):today;
        var weekday=WEEKDAY.matcher(text);
        boolean specific=weekday.find();
        if (specific) {
            String target=weekday.group(1).replace('天','日');
            int day="一二三四五六日".indexOf(target)+1;
            date=date.with(ChronoField.DAY_OF_WEEK,day>0?day:Integer.parseInt(target));
        }
        boolean oneDay=specific || text.matches(".*(今天|明天|后天).*");
        int day=date.getDayOfWeek().getValue();
        int week=term.start()==null?1:1+(int)ChronoUnit.WEEKS.between(term.start().with(ChronoField.DAY_OF_WEEK,1),date);
        var rows=role.equals("teacher")?schedule.forTeacher(term.id(),login):schedule.forStudent(term.id(),login);
        List<String> lines=new ArrayList<>();
        if ((term.start()==null || !date.isBefore(term.start())) && (term.end()==null || !date.isAfter(term.end()))) for (var r:rows) {
            if (oneDay && ((Number)r.get("wid")).intValue()!=day) continue;
            int first=((Number)r.get("firstWeek")).intValue(),last=((Number)r.get("lastWeek")).intValue();
            int cycle=((Number)r.get("parity")).intValue();
            if (r.get("taskId")!=null && (week<first || week>last || (cycle!=0 && cycle%2!=week%2))) continue;
            lines.add(r.get("wname")+" · "+r.get("schname")+" · "+r.get("cname")+" · "+
                    (r.get("room")!=null?r.get("room"):"教室待定")+" · 夏季 "+r.get("summer")+" / 冬季 "+r.get("winter"));
        }
        return live(oneDay?date+" 课程安排":term.name()+" · 周课表",lines.isEmpty()?"所查时间暂无排课。":
                "共 "+lines.size()+" 个上课节次。请按当前作息时间到课。",lines,"/home/timetable","个人课表");
    }

    private Answer recommend(String login) {
        var term=terms.current();
        int sid=data.student(login);
        var window=rules.window(term.id(),sid);
        if (!term.enrollment() || window!=null) return live("选课建议",window==null?"当前学期没有开放选课。":window,
                List.of(),"/home/waitlist","选课轮次");
        var progress=degree.file(sid).report().progress();
        Map<Integer,Integer> rank=new HashMap<>();
        for (var unit:progress.courses()) rank.put(unit.cid(),unit.earned().compareTo(unit.credit())>=0?9:unit.required()?0:1);
        var filter=new SelectCourseVo();
        filter.setAvailable(true);
        filter.setStuid(login);
        var ordered=catalog.sel(filter).stream().filter(x->rank.getOrDefault(x.getCid(),2)<9)
                .sorted(Comparator.comparingInt(x->rank.getOrDefault(x.getCid(),2))).toList();
        Set<Integer> shown=new HashSet<>();
        List<String> lines=new ArrayList<>();
        for (var row:ordered) {
            if (lines.size()>=5) break;
            if (shown.contains(row.getCid()) || rules.check(term.id(),sid,row.getCid(),0,row.getTcid())!=null) continue;
            String note=switch (rank.getOrDefault(row.getCid(),2)) {case 0 -> "待修必修"; case 1 -> "方案内课程"; default -> "其他可选";};
            lines.add("《"+row.getCname()+"》 · "+note+" · 教学班 #"+row.getTcid()+" · "+row.getCcredit()+" 学分");
            shown.add(row.getCid());
        }
        return live("选课建议",lines.isEmpty()?"暂时没有符合当前条件的待修课程。":"按必修优先排列，已检查先修课、单门加入后的学分、课表与名额。请逐门确认。",
                lines,"/home/enroll","本学期教学班与个人培养方案");
    }
}
