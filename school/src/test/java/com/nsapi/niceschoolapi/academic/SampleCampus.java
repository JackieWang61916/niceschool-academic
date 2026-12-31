package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.util.PasswordStorage;
import com.nsapi.niceschoolapi.service.CourseEnrollmentService;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

/** Synthetic rows only. This fixture lives in the test source set and is never packaged in the application. */
public final class SampleCampus {
    public static final String ADMIN="demo-admin",TEACHER="2025001",STUDENT="20250001";
    private final JdbcTemplate db;
    private final ApplicationContext ctx;
    public SampleCampus(ApplicationContext ctx) { this.ctx=ctx; db=ctx.getBean(JdbcTemplate.class); }

    public void install(String password) {
        String schema=db.queryForObject("select database()",String.class);
        if (schema==null || !(schema.equals("niceschool_academic_demo") || schema.matches("ns_http_[a-f0-9]{32}"))
                || password==null || password.length()<16)
            throw new IllegalArgumentException("只允许在独立演示库或临时验收库中生成示例");
        new TransactionTemplate(ctx.getBean(PlatformTransactionManager.class)).executeWithoutResult(tx->{
            for (String table:List.of("sys_user","student","teacher","course","department","teaching_room")) {
                if (db.queryForObject("select count(*) from "+table,Integer.class)!=0)
                    throw new IllegalStateException("已有数据，停止生成示例");
            }
            populate(password);
        });
    }

    private void account(String login,String name,String role,PasswordStorage.Stored pwd) {
        String id="sample-"+login;
        db.update("""
                insert into sys_user(id,login_name,nick_name,password,salt,locked,is_admin,del_flag,create_date)
                values(?,?,?,?,?,0,?,0,current_timestamp)
                """,id,login,name,pwd.digest(),pwd.salt(),role.equals("admin")?1:0);
        db.update("insert into sys_user_role(user_id,role_id) values(?,?)",id,role);
    }

