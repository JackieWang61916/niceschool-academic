package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import com.nsapi.niceschoolapi.mapper.SelectCourseMapper;
import com.nsapi.niceschoolapi.service.CourseEnrollmentService;
import com.nsapi.niceschoolapi.service.TermService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;
import static com.nsapi.niceschoolapi.academic.StudyOptions.*;
import static com.nsapi.niceschoolapi.academic.PersonalPlanSolver.*;
import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Service
public class StudyPlanner {
    public record Cart(int term,List<Integer> sections) {}
    public record Request(Cart cart,Preferences preferences) {}
    public record Pick(int cid,int tcid,List<Integer> backups) {}
    public record Submit(int term,String nonce,Preferences preferences,List<Pick> selections) {}
    private final JdbcTemplate db;
    private final Academics people;
    private final RegistrationRules rules;
    private final PersonalPlanSolver solver;
    private final StudyOptions offers;
    private final SelectCourseMapper records;
    private final TermService terms;
    private final CourseEnrollmentService enrollment;

    public StudyPlanner(JdbcTemplate db,Academics people,RegistrationRules rules,PersonalPlanSolver solver,
            StudyOptions offers,SelectCourseMapper records,TermService terms,CourseEnrollmentService enrollment) {
        this.db=db; this.people=people; this.rules=rules; this.solver=solver; this.offers=offers;
        this.records=records; this.terms=terms; this.enrollment=enrollment;
    }

    @Transactional(readOnly=true)
    public Map<String,Object> page(String login) {
        int sid=people.student(login),term=terms.current().id();
        return Map.of("board",offers.board(login,sid,term),"cart",db.queryForList(
                "select tcid from study_cart where term_id=? and sid=? order by tcid",Integer.class,term,sid));
    }

    private Set<Integer> check(Cart cart,int term) {
        require(cart!=null && cart.term()==term,"学期已切换，请刷新");
        require(cart.sections()!=null && cart.sections().size()<=60 && cart.sections().stream().noneMatch(Objects::isNull),"清单最多 60 个教学班");
        return new LinkedHashSet<>(cart.sections());
    }

    @Transactional
    public void save(String login,Cart cart) {
        int term=terms.forWork().id();
        var ids=check(cart,term);
        int sid=people.id("select sid from student where stuid=? and is_del=0 for update",login,"学籍不可用");
        require(offers.board(login,sid,term).offers().stream().map(Offer::tcid).collect(Collectors.toSet()).containsAll(ids),
                "清单中存在当前不可见的教学班");
        db.update("delete from study_cart where term_id=? and sid=?",term,sid);
        for (int id:ids) db.update("insert into study_cart(term_id,sid,tcid) values(?,?,?)",term,sid,id);
    }

    public Map<String,Object> preview(String login,Request request) {
        int term=terms.current().id(),sid=people.student(login);
        var ids=check(request.cart(),term);
        require(request.preferences()!=null,"缺少规划偏好");
        var board=offers.board(login,sid,term);
        List<Offer> candidates=new ArrayList<>();
        List<String> reasons=new ArrayList<>();
        Map<Integer,Optional<String>> eligibility=new HashMap<>();
        for (var o:board.offers()) {
            if (!ids.isEmpty() && !ids.contains(o.tcid())) continue;
            if (candidates.size()==60) break;
            String why=o.blocked();
            if (why.isEmpty()) why=eligibility.computeIfAbsent(o.tcid(),
                    key->Optional.ofNullable(rules.check(term,sid,o.cid(),0,key))).orElse("");
            if (why.isEmpty() && !allowed(o,request.preferences())) why="不符合时间偏好";
            if (why.isEmpty()) candidates.add(o);
            else if (reasons.size()<60) reasons.add(o.name()+" · "+o.teacher()+"："+why);
        }
        return Map.of("plans",solver.solve(board,candidates,request.preferences()),"excluded",reasons,"considered",candidates.size());
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public String submit(String login,Submit request) {
        require(request.nonce()!=null && request.nonce().matches("[a-zA-Z0-9_-]{8,64}"),"请求编号无效");
        var choices=request.selections();
        require(choices!=null && !choices.isEmpty() && choices.size()<=20 && choices.stream().allMatch(c->
                c!=null && c.backups()!=null && c.backups().size()<=5 && c.backups().stream().noneMatch(Objects::isNull))
                && choices.stream().map(Pick::cid).distinct().count()==choices.size(),"请选 1 至 20 门不同课程，每门最多 5 个备选");
        var term=terms.forWork();
        require(request.term()==term.id(),"学期已变化，请刷新");
        Integer sid=records.studentId(login);
        require(sid!=null,"学籍不可用");
        var saved=db.queryForList("select choices,result from study_submission where term_id=? and sid=? and request_id=?",
                term.id(),sid,request.nonce());
        if (!saved.isEmpty()) {
            require(request.toString().equals(saved.get(0).get("choices")),"请求编号已用于其他方案");
            return (String)saved.get(0).get("result");
        }
        var p=request.preferences();
        require(p!=null,"缺少规划偏好");
        p.validate();
        var board=offers.board(login,sid,term.id());
        var catalog=board.offers().stream().collect(Collectors.toMap(Offer::tcid,o->o));
        List<Offer> decided=new ArrayList<>();
        BigDecimal amount=board.current();
        for (var pick:choices.stream().sorted(Comparator.comparingInt(Pick::cid)).toList()) {
            var alternatives=new ArrayList<>(List.of(pick.tcid()));
            alternatives.addAll(pick.backups());
            String message="教学班已变化";
            boolean success=false;
            for (int tcid:alternatives) {
                var o=catalog.get(tcid);
                if (o==null || o.cid()!=pick.cid()) continue;
                if (!o.blocked().isEmpty()) { message=o.blocked(); continue; }
                if (amount.add(o.credits()).compareTo(p.credits().min(board.limit()))>0) { message="超过目标学分"; continue; }
                var trial=new ArrayList<>(decided);
                trial.add(o);
                if (!fits(board.occupied(),trial,p)) { message="时间冲突或超出每日节数"; continue; }
                message=enrollment.applyLocked(term,sid,pick.cid(),tcid,false);
                if ("已选择".equals(message)) {
                    amount=amount.add(o.credits());
                    decided.add(o);
                    success=true;
                    break;
                }
            }
            if (!success) throw new WorkflowException("未提交任何课程。课程 #"+pick.cid()+"："+message+"，请重新规划");
        }
        String result="已选 "+decided.size()+" 门课，教学班 "+decided.stream().map(o->"#"+o.tcid()).collect(Collectors.joining("、"));
        db.update("insert into study_submission(sid,term_id,request_id,choices,result) values(?,?,?,?,?)",
                sid,term.id(),request.nonce(),request.toString(),result);
        for (var o:decided) db.update("""
                delete from study_cart where sid=? and term_id=? and tcid in (select tcid from tch_course where cid=?)
                """,sid,term.id(),o.cid());
        return result;
    }
}
