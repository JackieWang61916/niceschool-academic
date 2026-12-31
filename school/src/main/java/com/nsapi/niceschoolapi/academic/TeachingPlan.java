package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.service.ActivityService;
import com.nsapi.niceschoolapi.service.SectionService;
import com.nsapi.niceschoolapi.service.TermService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

import static com.nsapi.niceschoolapi.academic.Academics.text;
import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Service
public class TeachingPlan {
    public record Request(int term, int cid, int tid, int classid, int capacity, boolean open,
                          int firstWeek, int lastWeek, int parity, int span, int frequency,
                          String roomType, Integer preferredDay) {}
    public record Task(int id, int revision, String state, Request request, String course, String teacher,
                       String group, Integer section, int used) {}
    public record Room(String name,int capacity,String type,String campus,boolean enabled) {}
    public record Meeting(int day,int period,String room) {}
    public record Placement(int taskId,int revision,List<Meeting> meetings) {}
    public record Block(int tcid,int tid,int classid,int day,int period,String room,int firstWeek,int lastWeek,
                        int parity,String course) {}
    public record Withdrawal(int taskId,int revision) {}

    private final Academics data;
    private final JdbcTemplate db;
    private final TermService terms;
    private final SectionService sections;
    private final ActivityService activity;
    public TeachingPlan(Academics data, JdbcTemplate db, TermService terms, SectionService sections, ActivityService activity) {
        this.data=data; this.db=db; this.terms=terms; this.sections=sections; this.activity=activity;
    }

    public List<Task> tasks(int term) {
        return db.query("""
                select q.*,c.cname,t.tname,b.classname,tc.tcid,
                 (select count(*) from stu_course sc where sc.term_id=q.term_id and sc.tcid=tc.tcid and sc.is_del=0) enrolled
                from teaching_task q join course c on q.cid=c.cid join teacher t on q.tid=t.tid
                join classinfo b on q.classid=b.classid left join tch_course tc on q.task_id=tc.task_id and tc.is_del=0
                where q.term_id=? and q.state<>'CANCELLED' order by q.task_id desc
                """,(r,i)->new Task(r.getInt("task_id"),r.getInt("revision"),r.getString("state"),
                new Request(term,r.getInt("cid"),r.getInt("tid"),r.getInt("classid"),r.getInt("capacity"),
                        r.getBoolean("open_to_all"),r.getInt("first_week"),r.getInt("last_week"),r.getInt("parity"),
                        r.getInt("span_count"),r.getInt("frequency"),r.getString("room_type"),r.getObject("preferred_day",Integer.class)),
                r.getString("cname"),r.getString("tname"),r.getString("classname"),r.getObject("tcid",Integer.class),
                r.getInt("enrolled")),term);
    }

    public List<Room> rooms() {
        return db.query("select name,capacity,room_type,campus,enabled from teaching_room order by campus,name",
                (r,i)->new Room(r.getString(1),r.getInt(2),r.getString(3),r.getString(4),r.getBoolean(5)));
    }

    public List<Block> busy(int term) {
        var results=db.query("""
                select a.tcid,a.tid,cl.classid,a.wid,a.schid,a.room,a.first_week,a.last_week,a.parity,c.cname
                from academic_slot a join course c on c.cid=a.cid join tch_class cl on cl.tcid=a.tcid and cl.is_del=0
                where a.term_id=? and a.is_del=0 order by a.tcid,a.wid,a.schid
                """,(r,i)->new Block(r.getInt(1),r.getInt(2),r.getInt(3),r.getInt(4),r.getInt(5),r.getString(6),
                r.getInt(7),r.getInt(8),r.getInt(9),r.getString(10)),term);
        results.addAll(db.query("select id,tid,wid,schid,room,week_no from room_booking where term_id=?",
                (r,i)->new Block(-r.getInt(1),r.getInt(2),-1,r.getInt(3),r.getInt(4),r.getString(5),
                        r.getInt(6),r.getInt(6),0,"教室借用"),term));
        return results;
    }

    public Map<String,Object> board() {
        var term=terms.current();
        return Map.of("tasks",tasks(term.id()),"rooms",rooms(),"term",term,"busy",busy(term.id()),
                "courses",data.courses(),"teachers",data.choices("""
                  select tid,concat(tname,' · ',tchid) from teacher where is_del=0 and tchstate=0 order by tname
                """),"groups",data.choices("""
                  select b.classid,concat(m.mname,' · ',g.gname,' · ',b.classname) from classinfo b
                  join grade g on g.gid=b.gid join major m on m.mid=g.mid
                  where b.is_del=0 and g.is_del=0 and m.is_del=0 order by b.classid
                """));
    }

