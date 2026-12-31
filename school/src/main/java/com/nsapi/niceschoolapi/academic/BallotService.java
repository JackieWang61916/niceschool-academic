package com.nsapi.niceschoolapi.academic;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nsapi.niceschoolapi.mapper.SelectCourseMapper;
import com.nsapi.niceschoolapi.service.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Service
@Transactional(isolation=Isolation.READ_COMMITTED)
public class BallotService {
    public record Create(int term,String title,String strategy,LocalDateTime deadline,int maxWins,
                         Integer priorityGrade,boolean retakeFirst,List<Integer> sections) {}
    public record Selection(int tcid,int points,boolean waitlist) {}
    public record Vote(int round,int revision,List<Selection> choices) {}
    public record Action(int round,int revision,String action) {}
    private record Round(int id,int term,int revision,String state,LocalDateTime deadline,String policy,
                         int maxWins,Integer priorityGrade,boolean retake,long seed) {}
    record Line(int sid,int cid,int tcid,int pool,int rank,int points,boolean willing,int gid,boolean failed) {}
    record Result(int sid,int tcid,int rank,String status,String reason) {}
    private final JdbcTemplate db;
    private final Academics data;
    private final TermService terms;
    private final CourseEnrollmentService enrollment;
    private final SectionService sections;
    private final SeatQueue queue;
    private final SelectCourseMapper students;
    private final ActivityService activity;
    private final ObjectMapper json;

    public BallotService(JdbcTemplate db,Academics data,TermService terms,CourseEnrollmentService enrollment,
                         SectionService sections,SeatQueue queue,SelectCourseMapper students,ActivityService activity,ObjectMapper json) {
        this.db=db; this.data=data; this.terms=terms; this.enrollment=enrollment; this.sections=sections;
        this.queue=queue; this.students=students; this.activity=activity; this.json=json;
    }
    private LocalDateTime now() {return LocalDateTime.now(ZoneId.of("Asia/Shanghai"));}
    private Round lock(int id,int version,int term) {
        var rows=db.query("""
                select * from choice_round where round_id=? and revision=? and term_id=? for update
                """,(r,i)->new Round(id,term,version,r.getString("state"),r.getObject("deadline",LocalDateTime.class),
                r.getString("strategy"),r.getInt("max_wins"),r.getObject("priority_grade",Integer.class),
                r.getBoolean("retake_first"),r.getLong("seed")),id,version,term);
        require(rows.size()==1,"轮次已变化，请刷新");
        return rows.get(0);
    }

    private static final String OFFER="""
            select tc.tcid,tc.cid,concat(c.cname,' · ',t.tname,' #',tc.tcid) name,
              case when tc.task_id is null then 0 else tc.tcid end pool,
              coalesce(task.capacity,c.cmaxcount) capacity
            from tch_course tc join course c on c.cid=tc.cid join teacher t on t.tid=tc.tid
            left join teaching_task task on task.task_id=tc.task_id
            """;
    @Transactional(readOnly=true)
    public Map<String,Object> page(String login,boolean admin) {
        int term=terms.current().id();
        int sid=admin?0:data.student(login);
        var result=new LinkedHashMap<String,Object>();
        result.put("term",term);
        result.put("rounds",db.queryForList("""
                select r.round_id id,r.title,r.strategy,r.deadline,r.state,r.revision,r.max_wins maxWins,
                    r.priority_grade priorityGrade,r.retake_first retakeFirst,
                    case when r.state='PUBLISHED' then cast(r.seed as char) end seed,
                    count(distinct v.sid) participants,
                    count(distinct case when v.outcome='WON' then v.sid end) winners,
                    count(case when v.outcome='WON' and v.rank_no=1 then 1 end) firstChoices
                from choice_round r left join choice_vote v on v.round_id=r.round_id
                where r.term_id=? group by r.round_id order by r.round_id desc
                """,term));
        if (admin) {
            result.put("cohorts",data.cohorts());
            result.put("available",db.queryForList(OFFER+"""
                    where tc.is_del=0 and tc.term_id=? and t.is_del=0 and t.tchstate=0 and c.is_del=0 and c.cstate=0
                    order by c.cid,tc.tcid
                    """,term));
            result.put("history",db.queryForList("""
                    select h.round_id roundId,h.revision,h.actor,h.action_name action,h.recorded_at recorded
                    from choice_history h join choice_round r on h.round_id=r.round_id where r.term_id=?
                    order by h.round_id desc,h.revision desc limit 150
                    """,term));
        }
        result.put("options",db.queryForList("""
                select o.round_id roundId,o.tcid,o.cid,concat(c.cname,' · ',t.tname,' #',o.tcid) name,
                    case when o.pool_id=0 then '共享名额' else '独立名额' end pool
                from choice_offering o join choice_round r on o.round_id=r.round_id
                join tch_course tc on tc.tcid=o.tcid join course c on c.cid=o.cid join teacher t on t.tid=tc.tid
                where r.term_id=? and (?=1 or tc.open_to_all=1 or exists(
                    select 1 from student s join tch_class cl on cl.classid=s.classid
                    where s.sid=? and cl.tcid=tc.tcid and cl.is_del=0))
                order by o.round_id,o.tcid
                """,term,admin?1:0,sid));
        result.put("votes",db.queryForList("""
                select v.round_id roundId,v.tcid,s.stuid,s.sname,v.rank_no rankNo,v.points,v.accept_wait waitlist,
                  case when ?=1 or r.state='PUBLISHED' then v.outcome end status,
                  case when ?=1 or r.state='PUBLISHED' then v.reason end reason
                from choice_vote v join choice_round r on r.round_id=v.round_id join student s on s.sid=v.sid
                where r.term_id=? and (?=1 or v.sid=?) order by v.round_id,v.sid,v.rank_no
                """,admin?1:0,admin?1:0,term,admin?1:0,sid));
        return result;
    }

