package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.service.TermService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Service
public class RegistrationRules {
    public record Round(int term,String title,LocalDateTime start,LocalDateTime end,Integer gid,Integer mid) {}
    public record Toggle(int id,int term,boolean enabled) {}
    private final JdbcTemplate db;
    private final Academics people;
    private final TermService terms;
    private final CurriculumService plans;
    private final CreditLedger credits;

    public RegistrationRules(JdbcTemplate db, Academics people, TermService terms, CurriculumService plans, CreditLedger credits) {
        this.db=db; this.people=people; this.terms=terms; this.plans=plans; this.credits=credits;
    }

    @Transactional
    public int create(Round round) {
        require(terms.forChange().id()==round.term(),"学期已切换，请刷新");
        require(round.start()!=null && round.end()!=null && round.start().isBefore(round.end()),"请设置有效的起止时间");
        require(round.gid()==null || round.mid()==null,"请按专业或具体年级开放");
        if (round.gid()!=null) people.id("select gid from grade where gid=? and is_del=0",round.gid(),"年级不存在");
        if (round.mid()!=null) people.id("select mid from major where mid=? and is_del=0",round.mid(),"专业不存在");
        return people.create("insert into enrollment_round(term_id,title,begins_at,ends_at,gid,mid) values(?,?,?,?,?,?)",
                round.term(),Academics.text(round.title(),80,"轮次名称"),round.start(),round.end(),round.gid(),round.mid());
    }

    @Transactional
    public void toggle(Toggle input) {
        require(terms.forChange().id()==input.term(),"学期已切换，请刷新");
        require(db.update("update enrollment_round set enabled=? where round_id=? and term_id=?",
                input.enabled()?1:0,input.id(),input.term())==1,"轮次不存在");
    }

    public String window(int term,int sid) {
        var now=LocalDateTime.now(ZoneId.of("Asia/Shanghai"));
        boolean closed=Boolean.TRUE.equals(db.queryForObject("""
                select exists(select 1 from enrollment_round where term_id=?) and not exists (
                  select 1 from enrollment_round r join student s on s.sid=? join classinfo c on c.classid=s.classid
                  join grade g on g.gid=c.gid where r.term_id=? and r.enabled=1 and r.begins_at<=? and r.ends_at>?
                  and (r.gid is null or r.gid=g.gid) and (r.mid is null or r.mid=g.mid))
                """,Boolean.class,term,sid,term,now,now));
        return closed ? "当前没有适用于你的选课轮次" : null;
    }

    public boolean exceptional(int term,int sid,int tcid) {
        return db.queryForObject("select count(*) from study_permit where term_id=? and sid=? and tcid=? and kind='SPECIAL'",
                Integer.class,term,sid,tcid)>0;
    }

    public String check(int term,int sid,int cid,int replacing) {
        return check(term,sid,cid,replacing,null);
    }

    public String check(int term,int sid,int cid,int replacing,Integer tcid) {
        if (db.queryForObject("select count(*) from credit_recognition where sid=? and cid=?",Integer.class,sid,cid)>0)
            return "课程已获免修认定";
        var plan=plans.assigned(sid);
        if (plan==null) return null;
        var required=db.queryForList("""
                select prerequisite from curriculum_course where plan_id=? and (cid=? or substitute=?)
                and prerequisite is not null
                """,Integer.class,plan.id(),cid,cid);
        if (!required.isEmpty() && !credits.completed(sid).containsAll(required))
            return "请先通过先修课程";
        BigDecimal total=db.queryForObject("""
                select (select ccredit from course where cid=?) + coalesce(sum(coalesce(v.credit,c.ccredit)),0)
                from stu_course s join course c on s.cid=c.cid left join course_version v
                on v.cid=s.cid and v.edition=s.edition
                where s.sid=? and s.term_id=? and s.is_del=0 and s.scid<>?
                """,BigDecimal.class,cid,sid,term,replacing);
        if (total.compareTo(plan.limit())<=0) return null;
        var extra=db.queryForObject("""
                select coalesce(sum(p.extra),0) from study_permit p where p.term_id=? and p.sid=? and p.kind='EXTRA'
                and (p.tcid=? or exists(select 1 from stu_course sc where sc.sid=p.sid and sc.term_id=p.term_id
                    and sc.tcid=p.tcid and sc.is_del=0 and sc.scid<>?))
                """,BigDecimal.class,term,sid,tcid,replacing);
        return total.compareTo(plan.limit().add(extra))>0?"超过培养方案的学期学分上限（"+plan.limit().stripTrailingZeros().toPlainString()+" 学分）":null;
    }

    public Map<String,Object> monitor() {
        var term=terms.current();
        var rounds=db.queryForList("""
                select r.round_id as id,r.title,r.begins_at as starts,r.ends_at as ends,r.enabled,
                       coalesce(concat(m.mname,' · ',g.gname),m.mname,'全校') as scopeName
                from enrollment_round r left join grade g on r.gid=g.gid left join major m on m.mid=coalesce(g.mid,r.mid)
                where r.term_id=? order by r.begins_at
                """,term.id());
        var popular=db.queryForList("""
                select c.cname as course,ifnull(tc.task_id,0) as planKey,coalesce(q.capacity,c.cmaxcount) as capacity,
                       case when tc.task_id is null then '共享名额' else concat('教学班 #',tc.tcid) end as pool,
                       (select count(*) from stu_course sc left join tch_course sct on sc.tcid=sct.tcid
                        where sc.term_id=tc.term_id and sc.cid=c.cid and sc.is_del=0
                        and (sc.tcid=tc.tcid or (tc.task_id is null and sct.task_id is null))) as enrolled,
                       (select count(*) from seat_wait w where w.term_id=tc.term_id and w.cid=c.cid
                        and w.pool_id=case when tc.task_id is null then 0 else tc.tcid end and w.live=1) as waiting,
                       (select count(*) from seat_wait w where w.term_id=tc.term_id and w.cid=c.cid
                        and w.pool_id=case when tc.task_id is null then 0 else tc.tcid end and w.state='PROMOTED') as promoted
                from tch_course tc join course c on c.cid=tc.cid left join teaching_task q on q.task_id=tc.task_id
                where tc.term_id=? and tc.is_del=0 and (tc.task_id is not null or tc.tcid=(
                    select min(tcid) from tch_course where term_id=tc.term_id and cid=tc.cid and task_id is null and is_del=0))
                order by waiting desc,enrolled desc,c.cid,tc.tcid limit 100
                """,term.id());
        return Map.of("term",term,"rounds",rounds,"pools",popular,"cohorts",people.cohorts(),
                "majors",people.choices("select mid,mname from major where is_del=0 order by mname"));
    }

    public List<Map<String,Object>> windows(int term,int sid) {
        return db.queryForList("""
                select r.title,r.begins_at as starts,r.ends_at as ends from enrollment_round r
                join student s on s.sid=? join classinfo c on s.classid=c.classid join grade g on c.gid=g.gid
                where r.term_id=? and r.enabled=1 and (r.mid is null or r.mid=g.mid) and (r.gid is null or r.gid=g.gid)
                order by r.begins_at
                """,sid,term);
    }
}
