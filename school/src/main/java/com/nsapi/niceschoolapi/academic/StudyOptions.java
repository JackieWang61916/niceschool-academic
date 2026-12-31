package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.entity.SelectCourseVo;
import com.nsapi.niceschoolapi.service.SelectCourseService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.*;

@Service
public class StudyOptions {
    public record Meeting(int day,int period,int first,int last,int parity,String room) {
        public boolean occurs(int week) {
            return week>=first && week<=last && (parity==0 || week%2==parity%2);
        }
        boolean overlaps(Meeting other) {
            return day==other.day && period==other.period &&
                    TeachingPlan.intersects(first,last,parity,other.first,other.last,other.parity);
        }
    }
    public record Offer(int cid,int tcid,String name,String teacher,BigDecimal credits,int left,
                        List<Meeting> times,boolean required,boolean planned,String blocked) {
        public boolean clashes(Offer other) {
            return cid==other.cid || times.stream().anyMatch(x->other.times.stream().anyMatch(x::overlaps));
        }
    }
    public record Board(int term,BigDecimal current,BigDecimal limit,List<Meeting> occupied,List<Offer> offers) {}

    private final JdbcTemplate db;
    private final SelectCourseService catalog;
    private final CreditLedger ledger;
    public StudyOptions(JdbcTemplate db,SelectCourseService catalog,CreditLedger ledger) {
        this.db=db; this.catalog=catalog; this.ledger=ledger;
    }

    public Board board(String login,int sid,int term) {
        var progress=ledger.progress(sid);
        var limit=progress.plan()==null?BigDecimal.valueOf(100):progress.plan().limit();
        var current=db.queryForObject("""
                select coalesce(sum(coalesce(v.credit,c.ccredit)),0) from stu_course sc
                join course c on sc.cid=c.cid left join course_version v on v.cid=sc.cid and v.edition=sc.edition
                where sc.sid=? and sc.term_id=? and sc.is_del=0
                """,BigDecimal.class,sid,term);
        var occupied=db.query("""
                select a.wid,a.schid,a.first_week,a.last_week,a.parity,a.room
                from stu_course sc join academic_slot a on a.tcid=sc.tcid and a.term_id=sc.term_id and a.is_del=0
                where sc.sid=? and sc.term_id=? and sc.is_del=0
                """,(r,i)->new Meeting(r.getInt(1),r.getInt(2),r.getInt(3),r.getInt(4),r.getInt(5),r.getString(6)),sid,term);
        Map<Integer,CreditLedger.Course> targets=new HashMap<>();
        for (var c:progress.courses()) targets.put(c.cid(),c);
        var taken=new HashSet<>(db.queryForList("select cid from stu_course where term_id=? and sid=? and is_del=0",Integer.class,term,sid));
        var filter=new SelectCourseVo();
        filter.setStuid(login);
        List<Offer> courses=new ArrayList<>();
        for (var row:catalog.sel(filter)) {
            var goal=targets.get(row.getCid());
            var meetings=row.getMeetings().stream().map(m->new Meeting(m.wid(),m.schid(),m.firstWeek(),m.lastWeek(),m.parity(),m.room())).toList();
            if (meetings.isEmpty()) meetings=List.of(new Meeting(row.getWid(),row.getSchid(),1,32,0,row.getRoom()));
            String blocked=taken.contains(row.getCid())?"已选":row.getReservedRound()!=null?"志愿选课":row.isExamScheduled()?"已排考":
                    row.getConflict()!=null?"与已选课冲突":row.getWaiting()>0?"候补中":
                    row.getCselcount()>=row.getCmaxcount()?"已满":"";
            courses.add(new Offer(row.getCid(),row.getTcid(),row.getCname(),row.getTname(),row.getCcredit(),
                    Math.max(0,row.getCmaxcount()-row.getCselcount()),meetings,
                    goal!=null && goal.required() && goal.earned().compareTo(goal.credit())<0,
                    goal!=null && goal.earned().compareTo(goal.credit())<0,blocked));
        }
        courses.sort(Comparator.comparingInt((Offer o)->o.required?0:o.planned?1:2).thenComparingInt(Offer::tcid));
        return new Board(term,current,limit,occupied,courses);
    }
}
