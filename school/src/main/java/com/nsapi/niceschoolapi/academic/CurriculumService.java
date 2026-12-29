package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.service.ActivityService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

import static com.nsapi.niceschoolapi.academic.Academics.*;
import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Service
public class CurriculumService {
    public record Module(String name, BigDecimal minimum) {}
    public record Unit(int cid, String module, int semester, boolean required, Integer prerequisite, Integer substitute) {}
    public record Draft(int gid, String title, BigDecimal minimum, BigDecimal limit, BigDecimal passMark,
                        List<Module> modules, List<Unit> units, Integer scale, String repeatRule, BigDecimal minGpa) {
        public Draft(int gid,String title,BigDecimal minimum,BigDecimal limit,BigDecimal passMark,List<Module> modules,List<Unit> units) {
            this(gid,title,minimum,limit,passMark,modules,units,4,"BEST",BigDecimal.ZERO);
        }
    }
    public record Plan(int id, int gid, int edition, String title, String state, BigDecimal minimum,
                       BigDecimal limit, BigDecimal passMark, String author, int scale, String repeatRule, BigDecimal minGpa) {}
    public record Detail(Plan plan, List<Module> modules, List<Unit> units) {}
    public record Binding(int planId, String login, String reason) {}
    public record Decision(int id, boolean approve) {}

    private final JdbcTemplate db;
    private final NamedParameterJdbcTemplate named;
    private final Academics data;
    private final ActivityService activity;

    public CurriculumService(JdbcTemplate db, NamedParameterJdbcTemplate named, Academics data, ActivityService activity) {
        this.named=named;
        this.db=db;
        this.data=data;
        this.activity=activity;
    }

    private static final String PLAN_COLUMNS =
            "c.plan_id,c.gid,c.edition,c.title,c.state,c.min_credits,c.term_limit,c.pass_mark,c.created_by,"+
            "c.gpa_scale,c.repeat_rule,c.min_gpa";
    private static final RowMapper<Plan> PLAN = (r,i) -> new Plan(r.getInt("plan_id"),r.getInt("gid"),
            r.getInt("edition"),r.getString("title"),r.getString("state"),r.getBigDecimal("min_credits"),
            r.getBigDecimal("term_limit"),r.getBigDecimal("pass_mark"),r.getString("created_by"),
            r.getInt("gpa_scale"),r.getString("repeat_rule"),r.getBigDecimal("min_gpa"));

    private List<Plan> plans(String where, Object... args) {
        return db.query("select "+PLAN_COLUMNS+" from curriculum c "+where,PLAN,args);
    }

    public List<Plan> list() { return plans("order by plan_id desc"); }

    public Plan assigned(int sid) {
        return plans("where plan_id=(select plan_id from student_curriculum where sid=?)",sid)
                .stream().findFirst().orElse(null);
    }

    public Detail detail(int id) {
        var rows=plans("where plan_id=?",id);
        require(rows.size()==1,"培养方案不存在");
        return requirements(rows).get(id).detail();
    }

    record Requirements(Detail detail, Map<Integer,String> titles, Map<Integer,BigDecimal> targets) {}

    /** Share each pinned edition only within this read. No cache to invalidate after a reassignment. */
    Map<Integer,Requirements> requirementsFor(Collection<Integer> students) {
        Map<Integer,Integer> bindings=new HashMap<>();
        Map<Integer,Plan> editions=new HashMap<>();
        named.query("select b.sid,"+PLAN_COLUMNS+
                        " from student_curriculum b join curriculum c on c.plan_id=b.plan_id where b.sid in (:students)",
                Map.of("students",students),r->{
                    int id=r.getInt("plan_id");
                    bindings.put(r.getInt("sid"),id);
                    if (!editions.containsKey(id)) editions.put(id,PLAN.mapRow(r,0));
                });
        var byEdition=requirements(editions.values());
        Map<Integer,Requirements> result=new HashMap<>();
        bindings.forEach((sid,id)->result.put(sid,byEdition.get(id)));
        return result;
    }

