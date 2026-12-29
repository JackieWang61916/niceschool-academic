package com.nsapi.niceschoolapi.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Service
public class ActivityService {
    private final JdbcTemplate db;
    public ActivityService(JdbcTemplate db) { this.db = db; }

    public void log(String actor, String action, String resource, String outcome) {
        db.update("insert into activity_log(actor,action_name,resource_key,outcome) values(?,?,?,?)",
                actor,action,resource,outcome);
    }
    public void notifyRole(String role, String title, String destination) {
        db.update("insert into user_notice(role_name,title,destination) values(?,?,?)", role,title,destination);
    }
    private String shortTitle(String title) {
        return title.codePointCount(0,title.length())<=200 ? title : title.substring(0,title.offsetByCodePoints(0,199))+"…";
    }
    public void notifyLogin(String login, String title, String destination) {
        db.update("""
                insert into user_notice(user_id,title,destination)
                select id,?,? from sys_user where login_name=? and del_flag=false
                """,shortTitle(title),destination,login);
    }
    public void notifyStudent(int sid, String title, String destination) {
        db.update("""
                insert into user_notice(user_id,title,destination)
                select u.id,?,? from student s join sys_user u on s.stuid=u.login_name
                where s.sid=? and u.del_flag=false and s.is_del=0
                """,shortTitle(title),destination,sid);
    }
    public void notifyStudents(Map<Integer,String> titles, String destination) {
        if (titles.isEmpty()) return;
        List<Object> args=new ArrayList<>();
        titles.forEach((sid,title)->{
            args.add(sid);
            args.add(shortTitle(title));
        });
        args.add(destination);
        args.addAll(titles.keySet());
        String cases="when ? then ? ".repeat(titles.size());
        String ids=String.join(",",Collections.nCopies(titles.size(),"?"));
        db.update("""
                insert into user_notice(user_id,title,destination)
                select u.id,case s.sid %s end,? from student s join sys_user u on s.stuid=u.login_name
                where s.sid in (%s) and u.del_flag=false and s.is_del=0 order by s.sid
                """.formatted(cases,ids),args.toArray());
    }

    public void scheduleChanged(int section) {
        db.update("""
                insert into user_notice(user_id,title,destination)
                select distinct u.id,'已选课程调整了时间或教室，请核对课表','/home/timetable'
                from stu_course sc join student s on sc.sid=s.sid join sys_user u on u.login_name=s.stuid
                where sc.tcid=? and sc.is_del=0 and u.del_flag=false and s.is_del=0
                """,section);
        db.update("""
                insert into user_notice(user_id,title,destination)
                select u.id,'您的授课安排已调整，请核对课表','/home/timetable?as=teacher'
                from tch_course tc join teacher t on t.tid=tc.tid join sys_user u on u.login_name=t.tchid
                where tc.tcid=? and u.del_flag=false
                """,section);
    }

    private static final String VISIBLE = """
            (n.user_id=? or (n.user_id is null and exists(
                select 1 from sys_user_role ur join sys_role r on ur.role_id=r.id and r.del_flag=false
                where ur.user_id=? and r.name=n.role_name)))
            """;
    private static final String FEED = " from user_notice n left join notice_read seen on seen.notice_id=n.notice_id"
            + " and seen.user_id=? where " + VISIBLE;
    public long unread(String user) {
        return db.queryForObject("select count(*)" + FEED + " and seen.notice_id is null",Long.class,user,user,user);
    }
    public Map<String,Object> inbox(String user, int page, int limit, boolean onlyUnread) {
        int size = size(limit);
        String query = FEED + (onlyUnread ? " and seen.notice_id is null" : "");
        var count = db.queryForObject("select count(*)" + query,Long.class,user,user,user);
        return Map.of("count",count,"unread",onlyUnread ? count : unread(user),"code",0,"data",
                db.queryForList("select n.notice_id as id,n.title,n.destination,n.created_at as createdAt,"
                + "seen.read_at as readAt" + query + " order by n.notice_id desc limit ? offset ?",
                        user,user,user,size,offset(page,size)));
    }
    @Transactional
    public void mark(String user, long id, boolean all) {
        require(id>0,"通知编号无效");
        // For 'all', the client passes the most recent notice it has seen. New items stay unread.
        String boundary = all ? " and n.notice_id<=?" : " and n.notice_id=?";
        if (!all) require(db.queryForObject("select count(*) from user_notice n where " + VISIBLE + boundary,
                Integer.class,user,user,id)==1,"没有可读的通知");
        db.update("insert ignore into notice_read(user_id,notice_id) select ?,n.notice_id from user_notice n where "
                + VISIBLE + boundary,user,user,user,id);
    }

    public List<Map<String,Object>> recent() {
        return db.queryForList("""
            select event_id as id,actor,action_name as actionName,outcome,occurred_at as occurredAt
            from activity_log order by event_id desc limit 4
            """);
    }

    public Map<String,Object> logs(String keyword, String outcome, int page, int limit) {
        int size = size(limit);
        String where = " where 1=1";
        List<Object> params = new ArrayList<>();
        if (keyword!=null && !keyword.isBlank()) {
            where += " and (actor like ? or action_name like ? or resource_key like ?)";
            String q = "%" + keyword.trim() + "%";
            params.addAll(List.of(q,q,q));
        }
        if (outcome!=null && !outcome.isBlank()) { where += " and outcome=?"; params.add(outcome); }
        var count = db.queryForObject("select count(*) from activity_log" + where, Long.class,params.toArray());
        params.add(size);
        params.add(offset(page,size));
        return Map.of("code",0,"count",count,"data",db.queryForList("""
                select event_id as id,actor,action_name as actionName,resource_key as resourceKey,
                    outcome,occurred_at as occurredAt from activity_log
                """ + where + " order by event_id desc limit ? offset ?",params.toArray()));
    }

    public record Match(String type, int id, String name, String code) {}
    public List<Match> search(String input) {
        String keyword = input.trim();
        require(keyword.length()>=1 && keyword.length()<=60,"请输入 1 到 60 个字符");
        // Names are literal, including any % or _ entered by the administrator.
        String value = "%" + keyword.replace("!", "!!").replace("%","!%").replace("_","!_") + "%";
        Integer courseId;
        try { courseId = Integer.valueOf(keyword); } catch (NumberFormatException ignored) { courseId = null; }
        return db.query("""
                (select '学生' kind,sid id,sname label,stuid code from student where is_del=0
                  and (sname like ? escape '!' or stuid like ? escape '!') order by sid limit 6)
                union all
                (select '教师',tid,tname,tchid from teacher where is_del=0
                  and (tname like ? escape '!' or tchid like ? escape '!') order by tid limit 6)
                union all
                (select '课程',cid,cname,null from course where is_del=0
                  and (cname like ? escape '!' or cid=?) order by cid limit 6)
                """,(r,i) -> new Match(r.getString(1),r.getInt(2),r.getString(3),r.getString(4)==null ? r.getString(2) : r.getString(4)),
                value,value,value,value,value,courseId);
    }
    private int size(int limit) { return Math.max(1,Math.min(100,limit)); }
    private long offset(int page, int limit) { return (Math.max(1L,page)-1)*limit; }
}
