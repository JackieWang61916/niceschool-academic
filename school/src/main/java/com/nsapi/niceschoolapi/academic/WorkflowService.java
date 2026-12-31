package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.service.ActivityService;
import com.nsapi.niceschoolapi.service.GradeWorkbook;
import com.nsapi.niceschoolapi.service.TermService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;

import static com.nsapi.niceschoolapi.academic.FlowTemplates.*;
import static com.nsapi.niceschoolapi.academic.WorkflowActions.*;
import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Service
@Transactional(isolation=Isolation.READ_COMMITTED)
public class WorkflowService {
    public record Decision(int id,int revision,String action,String note,String delegate,Correction correction) {}
    record Submission(Form form,Subject subject) {}
    private record Item(int id,String owner,Submission input,int stage,Definition path,int revision,String state,Correction correction) {
        Stage step() { return path.steps().get(stage); }
    }
    private final JdbcTemplate db;
    private final Academics people;
    private final FlowTemplates templates;
    private final WorkflowActions actions;
    private final TermService terms;
    private final ActivityService activity;
    private static final String HOME="/home/workflows";

    public WorkflowService(JdbcTemplate db,Academics people,FlowTemplates templates,
                           WorkflowActions actions,TermService terms,ActivityService activity) {
        this.db=db; this.people=people; this.templates=templates; this.actions=actions; this.terms=terms; this.activity=activity;
    }
    private LocalDateTime now() { return LocalDateTime.now(ZoneId.of("Asia/Shanghai")); }
    private Item read(int id,boolean lock) {
        var rows=db.query("select * from wf_case where id=?"+(lock?" for update":""),
                (r,i)->new Item(id,r.getString("initiator"),templates.decode(r.getString("request_json"),Submission.class),
                        r.getInt("stage_no"),templates.decode(r.getString("steps_json"),Definition.class),
                        r.getInt("revision"),r.getString("state"),r.getString("grade_json")==null?null:
                        templates.decode(r.getString("grade_json"),Correction.class)),id);
        require(rows.size()==1,"申请不存在");
        return rows.get(0);
    }

    /** Candidates are derived from the current directory, not from a client-supplied list. */
    private List<String> eligible(Item item,String role) {
        var s=item.input.subject;
        String accounts="""
                select distinct u.login_name from sys_user u join sys_user_role ur on ur.user_id=u.id
                join sys_role r on r.id=ur.role_id and r.del_flag=0
                """;
        String filter=" where coalesce(u.locked,0)=0 and u.del_flag=0 and u.login_name<>? ";
        if (role.equals("REGISTRAR"))
            return db.queryForList(accounts+filter+" and r.name='管理员' order by u.login_name",String.class,item.owner);
        String sql=accounts+" join teacher t on t.tchid=u.login_name "+filter+
                "and t.is_del=0 and t.tchstate=0 and r.name='教师' ";
        if (role.equals("INSTRUCTOR")) return db.queryForList(sql+"and t.tid=?",String.class,item.owner,s.teacher());
        return db.queryForList(sql+"""
                and exists(select 1 from academic_reviewer a where a.tid=t.tid and a.did=? and a.responsibility=?)
                order by u.login_name
                """,String.class,item.owner,s.department(),role);
    }

    private void open(Item item,int index) {
        var step=item.path.steps().get(index);
        List<String> reviewers=eligible(item,step.role());
        require(!reviewers.isEmpty(),"此节点未配置可用审批人，请联系教务处设置职责");
        db.update("update wf_case set stage_no=?,due_at=?,last_reminder=null where id=?",
                index,now().plusHours(step.hours()),item.id);
        for (String reviewer:reviewers) {
            db.update("insert into wf_assignment values(?,?,?,'PENDING',?)",item.id,index,reviewer,step.all()?1:0);
            activity.notifyLogin(reviewer,"教务事项 #"+item.id+" 待处理",HOME);
        }
    }