    private Map<Integer,Requirements> requirements(Collection<Plan> plans) {
        Map<Integer,Requirements> result=new HashMap<>();
        for (Plan plan:plans) {
            var detail=new Detail(plan,new ArrayList<>(),new ArrayList<>());
            result.put(plan.id(),new Requirements(detail,new HashMap<>(),new HashMap<>()));
        }
        if (result.isEmpty()) return result;
        var args=Map.of("plans",result.keySet());
        named.query("""
                select plan_id,module_name,minimum from curriculum_module
                where plan_id in (:plans) order by plan_id,module_name
                """,args,r->{
            var detail=result.get(r.getInt("plan_id")).detail();
            detail.modules().add(new Module(r.getString("module_name"),r.getBigDecimal("minimum")));
        });
        named.query("""
                select i.plan_id,i.cid,i.module_name,i.semester,i.required_course,i.prerequisite,i.substitute,
                       i.planned_credit,c.cname
                from curriculum_course i join course c on c.cid=i.cid
                where i.plan_id in (:plans) order by i.plan_id,i.semester,i.cid
                """,args,r->{
            var rules=result.get(r.getInt("plan_id"));
            int cid=r.getInt("cid");
            rules.detail().units().add(new Unit(cid,r.getString("module_name"),r.getInt("semester"),
                    r.getBoolean("required_course"),r.getObject("prerequisite",Integer.class),r.getObject("substitute",Integer.class)));
            rules.titles().put(cid,r.getString("cname"));
            rules.targets().put(cid,r.getBigDecimal("planned_credit"));
        });
        return result;
    }

    @Transactional
    public int create(Draft draft, String actor) {
        require(draft!=null,"请先填写培养方案");
        data.id("select gid from grade where gid=? and is_del=0 for update", draft.gid(), "年级不存在");
        require(amount(draft.minimum(),999,"毕业学分").signum()>0 &&
                amount(draft.limit(),100,"学期上限").signum()>0 &&
                amount(draft.passMark(),100,"及格线").signum()>0, "毕业学分、上限和及格线须大于零");
        int scale=draft.scale()==null?4:draft.scale();
        String repeat=draft.repeatRule()==null?"BEST":draft.repeatRule();
        require((scale==4 || scale==5) && Set.of("BEST","ALL").contains(repeat),"绩点规则无效");
        var modules=draft.modules();
        var units=draft.units();
        require(modules!=null && !modules.isEmpty() && modules.size()<=30 && units!=null &&
                !units.isEmpty() && units.size()<=500,"请配置 1 至 30 个模块和 1 至 500 门课程");
        Map<String,BigDecimal> requirements=new LinkedHashMap<>();
        for (Module module:modules) {
            require(module!=null,"模块不能为空");
            String name=text(module.name(),50,"模块名称");
            require(requirements.putIfAbsent(name,amount(module.minimum(),999,"模块学分"))==null,"模块名称不能重复");
        }
        Map<Integer,Unit> items=new LinkedHashMap<>();
        Set<Integer> alternatives=new HashSet<>();
        for (Unit unit:units) {
            require(unit!=null && requirements.containsKey(unit.module()),"课程所属模块无效");
            require(unit.semester()>=1 && unit.semester()<=12,"建议修读学期应为 1 至 12");
            require(items.putIfAbsent(unit.cid(),unit)==null,"一门课只能计入一个模块");
            if (unit.substitute()!=null) require(alternatives.add(unit.substitute()),"一门替代课只可认定一次");
        }
        require(Collections.disjoint(items.keySet(),alternatives),"替代课程不能在方案中重复计分");
        Map<Integer,BigDecimal> credits=new HashMap<>();
        db.query("select cid,ccredit from course where is_del=0",rs -> {
            credits.put(rs.getInt(1),rs.getBigDecimal(2));
        });
        require(credits.keySet().containsAll(items.keySet()) && credits.keySet().containsAll(alternatives),"存在无效课程");
        Map<String,BigDecimal> possible=new HashMap<>();
        for (Unit unit:units) {
            BigDecimal credit=credits.get(unit.cid());
            require(credit.compareTo(draft.limit())<=0,"单门课程超过学期学分上限");
            possible.merge(unit.module(),credit,BigDecimal::add);
            if (unit.prerequisite()!=null) {
                Unit pre=items.get(unit.prerequisite());
                require(pre!=null && pre.semester()<unit.semester(),"先修课须在本方案中且早于对应课程");
            }
        }
        requirements.forEach((key,value)->require(possible.getOrDefault(key,BigDecimal.ZERO).compareTo(value)>=0,
                key+" 的开课学分不足"));
        require(possible.values().stream().reduce(BigDecimal.ZERO,BigDecimal::add).compareTo(draft.minimum())>=0,
                "课程合计未达到毕业学分要求");
        int version=db.queryForObject("select coalesce(max(edition),0)+1 from curriculum where gid=?",Integer.class,draft.gid());
        int id=data.create("""
                insert into curriculum(gid,edition,title,min_credits,term_limit,pass_mark,created_by,gpa_scale,repeat_rule,min_gpa)
                values(?,?,?,?,?,?,?,?,?,?)
                """,draft.gid(),version,text(draft.title(),100,"方案名称"),draft.minimum(),draft.limit(),draft.passMark(),actor,scale,repeat,
                amount(draft.minGpa()==null?BigDecimal.ZERO:draft.minGpa(),scale,"最低绩点"));
        requirements.forEach((name,minimum)->db.update("insert into curriculum_module values(?,?,?)",id,name,minimum));
        db.batchUpdate("""
                insert into curriculum_course(plan_id,cid,module_name,semester,required_course,prerequisite,substitute,planned_credit)
                values(?,?,?,?,?,?,?,?)
                """, units.stream().map(u->new Object[]{id,u.cid(),u.module(),u.semester(),u.required()?1:0,
                u.prerequisite(),u.substitute(),credits.get(u.cid())}).toList());
        return id;
    }