    private void populate(String password) {
        db.update("update academic_term set name='春季学期' where term_id=1");
        db.update("insert into department(did,dname,dcount) values(1,'计算机与信息学院',8),(2,'人文学院',4)");
        db.update("insert into major(mid,mname,did,mcount) values(1,'软件工程',1,8),(2,'汉语言文学',2,4)");
        db.update("insert into grade(gid,gname,mid,gcount) values(1,'2025级',1,8),(2,'2025级',2,4)");
        db.update("insert into classinfo(classid,classname,gid,ccount) values(1,'软件 2501 班',1,8),(2,'中文 2501 班',2,4)");
        account(ADMIN,"演示管理员","admin",PasswordStorage.hash(password.toCharArray()));
        String[] teachers={"陈知行","周书言","林清宁","宋若南","许砚秋","方明远"};
        for(int i=1;i<=teachers.length;i++) {
            db.update("""
                    insert into teacher(tid,tchid,tname,tgender,tbirthday,pid,tnation,tcardid,tphone,taddress,entertime)
                    values(?,?,?,?,'1990-01-01',1,'汉族',?,'-','演示校区','2025-09-01')
                    """,i,Integer.toString(2025000+i),teachers[i-1],i%2==0?"女":"男","sample-teacher-"+i);
        }
        account(TEACHER,teachers[0],"teacher",PasswordStorage.hash(password.toCharArray()));
        String[] names={"林知禾","俞思齐","周远舟","罗嘉宁","孙星野","田北辰","邵清和","秦晓川","戴知微","张木言","顾念初","徐晨曦"};
        for (int i=1;i<=names.length;i++) student(i,Integer.toString(20250000+i),names[i-1],i<=8?1:2);
        account(STUDENT,names[0],"student",PasswordStorage.hash(password.toCharArray()));

        String[] courses={"数据结构与算法","数据库系统原理","大学写作","机器学习基础","中国现代文学","软件工程实践","计算机网络","交互设计","云计算基础","信息检索"};
        for (int i=1;i<=courses.length;i++) course(i,courses[i-1],i==3||i==5?2:1,i==3?2:3,40);
        db.update("""
                insert into newsinfo(ntitle,ncontent,nauthor) values
                ('春季学期选课与候补安排','请先核对培养方案和课程时间。满员课程可申请候补。','教务处'),
                ('学业预审开放查询','在教学运行中查看课程要求和个人学业报告。','教学服务中心'),
                ('考试安排查询提示','请提前核对考场和座位号。','考务办公室')
                """);
        var plans=ctx.getBean(CurriculumService.class);
        int plan=plans.create(new CurriculumService.Draft(1,"软件工程本科培养方案",BigDecimal.valueOf(11),
                BigDecimal.valueOf(24),BigDecimal.valueOf(60),
                List.of(new CurriculumService.Module("专业核心",BigDecimal.valueOf(6)),
                        new CurriculumService.Module("通识选修",BigDecimal.valueOf(2)),
                        new CurriculumService.Module("实践教学",BigDecimal.valueOf(3))),
                List.of(new CurriculumService.Unit(1,"专业核心",1,true,null,null),
                        new CurriculumService.Unit(2,"专业核心",2,true,null,null),
                        new CurriculumService.Unit(3,"通识选修",2,false,null,5),
                        new CurriculumService.Unit(6,"实践教学",4,true,1,null),
                        new CurriculumService.Unit(7,"专业核心",3,false,1,null)),4,"BEST",BigDecimal.valueOf(2)),ADMIN);
        plans.decide(new CurriculumService.Decision(plan,true),ADMIN);

        var teaching=ctx.getBean(TeachingPlan.class);
        teaching.room(new TeachingPlan.Room("博学楼 201",48,"普通教室","主校区",true));
        teaching.room(new TeachingPlan.Room("知行楼 306",36,"机房","主校区",true));
        teaching.room(new TeachingPlan.Room("文华楼 102",60,"普通教室","东校区",true));
        var enrollment=ctx.getBean(CourseEnrollmentService.class);
        for (int i=1;i<=8;i++) {
            int teacher=i==2?1:Math.min(i,6);
            int group=i==5?2:1;
            boolean lab=i==2 || i==6;
            int id=teaching.create(new TeachingPlan.Request(1,i,teacher,group,i==3?4:32,i==3,1,16,
                    i==7?1:0,i==3?1:2,1,lab?"机房":"普通教室",1+(i-1)%5));
            if (i>=6) continue;
            int day=i==3?4:i==4?5:i==5?1:i;
            int start=i==3?6:i==5?4:i==2?3:1;
            String room=lab?"知行楼 306":i==5?"文华楼 102":"博学楼 201";
            teaching.place(List.of(new TeachingPlan.Placement(id,1,List.of(new TeachingPlan.Meeting(day,start,room)))));
            int section=section(id);
            int count=i==3?4:i==4?5:i==5?4:8;
            for (int n=0;n<count;n++) {
                int student=group==1?1+n:9+n;
                String outcome=enrollment.enroll(Integer.toString(20250000+student),i,section);
                if (!"已选择".equals(outcome)) throw new IllegalStateException(outcome);
                if (i<=2 || i==5) {
                    int score=55+(student*17+i*11)%44;
                    db.update("""
                            insert into stu_exam(sid,scid,normalexam,testexam,sumexam,stime,studynature,publication)
                            select sid,scid,?,?,?,?,0,? from stu_course where sid=? and tcid=?
                            """,score,score,score,i==1?1:2,student==8?"SUBMITTED":"PUBLISHED",student,section);
                }
            }
        }
        int cloud=teaching.create(new TeachingPlan.Request(1,9,1,1,24,true,1,16,2,2,1,"机房",3));
        int resource=teaching.create(new TeachingPlan.Request(1,10,6,1,2,true,1,16,1,2,1,"普通教室",3));
        teaching.place(List.of(new TeachingPlan.Placement(cloud,1,List.of(new TeachingPlan.Meeting(3,3,"知行楼 306"))),
                new TeachingPlan.Placement(resource,1,List.of(new TeachingPlan.Meeting(3,3,"博学楼 201")))));
        for (String login:List.of("20250002","20250003")) {
            if (!"已选择".equals(enrollment.enroll(login,9,section(cloud)))
                    || !"已选择".equals(enrollment.enroll(login,10,section(resource))))
                throw new IllegalStateException("教学班初始化失败");
        }
        var windows=ctx.getBean(RegistrationRules.class);
        var today=LocalDateTime.now(ZoneId.of("Asia/Shanghai")).toLocalDate().atStartOfDay();
        windows.create(new RegistrationRules.Round(1,"春季学期选课",today.minusDays(14),today.plusDays(90),null,null));
        ctx.getBean(SeatQueue.class).join(STUDENT,new SeatQueue.Join(1,10,section(resource)));
        int section=db.queryForObject("select tcid from tch_course where cid=3",Integer.class);
        var exams=ctx.getBean(ExamOffice.class);
        LocalDateTime time=LocalDateTime.now(ZoneId.of("Asia/Shanghai")).toLocalDate().plusDays(14).atTime(9,0);
        var regular=new ExamOffice.Arrange(1,section,"REGULAR",time,time.plusHours(2),List.of("博学楼 201"),List.of(1));
        exams.publish(new ExamOffice.Publish(regular,exams.preview(regular)),ADMIN);
        int previous=db.queryForObject("select tcid from tch_course where cid=1",Integer.class);
        var makeup=new ExamOffice.Arrange(1,previous,"MAKEUP",time.minusDays(18),time.minusDays(18).plusHours(2),
                List.of("文华楼 102"),List.of(3));
        exams.publish(new ExamOffice.Publish(makeup,exams.preview(makeup)),ADMIN);
        var affairs=ctx.getBean(AcademicAffairs.class);
        affairs.grant(new AcademicAffairs.Grant(1,1,"FACULTY",true));
        affairs.grant(new AcademicAffairs.Grant(1,2,"ADVISER",true));
        affairs.grant(new AcademicAffairs.Grant(2,3,"FACULTY",true));
        affairs.submit("20250002",new AcademicAffairs.Application("TRANSFER",2,"申请调整专业方向，请审核已修课程。"));
        ctx.getBean(DegreeService.class).preflight(new DegreeService.Batch(List.of(1,2,3,4,5)),ADMIN);
        db.update("insert into tch_exam(tid,exam,pcount,tetime,semester,term_id) values(1,223,5,current_date,1,1),(3,176,4,current_date,1,1)");

    }

