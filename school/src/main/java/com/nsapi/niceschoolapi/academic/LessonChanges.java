package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.service.ActivityService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import java.util.*;
import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

/** Dated changes apply to one period, never to every week of a course. Called under the term change lock. */
@Component
public class LessonChanges {
    public record Time(int week,int day,int period,String room) {}
    private record Range(Integer id,int day,int period,int first,int last,int parity,String room) {}
    private final JdbcTemplate db;
    private final TeachingPlan plan;
    private final ActivityService activity;
    public LessonChanges(JdbcTemplate db,TeachingPlan plan,ActivityService activity) {
        this.db=db;this.plan=plan;this.activity=activity;
    }

    private void valid(Time time) {
        require(time!=null && time.week()>=1 && time.week()<=32 && time.day()>=1 && time.day()<=7 &&
                time.period()>=1 && time.period()<=12,"请核对教学周、星期和节次");
    }
    private Range source(int term,int tcid,Time time) {
        valid(time);
        var rows=db.query("""
                select a.id,s.wid,s.schid,coalesce(a.first_week,q.first_week),coalesce(a.last_week,q.last_week),
                    coalesce(a.parity,q.parity),coalesce(a.room,s.room)
                from lesson_slot s join tch_course t on t.tcid=s.tcid join teaching_task q on q.task_id=t.task_id
                left join lesson_adjustment a on a.tcid=s.tcid and a.base_day=s.wid and a.base_period=s.schid
                where s.tcid=? and t.term_id=? and t.is_del=0 and coalesce(a.hidden,0)=0
                  and coalesce(a.wid,s.wid)=? and coalesce(a.schid,s.schid)=?
                """,(r,i)->new Range(r.getObject(1,Integer.class),r.getInt(2),r.getInt(3),r.getInt(4),
                r.getInt(5),r.getInt(6),r.getString(7)),tcid,term,time.day(),time.period()).stream()
                .filter(s->TeachingPlan.intersects(s.first,s.last,s.parity,time.week(),time.week(),0)).toList();
        require(rows.size()==1 && (time.room()==null || time.room().equals(rows.get(0).room)),"原课次不存在或已变化");
        return rows.get(0);
    }

    public String validate(int term,int tid,String kind,int tcid,Time from,Time to) {
        String name="借用教室";
        boolean booking=kind.equals("ROOM");
        if (!booking) {
            var course=db.queryForList("""
                    select c.cname from tch_course t join course c on c.cid=t.cid
                    where t.tcid=? and t.tid=? and t.term_id=? and t.is_del=0 and t.task_id is not null
                    """,String.class,tcid,tid,term);
            require(course.size()==1,"请指定本人当前学期的教学任务");
            name=course.get(0)+" #"+tcid;
            if (!kind.equals("MAKEUP")) source(term,tcid,from);
            if (kind.equals("CANCEL_LESSON")) return name+" · "+label(from);
        }
        valid(to);
        var room=plan.rooms().stream().filter(r->r.enabled() && r.name().equals(to.room())).findFirst().orElse(null);
        require(room!=null,"教室未开放");
        Set<Integer> groups=Set.of(),peers=Set.of();
        if (!booking) {
            require(db.queryForObject("""
                    select count(*) from teaching_task q join tch_course t on t.task_id=q.task_id
                    where t.tcid=? and q.capacity<=? and q.room_type=?
                    """,Integer.class,tcid,room.capacity(),room.type())==1,"教室座位或类型不符合教学任务要求");
            groups=new HashSet<>(db.queryForList("select classid from tch_class where tcid=? and is_del=0",Integer.class,tcid));
            peers=new HashSet<>(db.queryForList("""
                    select distinct b.tcid from stu_course a join stu_course b on a.sid=b.sid and b.term_id=a.term_id
                    where a.tcid=? and b.tcid<>a.tcid and a.is_del=0 and b.is_del=0
                    """,Integer.class,tcid));
        }
        for (var slot:plan.busy(term)) {
            if (slot.day()!=to.day() || slot.period()!=to.period() ||
                    !TeachingPlan.intersects(slot.firstWeek(),slot.lastWeek(),slot.parity(),to.week(),to.week(),0)) continue;
            if (kind.equals("MOVE") && slot.tcid()==tcid && from.week()==to.week() &&
                    from.day()==to.day() && from.period()==to.period() && !to.room().equals(slot.room())) continue;
            require(slot.tid()!=tid && !to.room().equalsIgnoreCase(slot.room()) && !groups.contains(slot.classid()) &&
                    !peers.contains(slot.tcid()),"教师、教室、行政班或选课学生在目标时段已有安排");
        }
        return name+" · "+label(to)+" "+room.name();
    }

    private String label(Time t) {return "第"+t.week()+"周 星期"+t.day()+" 第"+t.period()+"节";}

    public void apply(int id,int term,int tid,String kind,int tcid,Time from,Time to) {
        validate(term,tid,kind,tcid,from,to);
        if ("ROOM".equals(kind)) {
            db.update("insert into room_booking(case_id,term_id,tid,room,week_no,wid,schid) values(?,?,?,?,?,?,?)",
                    id,term,tid,to.room(),to.week(),to.day(),to.period());
            return;
        }
        Range original;
        if (kind.equals("MAKEUP")) {
            var anchors=db.query("""
                    select wid,schid,room from lesson_slot where tcid=? order by wid,schid limit 1
                    """,(r,i)->new Time(0,r.getInt(1),r.getInt(2),r.getString(3)),tcid);
            require(anchors.size()==1,"教学班课次已变化");
            var anchor=anchors.get(0);
            // An extra occurrence on a new anchor must preserve the original repeating meeting as well.
            db.update("""
                    insert into lesson_adjustment(case_id,tcid,base_day,base_period,wid,schid,room,first_week,last_week,parity)
                    select ?,s.tcid,s.wid,s.schid,s.wid,s.schid,s.room,q.first_week,q.last_week,q.parity
                    from lesson_slot s join tch_course t on t.tcid=s.tcid join teaching_task q on q.task_id=t.task_id
                    where s.tcid=? and s.wid=? and s.schid=? and not exists(select 1 from lesson_adjustment a
                        where a.tcid=s.tcid and a.base_day=s.wid and a.base_period=s.schid)
                    """,id,tcid,anchor.day(),anchor.period());
            original=new Range(null,anchor.day(),anchor.period(),0,0,0,anchor.room());
        } else {
            original=source(term,tcid,from);
            if (original.id!=null) db.update("update lesson_adjustment set hidden=1 where id=?",original.id);
            else insert(id,tcid,original,from,from.week(),from.week(),0,true);
            insert(id,tcid,original,from,original.first,from.week()-1,original.parity,false);
            insert(id,tcid,original,from,from.week()+1,original.last,original.parity,false);
        }
        if (!kind.equals("CANCEL_LESSON")) insert(id,tcid,original,to,to.week(),to.week(),0,false);
        activity.scheduleChanged(tcid);
    }

    private void insert(int id,int tcid,Range source,Time t,int first,int last,int parity,boolean hidden) {
        if (first>last || !TeachingPlan.intersects(first,last,parity,first,last,0)) return;
        db.update("""
                insert into lesson_adjustment(case_id,tcid,base_day,base_period,wid,schid,room,first_week,last_week,parity,hidden)
                values(?,?,?,?,?,?,?,?,?,?,?)
                """,id,tcid,source.day,source.period,t.day(),t.period(),t.room()==null?source.room:t.room(),
                first,last,parity,hidden);
    }
}
