package com.nsapi.niceschoolapi.service;

import com.nsapi.niceschoolapi.entity.TchCourseVO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Service
public class SchedulePlanner {
    private final JdbcTemplate db;
    private final TermService terms;
    private final ActivityService activity;
    private final TchCourseService teaching;

    public SchedulePlanner(JdbcTemplate db, TermService terms, TchCourseService teaching, ActivityService activity) {
        this.activity = activity;
        this.db = db;
        this.terms = terms;
        this.teaching = teaching;
    }

    public record Occupancy(int wid, int schid, String reason, String cname, String tname, String classname) {}
    public record Move(int tcid, int wid, int schid, String room, int sourceWid, int sourceSchid) {}
    public record Batch(List<Integer> sections, int classid, int shift) {}

    public List<Occupancy> occupied(Integer tid, Integer classid, String room, Integer moving) {
        var slots=db.query("""
                select distinct tc.wid,tc.schid,
                  case when tc.tid=? then '教师已有课' when cl.classid=? then '班级已有课'
                       when tc.room=? then '教室已占用' else '已选学生有课' end reason,
                  c.cname,t.tname,ci.classname
                from academic_slot tc join tch_class cl on tc.tcid=cl.tcid and cl.is_del=0
                join classinfo ci on ci.classid=cl.classid join teacher t on t.tid=tc.tid
                join course c on c.cid=tc.cid
                where tc.term_id=? and tc.is_del=0 and tc.tcid<>? and
                 (tc.tid=? or cl.classid=? or tc.room=? or exists(
                    select 1 from stu_course a join stu_course b on a.sid=b.sid and a.term_id=b.term_id
                    where a.tcid=? and b.tcid=tc.tcid and a.is_del=0 and b.is_del=0))
                """, (r,i) -> new Occupancy(r.getInt(1), r.getInt(2), r.getString(3), r.getString(4),
                        r.getString(5), r.getString(6)), tid, classid, normalize(room), terms.current().id(),
                moving == null ? -1 : moving, tid, classid, normalize(room), moving);
        slots.addAll(db.query("select wid,schid,week_no from room_booking where term_id=? and (tid=? or room=?)",
                (r,i)->new Occupancy(r.getInt(1),r.getInt(2),"已有教室借用","第"+r.getInt(3)+"周","",""),
                terms.current().id(),tid,normalize(room)));
        return slots;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void move(Move move) {
        int term = terms.forChange().id();
        require(db.queryForObject("select count(*) from tch_course where tcid=? and task_id is not null",
                Integer.class,move.tcid())==0,"多时段教学班请在教学计划中整体调整");
        var source = db.queryForList("""
                select tc.tid,cl.classid from tch_course tc join tch_class cl on tc.tcid=cl.tcid
                where tc.tcid=? and tc.is_del=0 and cl.is_del=0 and tc.term_id=? and tc.wid=? and tc.schid=? for update
                """, move.tcid(), term, move.sourceWid(), move.sourceSchid());
        require(!source.isEmpty(), "原课表已经变化，请刷新课表。");
        require(db.queryForObject("select count(*) from weeks w, schedule z where w.wid=? and z.schid=?",
                Integer.class, move.wid(), move.schid()) == 1, "上课时间无效");
        String room = normalize(move.room());
        require(room == null || db.queryForObject("select count(*) from teaching_room where name=? and enabled=1",
                Integer.class,room) == 1, "请选择可用教室");
        for (var group : source) {
            var conflicts = occupied(((Number)group.get("tid")).intValue(),
                    ((Number)group.get("classid")).intValue(), room, move.tcid());
            for (var conflict : conflicts) {
                require(conflict.wid()!=move.wid() || conflict.schid()!=move.schid(),
                        conflict.reason() + " · " + conflict.classname() + "《" + conflict.cname() + "》" + conflict.tname());
            }
        }
        db.update("update tch_course set wid=?,schid=?,room=? where tcid=? and term_id=?",
                move.wid(),move.schid(),room,move.tcid(),term);
        activity.scheduleChanged(move.tcid());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public int copy(Batch batch) {
        require(batch.sections()!=null && !batch.sections().isEmpty() && batch.sections().size()<=100
                && batch.shift()>=1 && batch.shift()<=6, "请选择源教学班以及 1 至 6 天的偏移量");
        int term = terms.forChange().id();
        List<Integer> grade = db.queryForList("select gid from classinfo where classid=? and is_del=0",Integer.class,batch.classid());
        require(grade.size()==1, "目标班级无效");
        int count = 0;
        for (Integer section : new LinkedHashSet<>(batch.sections())) {
            List<TchCourseVO> sources = db.query("""
                    select tid,cid,wid,schid,room from tch_course where tcid=? and is_del=0 and task_id is null and term_id=?
                    """, (r,i) -> {
                var assignment = new TchCourseVO();
                assignment.setTid(r.getInt("tid"));
                assignment.setCid(r.getInt("cid"));
                assignment.setWid((r.getInt("wid")-1 + batch.shift())%7+1);
                assignment.setSchid(r.getInt("schid"));
                assignment.setRoom(r.getString("room"));
                assignment.setClassid(batch.classid());
                assignment.setGid(grade.get(0));
                return assignment;
            }, section, term);
            require(sources.size() == 1 && teaching.assign(sources.get(0)),
                    "教学班 " + section + " 与目标课表冲突或已失效，本次未复制任何课程。");
            count++;
        }
        return count;
    }

    public List<Map<String,Object>> rooms() {
        return db.queryForList("select name,enabled from teaching_room order by name");
    }

    @Transactional
    public void room(String name, boolean enabled) {
        require(name != null && !name.isBlank() && name.strip().length()<=60, "请输入 1 至 60 字的教室名");
        name=name.strip();
        int term = terms.forChange().id();
        if (!enabled) {
            require(db.queryForObject("""
                    select count(*) from exam_hall h join exam_session e on e.exam_id=h.exam_id
                    where e.active=1 and e.ends_at>current_timestamp and h.room=?
                    """,Integer.class,name)==0,"教室仍有考试安排");
            require(db.queryForObject("select count(*) from academic_slot where term_id=? and room=? and is_del=0",
                    Integer.class,term,name)==0,"教室仍有排课，请先调课。");
        }
        if (db.queryForObject("select count(*) from teaching_room where name=?", Integer.class, name)==0) {
            require(enabled,"教室不存在");
            db.update("insert into teaching_room(name,enabled) values(?,1)",name);
        } else db.update("update teaching_room set enabled=? where name=?",enabled,name);
    }
    private String normalize(String room) { return room==null || room.isBlank() ? null : room.strip(); }
}