    public int submit(String login,Form form,boolean teacher) {
        require(form!=null && form.kind()!=null && teacher==TEACHING.contains(form.kind()),"请使用正确的申请身份");
        require(terms.forWork().id()==form.term(),"学期已变化，请刷新");
        var subject=actions.validate(login,form);
        var def=templates.current(form.kind());
        List<Stage> selected=def.steps().stream().filter(s->switch(s.condition()) {
            case "HIGH_CREDIT" -> subject.high();
            case "CROSS_DEPT" -> subject.cross();
            default -> true;
        }).toList();
        var path=new Definition(form.kind(),def.version(),selected);
        var input=new Submission(form,subject);
        require(db.queryForObject("""
                select count(*) from wf_case where initiator=? and kind=? and term_id=? and target_id=? and live=1
                """,Integer.class,login,form.kind(),form.term(),form.target())==0,"已有同一事项正在审批");
        int id=people.create("""
                insert into wf_case(kind,term_id,initiator,sid,tid,did,target_id,target_name,request_json,
                    template_version,steps_json) values(?,?,?,?,?,?,?,?,?,?,?)
                """,form.kind(),form.term(),login,subject.student(),subject.teacher(),subject.department(),
                form.target(),subject.name(),templates.encode(input),def.version(),templates.encode(path));
        Item item=read(id,true);
        open(item,0);
        event(item,login,"SUBMIT",form.reason());
        return id;
    }

    private void event(Item item,String login,String action,String note) {
        db.update("insert into wf_event(case_id,stage_no,actor,action_name,note) values(?,?,?,?,?)",
                item.id,item.stage,login,action,note);
    }

    private boolean assigned(Item item,String login) {
        return db.queryForObject("select count(*) from wf_assignment where case_id=? and stage_no=? and login=? and state='PENDING'",
                Integer.class,item.id,item.stage,login)==1 && eligible(item,item.step().role()).contains(login);
    }

    private void finish(Item item,String state) {
        require(db.update("""
                update wf_case set state=?,live=null,revision=revision+1,due_at=null where id=? and live=1 and revision=?
                """,state,item.id,item.revision)==1,"申请已处理");
        db.update("update wf_assignment set state='SKIPPED' where case_id=? and state='PENDING'",item.id);
        activity.notifyLogin(item.owner,"事项 #"+item.id+switch(state) {
            case "APPROVED" -> " 已审批通过";
            case "REJECTED" -> " 已退回，请查看处理意见";
            default -> " 已撤回";
        },HOME);
    }

    public void decide(String login,Decision command) {
        var term=terms.forChange();
        var item=read(command.id(),true);
        require(item.state.equals("PENDING") && command.revision()==item.revision,"申请已更新，请刷新");
        String action=Academics.text(command.action(),16,"处理方式");
        if (action.equals("WITHDRAW") || action.equals("REMIND")) {
            require(item.owner.equals(login),"只能操作自己的申请");
            if (action.equals("REMIND")) {
                require(remind(item,login,now().minusHours(1)),"一小时内已催办");
            } else {
                event(item,login,action,"申请人撤回");
                finish(item,"WITHDRAWN");
            }
            return;
        }
        require(!login.equals(item.owner) && assigned(item,login),"当前节点未授权或已经处理");
        String note=Academics.text(command.note(),500,"处理意见");
        if (action.equals("REJECT")) {
            event(item,login,action,note);
            finish(item,"REJECTED");
            return;
        }
        require(term.id()==item.input.form.term(),"已跨学期，请退回重提");
        if (Set.of("ADD","TRANSFER").contains(action)) {
            String other=Academics.text(command.delegate(),70,"处理人");
            require(!other.equals(login) && eligible(item,item.step().role()).contains(other),"请选择同职责范围内的其他审批人");
            require(db.update("""
                    update wf_assignment set required_vote=1 where case_id=? and stage_no=? and login=? and state='PENDING'
                    """,item.id,item.stage,other)==1,"对方未在当前待办中");
            db.update("update wf_assignment set state=?,required_vote=? where case_id=? and stage_no=? and login=?",
                    action.equals("ADD")?"PENDING":"DELEGATED",action.equals("ADD")?1:0,item.id,item.stage,login);
            event(item,login,action,other+" · "+note);
            activity.notifyLogin(other,"事项 #"+item.id+" 新增加签或转交",HOME);
        } else {
            require(action.equals("APPROVE"),"未知操作");
            var subject=actions.validate(item.owner,item.input.form);
            require(subject.equals(item.input.subject),"学籍、课程或成绩版本已变化，请退回重提");
            Correction correction=item.correction;
            if (command.correction()!=null) {
                require(item.input.form.kind().equals("GRADE") && item.step().role().equals("INSTRUCTOR"),
                        "仅任课教师可提出改分建议");
                correction=command.correction();
                GradeWorkbook.weighted(correction.normal(),correction.exam(),correction.weight());
                db.update("update wf_case set grade_json=? where id=?",templates.encode(correction),item.id);
            }
            db.update("update wf_assignment set state='APPROVED' where case_id=? and stage_no=? and login=?",
                    item.id,item.stage,login);
            event(item,login,action,note);
            int needed=db.queryForObject("""
                    select count(*) from wf_assignment where case_id=? and stage_no=? and required_vote=1 and state='PENDING'
                    """,Integer.class,item.id,item.stage);
            if (needed==0) {
                db.update("update wf_assignment set state='SKIPPED' where case_id=? and stage_no=? and state='PENDING'",
                        item.id,item.stage);
                if (item.stage+1==item.path.steps().size()) {
                    finish(item,"APPROVED");
                    actions.apply(item.id,item.input.form,subject,login,correction);
                    return;
                }
                open(item,item.stage+1);
            }
        }
        db.update("update wf_case set revision=revision+1 where id=?",item.id);
    }