    @Transactional
    public void room(Room room) {
        int term=terms.forChange().id();
        String name=text(room.name(),60,"教室名称");
        String campus=text(room.campus(),50,"校区");
        if (!room.enabled()) require(db.queryForObject("select count(*) from room_booking where term_id=? and room=?",
                Integer.class,term,name)==0,"教室已有借用记录");
        String kind=text(room.type(),30,"教室类型");
        require(room.capacity()>=1 && room.capacity()<=3000,"请填写 1 至 3000 个座位");
        require(db.queryForObject("""
                select count(*) from academic_slot a left join teaching_task q on a.task_id=q.task_id
                where a.term_id=? and a.is_del=0 and a.room=? and (?=0 or q.capacity>? or q.room_type<>?)
                """,Integer.class,term,name,room.enabled()?1:0,room.capacity(),kind)==0,"当前排课依赖这间教室，请先调课");
        require(db.queryForObject("""
                select count(*) from exam_hall h join exam_session e on e.exam_id=h.exam_id
                join exam_seat x on x.exam_id=h.exam_id and x.room=h.room
                where e.active=1 and e.ends_at>current_timestamp and h.room=? and (?=0 or x.seat_no>?)
                """,Integer.class,name,room.enabled()?1:0,room.capacity())==0,"已发布的考试需要该教室和座位");
        if (db.queryForObject("select count(*) from teaching_room where name=?",Integer.class,name)>0)
            db.update("update teaching_room set capacity=?,room_type=?,campus=?,enabled=? where name=?",
                    room.capacity(),kind,campus,room.enabled()?1:0,name);
        else db.update("insert into teaching_room(name,capacity,room_type,campus,enabled) values(?,?,?,?,?)",
                name,room.capacity(),kind,campus,room.enabled()?1:0);
    }

