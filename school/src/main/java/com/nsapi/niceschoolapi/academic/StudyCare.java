package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.service.ActivityService;
import com.nsapi.niceschoolapi.service.TermService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Service
public class StudyCare {
    public record Note(int sid,int revision,String action,String content,LocalDate next) {}
    public record Row(DegreeService.Student student,CreditLedger.Progress progress,List<String> alerts,
                      List<String> blockers,String state,int revision,String next,String advice) {}
    private final JdbcTemplate db;
    private final DegreeService degrees;
    private final TermService terms;
    private final Academics people;
    private final ActivityService activity;
    private static final String PEOPLE="""
            from student s join classinfo b on b.classid=s.classid join grade g on g.gid=b.gid
            join major m on m.mid=g.mid join department d on d.did=m.did
            """;
    private static final String AUTH="""
            and (?=1 or exists(select 1 from academic_reviewer ar
                where ar.tid=? and ar.did=m.did and ar.responsibility in ('ADVISER','FACULTY')))
            """;

    public StudyCare(JdbcTemplate db,DegreeService degrees,TermService terms,Academics people,ActivityService activity) {
        this.db=db;this.degrees=degrees;this.terms=terms;this.people=people;this.activity=activity;
    }

    @Transactional(readOnly=true)
    public Map<String,Object> personal(String login) {
        int sid=people.student(login);
        var record=degrees.file(sid);
        var progress=record.report().progress();
        return Map.of("file",record,"timeline",progress.courses().stream().filter(c->c.semester()>0).toList(),
                "next",progress.courses().stream().filter(c->c.semester()>0 && c.earned().compareTo(c.credit())<0 && !"在修".equals(c.state()))
                        .sorted(Comparator.comparing(CreditLedger.Course::required).reversed().thenComparingInt(CreditLedger.Course::semester))
                        .limit(8).toList(),"notes",notes(sid));
    }

    private List<Map<String,Object>> notes(int sid) {
        return db.queryForList("""
                select e.state,e.message,e.due,e.created_at created, t.name term
                from care_event e join academic_term t on e.term_id=t.term_id
                where e.sid=? order by e.event_id desc limit 60
                """,sid);
    }