    public void loadStudents(String password,int clients,int capacity) {
        if (!db.queryForObject("select database()",String.class).matches("ns_http_[a-f0-9]{32}") || clients<8 || clients>512)
            throw new IllegalArgumentException("压测数据只允许写入本次进程的临时验收库");
        new TransactionTemplate(ctx.getBean(PlatformTransactionManager.class)).executeWithoutResult(tx->{
            db.update("insert into classinfo(classid,classname,gid,ccount) values(99,'并发测试班',2,?)",clients);
            course(99,"容量一致性测试",2,2,capacity);
            var credential=PasswordStorage.hash(password.toCharArray());
            for (int i=1;i<=clients;i++) {
                student(1000+i,"load-"+i,"模拟学生"+i,99);
                account("load-"+i,"模拟学生"+i,"student",credential);
            }
            db.update("insert into tch_course(tcid,tid,cid,wid,schid,gid,term_id) values(99,6,99,6,1,2,1)");
            db.update("insert into tch_class(tid,classid,tcid) values(6,99,99)");
            db.update("update grade set gcount=gcount+? where gid=2",clients);
            db.update("update major set mcount=mcount+? where mid=2",clients);
            db.update("update department set dcount=dcount+? where did=2",clients);
        });
    }

    void controlCourses(int capacity) {
        if (!db.queryForObject("select database()",String.class).matches("ns_http_[a-f0-9]{32}"))
            throw new IllegalStateException("Only the disposable HTTP campus supports load controls");
        for (int i=0;i<8;i++) {
            int cid=100+i;
            course(cid,"并发对照课"+(i+1),2,2,capacity);
            db.update("insert into tch_course(tcid,tid,cid,wid,schid,gid,term_id) values(?,6,?,7,?,2,1)",cid,cid,i+1);
            db.update("insert into tch_class(tid,classid,tcid) values(6,99,?)",cid);
        }
    }

    private int section(int id) {
        return db.queryForObject("select tcid from tch_course where task_id=?",Integer.class,id);
    }
    private void student(int sid,String number,String name,int group) {
        db.update("""
                insert into student(sid,stuid,sname,sgender,sbirthday,pid,snation,scardid,sphone,saddress,entertime,classid)
                values(?,?,?,?,'2006-04-01',1,'汉族',?,'-','演示校区','2025-09-01',?)
                """,sid,number,name,sid%2==0?"男":"女","sample-student-"+sid,group);
    }
    private void course(int cid,String name,int school,int credit,int max) {
        db.update("""
                insert into course(cid,cname,ccredit,cperiod,cmaxcount,studytype,ctid,did)
                values(?,?,?,32,?,'选修',?,?)
                """,cid,name,credit,max,school==1?4:3,school);
        db.update("insert into course_version(cid,edition,title,credit,hours,study_type) values(?,1,?,?,32,'选修')",
                cid,name,credit);
    }
}