    @Transactional
    public int create(Request q) {
        require(q.term()==terms.forChange().id(),"当前学期已变化");
        require(q.capacity()>0 && q.capacity()<=3000 && q.span()>=1 && q.span()<=4 && q.frequency()>=1
                && q.frequency()<=5,"人数或每周课次不合法");
        require(q.firstWeek()>=1 && q.lastWeek()<=32 && q.firstWeek()<=q.lastWeek()
                && q.parity()>=0 && q.parity()<=2 && intersects(q.firstWeek(),q.lastWeek(),q.parity(),1,32,0),
                "周次范围内没有有效教学周");
        require(q.preferredDay()==null || (q.preferredDay()>=1 && q.preferredDay()<=7),"期望星期无效");
        require(q.roomType()!=null && q.roomType().equals(text(q.roomType(),30,"教室类型")),"请填写有效教室类型");
        validatePeople(q);
        return data.create("""
                insert into teaching_task(term_id,cid,tid,classid,capacity,open_to_all,first_week,last_week,parity,
                  span_count,frequency,room_type,preferred_day) values(?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,q.term(),q.cid(),q.tid(),q.classid(),q.capacity(),q.open()?1:0,q.firstWeek(),q.lastWeek(),q.parity(),
                q.span(),q.frequency(),q.roomType(),q.preferredDay());
    }

    private int validatePeople(Request q) {
        data.id("select cid from course where cid=? and is_del=0 and cstate=0 for update",q.cid(),"课程未开放");
        data.id("select tid from teacher where tid=? and is_del=0 and tchstate=0 for update",q.tid(),"教师不在职");
        return data.id("select gid from classinfo where classid=? and is_del=0 for update",q.classid(),"班级不存在");
    }

    public static boolean intersects(int from,int to,int parity,int otherFrom,int otherTo,int otherParity) {
        if (parity!=0 && otherParity!=0 && parity!=otherParity) return false;
        int start=Math.max(from,otherFrom),end=Math.min(to,otherTo);
        int cycle=Math.max(parity,otherParity);
        return start<=end && (start<end || cycle==0 || start%2==cycle%2);
    }

    public static boolean hits(Request q, Meeting m, Block block) {
        return m.day()==block.day() && m.period()<=block.period() && m.period()+q.span()>block.period()
                && intersects(q.firstWeek(),q.lastWeek(),q.parity(),block.firstWeek(),block.lastWeek(),block.parity());
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void place(List<Placement> choices) {
        require(choices!=null && !choices.isEmpty() && choices.size()<=200,"请提交 1 至 200 个教学班");
        int term=terms.forChange().id();
        List<Task> tasks=tasks(term);
        var rooms=rooms();
        Set<Integer> seen=new HashSet<>();
        for (var p:choices) {
            require(p!=null && seen.add(p.taskId()),"排课记录重复");
            Task task=tasks.stream().filter(x->x.id()==p.taskId()).findFirst().orElse(null);
            require(task!=null && task.revision()==p.revision(),"任务已变更或学期已切换，请刷新");
            Request q=task.request();
            int gid=validatePeople(q);
            require(p.meetings()!=null && p.meetings().size()==q.frequency(),"每周课次与开课计划不符");
            Set<Integer> days=new HashSet<>();
            Set<Integer> peers=peers(task.section());
            var occupied=busy(term);
            for (var m:p.meetings()) {
                require(m!=null && m.day()>=1 && m.day()<=7 && days.add(m.day())
                        && m.period()>=1 && m.period()+q.span()-1<=12,"请按不同星期安排课次且勿跨越当日最后一节");
                require(rooms.stream().anyMatch(r->r.enabled() && r.name().equals(m.room())
                        && r.type().equals(q.roomType()) && r.capacity()>=q.capacity()),"教室已停用、类型不符或座位不足");
                for (Block block:occupied) {
                    if (Objects.equals(task.section(),block.tcid()) || !hits(q,m,block)) continue;
                    String reason=block.tid()==q.tid()?"教师":block.classid()==q.classid()?"班级":
                            m.room().equalsIgnoreCase(block.room())?"教室":peers.contains(block.tcid())?"已选学生":null;
                    require(reason==null,reason+"与《"+block.course()+"》的第 "+block.period()+" 节冲突");
                }
            }
            persist(task,gid,p.meetings());
        }
    }

    private Set<Integer> peers(Integer section) {
        if (section==null) return Set.of();
        return new HashSet<>(db.queryForList("""
                select distinct b.tcid from stu_course a join stu_course b on b.sid=a.sid and b.term_id=a.term_id
                where a.tcid=? and a.is_del=0 and b.is_del=0 and b.tcid is not null
                """,Integer.class,section));
    }

    private void persist(Task task,int gid,List<Meeting> meetings) {
        Request q=task.request();
        Meeting first=meetings.get(0);
        int tcid;
        if (task.section()==null) {
            tcid=data.create("""
                    insert into tch_course(task_id,tid,cid,wid,schid,gid,term_id,room,open_to_all)
                    values(?,?,?,?,?,?,?,?,?)
                    """,task.id(),q.tid(),q.cid(),first.day(),first.period(),gid,q.term(),first.room(),q.open()?1:0);
            db.update("insert into tch_class(tid,classid,tcid) values(?,?,?)",q.tid(),q.classid(),tcid);
        } else {
            tcid=task.section();
            require(db.queryForObject("select count(*) from lesson_adjustment where tcid=?",Integer.class,tcid)==0,
                    "已有周次调停课记录，请按单次课调整");
            db.update("delete from lesson_slot where tcid=?",tcid);
            db.update("update tch_course set wid=?,schid=?,room=? where tcid=?",first.day(),first.period(),first.room(),tcid);
        }
        for (Meeting m:meetings) for (int i=0;i<q.span();i++)
            db.update("insert into lesson_slot(tcid,wid,schid,room) values(?,?,?,?)",tcid,m.day(),m.period()+i,m.room());
        db.update("update teaching_task set state='PUBLISHED',revision=revision+1 where task_id=?",task.id());
        sections.linkPending(q.term(),null,q.cid());
        if (task.section()!=null) activity.scheduleChanged(tcid);
    }

    @Transactional
    public void withdraw(Withdrawal input) {
        int term=terms.forChange().id();
        var sectionsForTask=db.queryForList("select tcid from tch_course where task_id=? and term_id=? and is_del=0 for update",
                Integer.class,input.taskId(),term);
        for (int section:sectionsForTask) {
            require(!sections.hasStudents(section),"已有学生选课，不能撤销");
            require(db.queryForObject("select count(*) from seat_wait where tcid=? and live=1",Integer.class,section)==0,
                    "仍有候补学生，不能撤销");
            db.update("update tch_class set is_del=1 where tcid=?",section);
            db.update("update tch_course set is_del=1 where tcid=?",section);
        }
        require(db.update("""
                update teaching_task set state='CANCELLED',revision=revision+1
                where term_id=? and task_id=? and revision=? and state<>'CANCELLED'
                """,term,input.taskId(),input.revision())==1,"开课任务已变更，请刷新");
    }
}