    public int create(Create input,String actor) {
        int term=terms.forChange().id();
        require(input.term()==term && input.deadline()!=null && input.deadline().isAfter(now()),"请选择当前学期和将来的截止时间");
        require(input.strategy()!=null && Set.of("RANK","LOTTERY","PRIORITY","POINTS").contains(input.strategy()),"分配方式无效");
        require(input.maxWins()>=1 && input.maxWins()<=5,"每人最多分配 1 至 5 门");
        require(input.sections()!=null && !input.sections().isEmpty() && input.sections().size()<=60 &&
                input.sections().stream().noneMatch(Objects::isNull),"请选择 1 至 60 个教学班");
        if (input.priorityGrade()!=null)
            data.id("select gid from grade where gid=? and is_del=0",input.priorityGrade(),"优先年级不存在");
        int id=data.create("""
                insert into choice_round(term_id,title,strategy,deadline,max_wins,priority_grade,retake_first,seed,created_by)
                values(?,?,?,?,?,?,?,?,?)
                """,term,Academics.text(input.title(),80,"轮次名称"),input.strategy(),input.deadline(),input.maxWins(),
                input.priorityGrade(),input.retakeFirst(),ThreadLocalRandom.current().nextLong(),actor);
        Set<SeatQueue.Pool> pools=new HashSet<>();
        for (int tcid:new TreeSet<>(input.sections())) {
            var offers=db.queryForList(OFFER+"""
                    where tc.tcid=? and tc.term_id=? and tc.is_del=0 and c.is_del=0 and c.cstate=0 and t.tchstate=0 and t.is_del=0
                    """,tcid,term);
            require(offers.size()==1 && !sections.rosterFrozen(tcid),"教学班未开放或已排考");
            int cid=((Number)offers.get(0).get("cid")).intValue();
            var pool=queue.pool(term,cid,tcid);
            if (pools.add(pool)) {
                require(queue.head(pool)==null,"已有候补学生，不能占用该名额池");
                require(db.queryForObject("select count(*) from choice_reservation where term_id=? and cid=? and pool_id=?",
                    Integer.class,term,cid,pool.poolId())==0,"名额池已被其他轮次占用");
                db.update("insert into choice_reservation values(?,?,?,?)",term,cid,pool.poolId(),id);
            }
            db.update("insert into choice_offering values(?,?,?,?)",id,tcid,cid,pool.poolId());
        }
        history(id,1,actor,"CREATE",input);
        return id;
    }

