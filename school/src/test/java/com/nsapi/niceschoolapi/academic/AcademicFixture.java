package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.service.CourseEnrollmentService;
import org.junit.Before;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.Assert.assertEquals;

@RunWith(SpringRunner.class)
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:${MYSQL_IT_PORT:3306}/niceschool_academic_it?characterEncoding=UTF-8&serverTimezone=Asia/Shanghai",
        "school.bootstrap-admin=false", "school.seat-recovery=false"
})
@Transactional
public abstract class AcademicFixture {
    @Autowired protected JdbcTemplate db;
    @Autowired protected TeachingPlan plan;
    @Autowired protected CourseEnrollmentService enrollment;

    @Before
    public void seedTeaching() {
        assertEquals("niceschool_academic_it",db.queryForObject("select database()",String.class));
        assertEquals(0,db.queryForObject("select count(*) from sys_user",Integer.class).intValue());
        db.update("insert into department(did,dname) values(1,'Science')");
        db.update("insert into major(mid,mname,did) values(1,'Software',1),(2,'AI',1)");
        db.update("insert into grade(gid,gname,mid) values(1,'2025级',1),(2,'2025级',2)");
        db.update("insert into classinfo(classid,classname,gid,ccount) values(1,'A',1,3),(2,'B',2,1)");
        for (int i=1;i<=4;i++) {
            db.update("""
                    insert into teacher(tid,tchid,tname,tgender,tbirthday,pid,tnation,tcardid,tphone,taddress,entertime)
                    values(?,?,?,'-','1990-01-01',1,'-',?,'-','-','2010-01-01')
                    """,i,"T"+i,"教师"+i,"t"+i);
            db.update("""
                    insert into student(sid,stuid,sname,sgender,sbirthday,pid,snation,scardid,sphone,saddress,entertime,classid)
                    values(?,?,?,'-','2006-01-01',1,'-',?,'-','-','2025-09-01',?)
                    """,i,"S"+i,"学生"+i,"s"+i,i==4?2:1);
            db.update("""
                    insert into course(cid,cname,ccredit,cperiod,cmaxcount,studytype,ctid,did)
                    values(?,?,3,32,1,'选修',1,1)
                    """,i,"课程"+i);
            db.update("insert into course_version(cid,edition,title,credit,hours,study_type) values(?,1,?,3,32,'选修')",
                    i,"课程"+i);
        }
        plan.room(new TeachingPlan.Room("A101",30,"普通教室","东校区",true));
        plan.room(new TeachingPlan.Room("B201",40,"普通教室","西校区",true));
    }

    protected int task(int cid,int tid,int classid,int limit,int parity,int span) {
        return plan.create(new TeachingPlan.Request(1,cid,tid,classid,limit,true,1,16,parity,span,1,"普通教室",1));
    }

    protected TeachingPlan.Placement placement(int id,int day,int period,String room) {
        return new TeachingPlan.Placement(id,1,List.of(new TeachingPlan.Meeting(day,period,room)));
    }

    protected int publish(int task,int day,int period,String room) {
        plan.place(List.of(placement(task,day,period,room)));
        return db.queryForObject("select tcid from tch_course where task_id=?",Integer.class,task);
    }
}