    private int permitted(int sid,int tid,boolean admin,boolean lock) {
        var rows=db.queryForList("select s.sid "+PEOPLE+" where s.sid=? and s.is_del=0 "+AUTH+(lock?" for update":""),
                Integer.class,sid,admin?1:0,tid);
        require(rows.size()==1,"没有此学生的帮扶权限");
        return rows.get(0);
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> history(String login,boolean admin,int sid) {
        return notes(permitted(sid,admin?0:people.teacher(login),admin,false));
    }

    private record Tracking(String state,int version,String due,String message,java.math.BigDecimal floor) {}
    @Transactional(readOnly=true)
    public Map<String,Object> overview(String login,boolean admin,int page,String input,String status,Integer gid) {
        int term=terms.current().id(),tid=admin?0:people.teacher(login);
        String keyword=input==null?"":input.trim();
        require(keyword.length()<=60,"关键词过长");
        String filter=PEOPLE+"""
                left join study_care z on s.sid=z.sid and z.term_id=?
                left join care_threshold th on th.term_id=? and th.gid=g.gid
                left join care_event e on e.sid=s.sid and z.term_id=e.term_id and z.revision=e.revision
                where s.is_del=0 and s.stustate in (0,1) and (s.sname like ? or s.stuid like ?)
                  and (?='' or coalesce(z.state,'NEW')=?) and (? is null or g.gid=?)
                """+AUTH;
        var args=new ArrayList<Object>(Arrays.asList(term,term,keyword+"%",keyword+"%",status,status,gid,gid,admin?1:0,tid));
        var count=db.queryForObject("select count(*) "+filter,Long.class,args.toArray());
        args.add(Math.max(0L,page-1L)*20);
        var tracking=new LinkedHashMap<Integer,Tracking>();
        db.query("""
                select s.sid,coalesce(z.state,'NEW'),coalesce(z.revision,0),z.due,e.message,th.credit_floor
                """+filter+" order by z.due is null,z.due,s.sid limit 20 offset ?",r->{
            tracking.put(r.getInt(1),new Tracking(r.getString(2),r.getInt(3),r.getString(4),r.getString(5),r.getBigDecimal(6)));
        },args.toArray());
        var rows=degrees.inspectBatch(tracking.keySet()).stream().map(d->{
            var state=tracking.get(d.student().sid());
            var warnings=new ArrayList<>(d.alerts());
            if (state.floor!=null && d.progress().earned().compareTo(state.floor)<0)
                warnings.add("当前学分低于本专业年级的进度提醒线 "+state.floor.stripTrailingZeros().toPlainString());
            return new Row(d.student(),d.progress(),warnings,d.blockers(),state.state,state.version,state.due,state.message);
        }).toList();
        var groups=db.queryForList("""
                select d.dname name,count(*) students,
                  count(case when h.state='INCOMPLETE' then 1 end) missing,
                  count(case when h.risk_count>0 then 1 end) risk,
                  count(z.sid) plans,count(case when z.state='CLOSED' then 1 end) closed
                """+PEOPLE+"""
                left join study_care z on z.sid=s.sid and z.term_id=?
                left join degree_review h on h.review_id=(select max(review_id) from degree_review h2
                    where h2.sid=s.sid and h2.term_id=?)
                where s.is_del=0 and s.stustate in (0,1)
                """+AUTH+" group by d.did,d.dname order by d.did",term,term,admin?1:0,tid);
        var failures=db.queryForList("""
                select c.cname name,count(*) total,round(100*sum(e.sumexam<coalesce(cu.pass_mark,60))/count(*),1) rate
                """+PEOPLE+"""
                join stu_exam e on e.sid=s.sid and e.is_del=0 and e.publication='PUBLISHED' and e.sumexam is not null
                join stu_course sc on sc.scid=e.scid and sc.sid=s.sid and sc.is_del=0 and sc.term_id=?
                join course c on c.cid=sc.cid
                left join student_curriculum bnd on bnd.sid=s.sid left join curriculum cu on cu.plan_id=bnd.plan_id
                where s.is_del=0
                """+AUTH+" group by c.cid,c.cname order by rate desc,total desc limit 8",term,admin?1:0,tid);
        var cohorts=db.queryForList("""
                select distinct g.gid id,concat(d.dname,' · ',m.mname,' · ',g.gname) name,th.credit_floor floor
                """+PEOPLE+"""
                left join care_threshold th on th.gid=g.gid and th.term_id=?
                where s.is_del=0
                """+AUTH+" order by id",term,admin?1:0,tid);
        return Map.of("rows",rows,"count",count,"groups",groups,"failures",failures,"cohorts",cohorts,"term",term);
    }

    public record Threshold(int term,int gid,java.math.BigDecimal credits) {}
    @Transactional
    public void configure(Threshold rule) {
        require(terms.forChange().id()==rule.term(),"学期已变化");
        people.id("select gid from grade where gid=? and is_del=0",rule.gid(),"年级无效");
        db.update("""
                insert into care_threshold(term_id,gid,credit_floor) values(?,?,?)
                on duplicate key update credit_floor=?
                """,rule.term(),rule.gid(),Academics.amount(rule.credits(),999,"学分提醒线"),rule.credits());
    }

    @Transactional
    public void follow(String login,boolean admin,Note note) {
        int term=terms.forWork().id();
        int sid=permitted(note.sid(),admin?0:people.teacher(login),admin,true);
        var current=db.queryForList("select revision,state from study_care where sid=? and term_id=? for update",sid,term);
        boolean fresh=current.isEmpty();
        int version=fresh?0:((Number)current.get(0).get("revision")).intValue();
        String from=fresh?"NEW":(String)current.get(0).get("state");
        require(version==note.revision(),"跟进记录已更新，请刷新");
        String action=Academics.text(note.action(),20,"处理方式");
        require(switch(action) {
            case "PLANNED" -> Set.of("NEW","CLOSED").contains(from);
            case "FOLLOWING","CLOSED" -> Set.of("PLANNED","FOLLOWING").contains(from);
            default -> false;
        },"当前状态不支持此操作");
        String message=Academics.text(note.content(),500,"帮扶记录");
        LocalDate due=action.equals("CLOSED")?null:note.next();
        require(action.equals("CLOSED") || due!=null && !due.isBefore(LocalDate.now(ZoneId.of("Asia/Shanghai"))),"下次跟进日期不能早于今天");
        if (fresh) db.update("insert into study_care values(?,?,?,?,?)",sid,term,1,action,due);
        else db.update("update study_care set state=?,due=?,revision=revision+1 where sid=? and term_id=?",action,due,sid,term);
        db.update("""
                insert into care_event(sid,term_id,revision,state,message,due,actor) values(?,?,?,?,?,?,?)
                """,sid,term,version+1,action,message,due,login);
        activity.notifyStudent(sid,"学业帮扶记录已更新，请查看跟进建议","/home/care");
    }
}