    public void vote(String login,Vote input) {
        int term=terms.forWork().id();
        var round=lock(input.round(),input.revision(),term);
        require(round.state.equals("OPEN") && now().isBefore(round.deadline),"填报已截止或已暂停");
        Integer sid=students.studentId(login);
        require(sid!=null,"学籍不可用");
        require(input.choices()!=null && input.choices().size()<=5 &&
                input.choices().stream().allMatch(x->x!=null && x.points()>=0 && x.points()<=100) &&
                input.choices().stream().mapToInt(Selection::points).sum()<=100,"最多 5 个志愿，积分合计不得超过 100");
        int others=db.queryForObject("select count(*) from choice_vote where round_id=? and sid<>?",Integer.class,round.id,sid);
        require(others+input.choices().size()<=1000,"本轮已达到 1000 条志愿，请联系教务处");
        db.update("delete from choice_vote where round_id=? and sid=?",round.id,sid);
        int rank=0;
        Set<Integer> seen=new HashSet<>();
        for (var item:input.choices()) {
            var courses=db.queryForList("select cid from choice_offering where round_id=? and tcid=?",Integer.class,round.id,item.tcid());
            require(courses.size()==1 && seen.add(item.tcid()) &&
                    sections.resolve(term,sid,courses.get(0),item.tcid())!=null,"志愿重复或教学班未向本人开放");
            db.update("insert into choice_vote(round_id,sid,tcid,rank_no,points,accept_wait) values(?,?,?,?,?,?)",
                    round.id,sid,item.tcid(),++rank,round.policy.equals("POINTS")?item.points():0,item.waitlist());
        }
    }

    static List<Line> order(List<Line> input,String policy,Integer grade,boolean retake,long seed) {
        var lines=new ArrayList<>(input);
        var lottery=new ArrayList<>(new TreeSet<>(input.stream().map(Line::sid).toList()));
        Collections.shuffle(lottery,new Random(seed));
        Map<Integer,Integer> number=new HashMap<>();
        for (int i=0;i<lottery.size();i++) number.put(lottery.get(i),i);
        Comparator<Line> tie=Comparator.comparingInt(x->number.get(x.sid));
        Comparator<Line> rank=Comparator.comparingInt(Line::rank);
        Comparator<Line> chosen=switch (policy) {
            case "LOTTERY" -> tie.thenComparing(rank);
            case "POINTS" -> Comparator.comparingInt(Line::points).reversed().thenComparing(rank).thenComparing(tie);
            case "PRIORITY" -> Comparator.<Line>comparingInt(x->Objects.equals(x.gid,grade)?0:1)
                    .thenComparingInt(x->retake && x.failed?0:1).thenComparing(rank).thenComparing(tie);
            default -> rank.thenComparing(tie);
        };
        lines.sort(chosen);
        return lines;
    }

    private List<Result> distribute(Round round,TermService.Term term) {
        var votes=db.query("""
                select v.sid,o.cid,v.tcid,o.pool_id,v.rank_no,v.points,v.accept_wait,b.gid,
                       exists(select 1 from stu_exam e join stu_course c on c.scid=e.scid and c.sid=e.sid
                         where e.sid=v.sid and c.cid=o.cid and e.is_del=0 and c.is_del=0
                           and e.publication='PUBLISHED' and e.sumexam<coalesce(
                               (select cu.pass_mark from student_curriculum y join curriculum cu on y.plan_id=cu.plan_id
                                where y.sid=v.sid),60))
                from choice_vote v join choice_offering o on o.round_id=v.round_id and o.tcid=v.tcid
                join student s on s.sid=v.sid join classinfo b on b.classid=s.classid
                where v.round_id=?
                """,(r,i)->new Line(r.getInt(1),r.getInt(2),r.getInt(3),r.getInt(4),r.getInt(5),
                r.getInt(6),r.getBoolean(7),r.getInt(8),r.getBoolean(9)),round.id);
        require(!votes.isEmpty(),"没有可分配的志愿");
        List<Result> result=new ArrayList<>();
        Map<Integer,Integer> won=new HashMap<>();
        List<Line> waiters=new ArrayList<>();
        for (var line:order(votes,round.policy,round.priorityGrade,round.retake,round.seed)) {
            String reason;
            if (won.getOrDefault(line.sid,0)>=round.maxWins) reason="达到本轮门数上限";
            else if (students.lockStudentId(line.sid)==null) reason="学籍不可用";
            else reason=enrollment.allocate(term,line.sid,line.cid,line.tcid,round.id);
            String state="REJECTED";
            if ("已选择".equals(reason)) {
                won.merge(line.sid,1,Integer::sum);
                state="WON";
            } else if ("该课程已满或未开放".equals(reason) && line.willing) waiters.add(line);
            result.add(new Result(line.sid,line.tcid,line.rank,state,reason));
        }
        // Allocate remaining opt-in waitlist positions in the same order, never above the personal limit.
        for (var line:waiters) {
            if (won.getOrDefault(line.sid,0)>=round.maxWins) continue;
            var slot=sections.resolve(term.id(),line.sid,line.cid,line.tcid);
            if (slot==null || !slot.open() || sections.rosterFrozen(line.tcid) || sections.hasSeat(term.id(),slot,0)
                    || sections.conflict(term.id(),line.sid,line.cid,slot) ||
                    !students.lockEnrollments(line.sid,line.cid).isEmpty()) continue;
            int n=db.update("""
                    insert into seat_wait(term_id,sid,cid,tcid,pool_id)
                    select ?,?,?,?,? where not exists(select 1 from seat_wait where term_id=? and sid=? and cid=? and live=1)
                    """,term.id(),line.sid,line.cid,line.tcid,line.pool,term.id(),line.sid,line.cid);
            if (n>0) {
                won.merge(line.sid,1,Integer::sum);
                result.replaceAll(row->row.sid==line.sid && row.tcid==line.tcid?
                        new Result(row.sid,row.tcid,row.rank,"WAITING","按分配顺序进入候补"):row);
            }
        }
        return result;
    }