    boolean remind(Item item,String actor,LocalDateTime before) {
        if (db.update("""
                update wf_case set last_reminder=? where id=? and live=1 and (last_reminder is null or last_reminder<=?)
                """,now(),item.id,before)==0) return false;
        for (String receiver:db.queryForList("""
                select login from wf_assignment where case_id=? and stage_no=? and state='PENDING'
                """,String.class,item.id,item.stage))
            activity.notifyLogin(receiver,"事项 #"+item.id+" 请及时处理",HOME);
        event(item,actor,"REMIND","提醒当前审批人");
        return true;
    }

    public int overdue() {
        int count=0;
        for (int id:db.queryForList("""
                select id from wf_case where live=1 and due_at<=? and (last_reminder is null or last_reminder<=?)
                order by due_at limit 50
                """,Integer.class,now(),now().minusDays(1))) {
            var item=read(id,true);
            if (item.state.equals("PENDING") && remind(item,"system",now().minusDays(1))) count++;
        }
        return count;
    }

    @Transactional(readOnly=true)
    public Map<String,Object> page(String login,String role,int page) {
        boolean admin=role.equals("admin");
        var out=new LinkedHashMap<String,Object>();
        out.put("term",terms.current().id());
        if (admin) {
            out.put("templates",templates.list());
            out.put("history",db.queryForList("""
                    select kind,version,author,created_at created from wf_template order by created_at desc limit 120
                    """));
        } else out.put("options",actions.options(login,role.equals("teacher")));
        String filter="""
                from wf_case w where (?=1 or w.initiator=? or exists(
                select 1 from wf_assignment a where a.case_id=w.id and a.login=? and a.state in ('APPROVED','DELEGATED','PENDING')))
                """;
        out.put("count",db.queryForObject("select count(*) "+filter,Long.class,admin?1:0,login,login));
        out.put("cases",db.queryForList("""
                select w.id,w.kind,w.initiator,w.target_name title,w.revision,w.state,w.template_version version,
                w.created_at created,w.due_at due,w.stage_no stage,w.due_at<? overdue,
                exists(select 1 from wf_assignment a where a.case_id=w.id and a.stage_no=w.stage_no
                       and a.login=? and a.state='PENDING') actionable
                """+filter+" order by actionable desc,w.live desc,w.id desc limit 20 offset ?",
                now(),login,admin?1:0,login,login,Math.max(page-1L,0)*20));
        return out;
    }

    @Transactional(readOnly=true)
    public Map<String,Object> detail(String login,boolean admin,int id) {
        var item=read(id,false);
        boolean active=item.state.equals("PENDING") && assigned(item,login);
        boolean previous=db.queryForObject("select count(*) from wf_assignment where case_id=? and login=? and state in ('APPROVED','DELEGATED')",
                Integer.class,id,login)>0;
        require(admin || login.equals(item.owner) || active || previous,"无权查看这项申请");
        var out=new LinkedHashMap<String,Object>();
        out.put("form",item.input.form);
        out.put("title",item.input.subject.name());
        out.put("path",item.path);
        out.put("stage",item.stage);
        out.put("revision",item.revision);
        out.put("mine",item.owner.equals(login));
        out.put("active",active);
        out.put("correction",item.correction);
        out.put("state",item.state);
        out.put("delegates",active?db.queryForList("""
                select login from wf_assignment where case_id=? and stage_no=? and login<>? and state='PENDING'
                """,String.class,id,item.stage,login):List.of());
        out.put("votes",db.queryForList("select stage_no stage,login,state,required_vote requiredVote from wf_assignment where case_id=? order by stage_no,login",id));
        out.put("events",db.queryForList("select actor,action_name action,note,recorded_at created from wf_event where case_id=? order by id",id));
        return out;
    }
}