    @Transactional
    public void decide(Decision decision,String actor) {
        var plan=detail(decision.id()).plan();
        data.id("select gid from grade where gid=? and is_del=0 for update",plan.gid(),"适用年级已停用");
        if (decision.approve()) {
            require(db.queryForObject("select count(*) from curriculum where gid=? and edition>? and state='PUBLISHED'",
                    Integer.class,plan.gid(),plan.edition())==0,"不能发布早于当前版本的方案");
            db.update("update curriculum set state='ARCHIVED' where gid=? and state='PUBLISHED'",plan.gid());
        }
        require(db.update("update curriculum set state=?,approved_by=? where plan_id=? and state='DRAFT'",
                decision.approve()?"PUBLISHED":"REJECTED",actor,plan.id())==1,"方案已处理，请刷新");
        if (decision.approve()) {
            db.update("""
                    insert into student_curriculum(sid,plan_id)
                    select s.sid,? from student s join classinfo c on c.classid=s.classid
                    left join student_curriculum x on x.sid=s.sid
                    where c.gid=? and s.is_del=0 and s.stustate=0 and x.sid is null
                    """,plan.id(),plan.gid());
        }
    }

    /** Once assigned, a student keeps the pinned version until an explicit, audited transfer. */
    @Transactional
    public void bind(Binding binding, String actor) {
        int sid=data.id("select sid from student where stuid=? and is_del=0 and stustate in (0,1) for update",binding.login(),"学生不存在");
        assign(sid,binding.planId(),actor,text(binding.reason(),250,"调整原因"));
        activity.notifyStudent(sid,"培养方案已更新，请核对学业进度","/home/progress");
    }

    public void assign(int sid, int plan, String actor, String reason) {
        require(db.queryForObject("""
                select count(*) from curriculum p join classinfo c on c.gid=p.gid join student s on s.classid=c.classid
                where s.sid=? and p.plan_id=? and p.state='PUBLISHED'
                """,Integer.class,sid,plan)==1,"只能绑定学生所在专业年级的已发布方案");
        var old=assigned(sid);
        require(old==null || old.id()!=plan,"当前已经使用该方案");
        if (old!=null) db.update("update student_curriculum set plan_id=?,assigned_at=current_timestamp where sid=?",plan,sid);
        else db.update("insert into student_curriculum(sid,plan_id) values(?,?)",sid,plan);
        db.update("insert into curriculum_assignment(sid,old_plan,new_plan,actor,reason) values(?,?,?,?,?)",
                sid,old==null?null:old.id(),plan,actor,reason);
    }

    public boolean assignOnEntry(int sid,int gid) {
        return db.update("""
                insert into student_curriculum(sid,plan_id)
                select ?,plan_id from curriculum where gid=? and state='PUBLISHED'
                """,sid,gid)>0;
    }
}