    private String encode(Object value) {
        try {return json.writeValueAsString(value);}
        catch(JsonProcessingException e) {throw new IllegalStateException("分配记录无法保存",e);}
    }
    private void history(int round,int version,String actor,String action,Object value) {
        db.update("insert into choice_history(round_id,revision,actor,action_name,result) values(?,?,?,?,?)",
                round,version,actor,action,encode(value));
    }

    public void act(Action action,String actor) {
        var term=terms.forChange();
        var r=lock(action.round(),action.revision(),term.id());
        String next;
        Object snapshot=List.of();
        String operation=Academics.text(action.action(),20,"操作");
        switch(operation) {
            case "CANCEL" -> {require(Set.of("OPEN","FROZEN").contains(r.state),"已处理的轮次无法取消"); next="CANCELLED";}
            case "REOPEN" -> {require(r.state.equals("FROZEN"),"请先生成预览");next="OPEN";}
            case "PREVIEW","PUBLISH" -> {
                boolean publish=operation.equals("PUBLISH");
                require(r.state.equals(publish?"FROZEN":"OPEN"),"轮次状态已变化");
                require(term.enrollment(),"请先开启本学期选课");
                var tx=TransactionAspectSupport.currentTransactionStatus();
                Object savepoint=tx.createSavepoint();
                var results=distribute(r,term);
                String encoded=encode(results);
                if (!publish) tx.rollbackToSavepoint(savepoint);
                tx.releaseSavepoint(savepoint);
                if (publish) {
                    String previous=db.queryForObject("select result from choice_history where round_id=? and revision=?",String.class,r.id,r.revision);
                    require(encoded.equals(previous),"名额、资格或课表已变化，请撤销预览后重新计算");
                }
                for (var row:results) {
                    db.update("update choice_vote set outcome=?,reason=? where round_id=? and sid=? and tcid=?",
                            row.status,row.reason,r.id,row.sid,row.tcid);
                    if (publish) activity.notifyStudent(row.sid,"志愿 #"+row.rank+"："+row.reason,"/home/allocation");
                }
                snapshot=results;
                next=publish?"PUBLISHED":"FROZEN";
            }
            default -> throw new com.nsapi.niceschoolapi.common.exception.WorkflowException("不支持的操作");
        }
        if (next.equals("OPEN") || next.equals("CANCELLED"))
            db.update("update choice_vote set outcome=null,reason=null where round_id=?",r.id);
        if (next.equals("PUBLISHED") || next.equals("CANCELLED"))
            db.update("delete from choice_reservation where round_id=?",r.id);
        db.update("update choice_round set state=?,revision=revision+1 where round_id=?",next,r.id);
        history(r.id,r.revision+1,actor,operation,snapshot);
    }
}
