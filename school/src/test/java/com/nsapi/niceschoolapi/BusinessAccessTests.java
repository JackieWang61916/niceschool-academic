package com.nsapi.niceschoolapi;

import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.common.realm.AuthRealm.ShiroUser;
import com.github.pagehelper.PageHelper;
import com.nsapi.niceschoolapi.common.base.PageData;
import com.nsapi.niceschoolapi.entity.SchoolManageVO;
import com.nsapi.niceschoolapi.entity.StudentDB;
import com.nsapi.niceschoolapi.entity.StudentVO;
import com.nsapi.niceschoolapi.mapper.SchoolManageMapper;
import com.nsapi.niceschoolapi.mapper.StudentMapper;
import com.nsapi.niceschoolapi.mapper.TeacherMapper;
import com.nsapi.niceschoolapi.mapper.DropoutMapper;
import com.nsapi.niceschoolapi.entity.TeacherDB;
import com.nsapi.niceschoolapi.service.AddStudentService;
import com.nsapi.niceschoolapi.service.AddTeacherService;
import com.nsapi.niceschoolapi.service.DeleteService;
import com.nsapi.niceschoolapi.controller.CourseController;
import com.nsapi.niceschoolapi.controller.GradeController;
import com.nsapi.niceschoolapi.entity.SelTchExamVO;
import com.nsapi.niceschoolapi.entity.SelAllExamVO;
import com.nsapi.niceschoolapi.mapper.SelAllExamMapper;
import com.nsapi.niceschoolapi.entity.StuExamVO;
import com.nsapi.niceschoolapi.entity.TchSelStuExamVO;
import com.nsapi.niceschoolapi.mapper.SelTchExamMapper;
import com.nsapi.niceschoolapi.mapper.TchSelStuExamMapper;
import com.nsapi.niceschoolapi.service.CourseEnrollmentService;
import com.nsapi.niceschoolapi.service.GradeService;
import com.nsapi.niceschoolapi.service.StudentExamService;
import org.apache.shiro.authz.UnauthorizedException;
import org.apache.shiro.subject.Subject;
import org.apache.shiro.util.ThreadContext;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.ExtendedModelMap;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

@RunWith(SpringRunner.class)
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:business-access;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.sql.init.schema-locations=classpath:business-access-fixture.sql",
        "spring.datasource.sql-script-encoding=UTF-8"
})
@ActiveProfiles("test")
public class BusinessAccessTests {
    @Autowired private CourseEnrollmentService enrollment;
    @Autowired private StudentExamService exams;
    @Autowired private GradeService grades;
    @Autowired private SelAllExamMapper schoolGrades;
    @Autowired private TchSelStuExamMapper teacherGrades;
    @Autowired private SelTchExamMapper evaluations;
    @Autowired private CourseController courseController;
    @Autowired private GradeController gradeController;
    @Autowired private JdbcTemplate db;
    @Autowired private AddStudentService students;
    @Autowired private AddTeacherService teachers;
    @Autowired private DeleteService departures;
    @Autowired private SchoolManageMapper organizations;
    @Autowired private StudentMapper studentDirectory;
    @Autowired private TeacherMapper teacherDirectory;
    @Autowired private DropoutMapper dropoutDirectory;

    @Test
    @Transactional
    public void enrollAndDropUseTheStudentLoginAndPersistCountsTogether() {
        assertEquals("已选择", enrollment.enroll("S001", 31));
        assertEquals("您已选择过该课程", enrollment.enroll("S001", 31));
        assertEquals("该课程已满或未开放", enrollment.enroll("S002", 31));
        assertEquals("没有可退的选课记录", enrollment.dropOwnCourse("S002", 31));
        assertEquals(1, count("select cselcount from course where cid=31"));
        assertEquals(1, count("select count(*) from stu_course where sid=10 and cid=31"));
        assertEquals("换课成功", enrollment.transfer(10, 31, 32));
        assertEquals(0, count("select cselcount from course where cid=31"));
        assertEquals(1, count("select cselcount from course where cid=32"));
        assertEquals("退课成功", enrollment.dropOwnCourse("S001", 32));
        assertEquals(0, count("select cselcount from course where cid=32"));
        assertEquals("没有可退的选课记录", enrollment.dropOwnCourse("S001", 30));
    }

    @Test
    @Transactional
    public void enrollmentUsesOnlyEligibleSectionsAndRejectsConflicts() {
        db.update("update tch_course set open_to_all=0 where tcid=42");
        assertEquals("请选择有效且向本班开放的教学班", enrollment.enroll("S001", 31, 42));
        db.update("update tch_course set open_to_all=1,wid=1 where tcid=42");
        assertEquals("与已选课程上课时间冲突", enrollment.enroll("S001", 31, 42));
        db.update("update tch_course set wid=4 where tcid=42");
        assertEquals("已选择", enrollment.enroll("S001", 31, 42));
        assertEquals(42, count("select tcid from stu_course where sid=10 and cid=31"));
        var filter = new StuExamVO();
        filter.setTeacherLogin("T001");
        filter.setCid(31);
        assertEquals(1, exams.selScs(filter).size());
        filter.setTeacherLogin("T002");
        assertTrue(exams.selScs(filter).isEmpty());
    }

    @Test
    @Transactional
    public void teacherCanOnlyReadAndRecordGradesForTheAssignedClassAndCourse() {
        StuExamVO exam = new StuExamVO();
        exam.setTeacherLogin("T001");
        assertEquals(Integer.valueOf(50), exams.selScs(exam).get(0).getScid());
        assertEquals(1, exams.selScs(exam).size());
        TchSelStuExamVO filter = new TchSelStuExamVO();
        filter.setTeacherLogin("T001");
        assertEquals(1, teacherGrades.tchSelStuExam(filter).size());
        assertEquals(1, grades.selTeachingGrades("S001", 1, "T001").size());
        assertTrue(grades.selTeachingGrades("S002", 1, "T001").isEmpty());

        exam.setSid(11);
        exam.setScid(50);
        exam.setStime(2);
        exam.setNormalexam(90.0);
        exam.setTestexam(80.0);
        exam.setSumexam(85.0);
        assertEquals("添加成功", exams.record("T001", exam));
        assertEquals(10, count("select sid from stu_exam where scid=50 and stime=2"));
        assertEquals("请不要重复导入成绩", exams.record("T001", exam));
        exam.setSeid(60);
        assertEquals("已发布成绩须提交更正申请", exams.revise("T001", exam));
        db.update("update stu_exam set publication='SUBMITTED' where seid=60");
        exam.setStime(3);
        exam.setScid(51);
        assertEquals("修改成功", exams.revise("T001", exam));
        assertEquals(3, count("select stime from stu_exam where seid=60"));
        exam.setSeid(61);
        try {
            exams.revise("T001", exam);
            fail("A different teaching assignment must be denied");
        } catch (UnauthorizedException expected) {
            assertEquals(1, count("select stime from stu_exam where seid=61"));
        }
    }

    @Test
    public void teacherEvaluationVisibilityFollowsTheEffectiveRole() {
        SelTchExamVO filter = new SelTchExamVO();
        List<Map> own = evaluations.selTchExam(filter, false, "T001");
        assertEquals(1, own.size());
        assertTrue(own.get(0).containsValue("T001"));
        assertTrue(evaluations.selTchExam(filter, false, null).isEmpty());
        assertEquals(2, evaluations.selTchExam(filter, true, null).size());
    }

    @Test
    public void shiroAppliesBothControllerAndMethodRoleAnnotations() {
        Subject subject = mock(Subject.class);
        doThrow(new UnauthorizedException()).when(subject).checkRole(SchoolRoles.ADMIN);
        doThrow(new UnauthorizedException()).when(subject).checkRole(SchoolRoles.STUDENT);
        ThreadContext.bind(subject);
        try {
            try {
                courseController.selCourse();
                fail("The administrative page must check its class-level role");
            } catch (UnauthorizedException expected) {
                verify(subject).checkRole(SchoolRoles.ADMIN);
            }
            try {
                gradeController.pageSelgrade();
                fail("The grade page must check its method-level role");
            } catch (UnauthorizedException expected) {
                verify(subject).checkRole(SchoolRoles.STUDENT);
            }
        } finally {
            ThreadContext.unbindSubject();
        }
    }

    @Test
    public void concurrentRequestsCannotTakeTheSameLastSeat() throws Exception {
        db.update("update course set cselcount=17 where cid=31");
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<String> first = pool.submit(() -> { start.await(); return enrollment.enroll("S001", 31); });
            Future<String> second = pool.submit(() -> { start.await(); return enrollment.enroll("S002", 31); });
            start.countDown();
            List<String> results = Arrays.asList(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
            assertTrue(results.contains("已选择"));
            assertTrue(results.contains("该课程已满或未开放"));
            assertEquals(1, count("select count(*) from stu_course where cid=31 and is_del=0"));
            assertEquals(1, count("select cselcount from course where cid=31"));
        } finally {
            pool.shutdownNow();
            enrollment.dropOwnCourse("S001", 31);
            enrollment.dropOwnCourse("S002", 31);
        }
    }

    @Test
    public void accountFailureRollsBackTheProfileEnrollmentAndClassCounts() {
        StudentVO student = new StudentVO();
        student.setClassid(1);
        student.setSname("Draft student");
        try {
            students.register(student, "abc");
            fail("A password validation failure must roll back registration");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("密码"));
            assertEquals(0, count("select count(*) from student where sname='Draft student'"));
            assertEquals(0, count("select ccount from classinfo where classid=1"));
            assertEquals(0, count("select cselcount from course where cid=33"));
        }
    }

    @Test
    @Transactional
    public void registeringTeachersAndStudentsCreatesTheMatchingRoleAndHashedPassword() {
        Subject subject = mock(Subject.class);
        when(subject.getPrincipal()).thenReturn(new ShiroUser("operator", "operator", "Admin", null));
        ThreadContext.bind(subject);
        try {
            TeacherDB teacher = new TeacherDB();
            teacher.setTname("New teacher");
            String teacherLogin = teachers.register(teacher, "initial-demo-pass");
            StudentVO student = new StudentVO();
            student.setClassid(1);
            student.setSname("New student");
            String studentLogin = students.register(student, "initial-demo-pass");
            String roleQuery = "select r.role_id from sys_user u join sys_user_role r on r.user_id=u.id where u.login_name=?";
            assertEquals("teachers", db.queryForObject(roleQuery, String.class, teacherLogin));
            assertEquals("students", db.queryForObject(roleQuery, String.class, studentLogin));
            assertEquals(0, count("select count(*) from sys_user where password='initial-demo-pass'"));
            assertEquals(1, count("select cselcount from course where cid=33"));
        } finally {
            ThreadContext.unbindSubject();
        }
    }

    @Test
    @Transactional
    public void departuresUseThePersistedAccountAndReleaseSeatsOnce() {
        db.update("insert into sys_user (id, login_name, locked) values ('a', 'T001', false), ('b', 'T002', false)");
        TeacherDB teacher = new TeacherDB();
        teacher.setTid(20);
        teacher.setTchid("T002");
        assertTrue(departures.retireTeacher(teacher));
        assertEquals(1, count("select count(*) from sys_user where login_name='T001' and locked=true"));
        assertEquals(0, count("select count(*) from sys_user where login_name='T002' and locked=true"));
        assertFalse(departures.retireTeacher(teacher));
        assertTrue(departures.withdrawStudent("S001", "离校"));
        assertFalse(departures.withdrawStudent("S001", "离校"));
        assertEquals(1, count("select count(*) from dropout where sid=10"));
        assertEquals(1, count("select cselcount from course where cid=30"));
    }

    @Test
    @Transactional
    public void schoolGradeFiltersUseTheStudentsMajorEvenForCoursesOutsideThatDepartment() {
        SelAllExamVO filter = new SelAllExamVO();
        assertEquals(2, schoolGrades.selAllExam(filter).size());
        filter.setMname("Science");
        assertEquals(2, schoolGrades.selAllExam(filter).size());
        filter.setMname("Arts");
        assertTrue(schoolGrades.selAllExam(filter).isEmpty());
    }

    @Test
    @Transactional
    public void suspendedStudentsAndInactiveTeachersCannotWriteEnrollmentOrGrades() {
        db.update("update student set stustate=1 where sid=10");
        assertEquals("学生或课程不可用", enrollment.enroll("S001", 31));
        db.update("update student set stustate=2 where sid=10");
        assertEquals("学生或课程不可用", enrollment.enroll("S001", 31));
        StuExamVO exam = new StuExamVO();
        exam.setSeid(60);
        exam.setStime(1);
        exam.setNormalexam(10.0);
        exam.setTestexam(10.0);
        exam.setSumexam(10.0);
        expectGradeDenied(exam);
        db.update("update student set stustate=0 where sid=10");
        db.update("update teacher set tchstate=2 where tid=20");
        expectGradeDenied(exam);
        assertEquals("该课程已满或未开放", enrollment.enroll("S001", 31));
        db.update("update teacher set tchstate=1 where tid=20");
        expectGradeDenied(exam);
    }

    private void expectGradeDenied(StuExamVO exam) {
        try {
            exams.revise("T001", exam);
            fail("An inactive student or teacher must prevent grade changes");
        } catch (UnauthorizedException expected) {
            assertEquals(80, count("select sumexam from stu_exam where seid=60"));
        }
    }

    @Test
    @Transactional
    public void staleLowCountAndDeletedEnrollmentsCannotDistortCapacity() {
        db.update("insert into stu_course (sid,cid,is_del) values (10,31,0), (11,32,1)");
        db.update("update course set cselcount=19 where cid=32");
        assertEquals("该课程已满或未开放", enrollment.enroll("S002", 31));
        assertEquals("换课成功", enrollment.transfer(10, 31, 32));
        assertEquals(0, count("select cselcount from course where cid=31"));
        assertEquals(1, count("select cselcount from course where cid=32"));
    }

    private int count(String sql) {
        return db.queryForObject(sql, Integer.class);
    }

    @Test
    @Transactional
    public void organizationFiltersKeepDifferentIdsWithIdenticalNames() {
        db.update("update department set dname='Sciences' where did=1");
        db.update("insert into department (did,dname) values (2,'Sciences')");
        db.update("insert into major (mid,did,mname) values (3,2,'Science')");
        db.update("insert into grade (gid,gname,mid) values (2,'2026级',3)");
        db.update("insert into classinfo (classid,classname,gid) values (3,'A',2)");
        SchoolManageVO filter = new SchoolManageVO();
        assertEquals(2, organizations.tjSelDpm(filter).size());
        assertEquals(3, organizations.tjSelMajor(filter).size());
        assertEquals(2, organizations.tjSelGrade(filter).size());
        filter.setClassname("A");
        PageHelper.startPage(2, 1);
        PageData<SchoolManageVO> page = PageData.fromRows(organizations.tjSelClass(filter));
        assertEquals(Long.valueOf(2), page.getCount());
        SchoolManageVO selected = page.getData().get(0);
        assertEquals(Integer.valueOf(3), selected.getClassid());
        assertEquals(Integer.valueOf(2), selected.getDid());
        filter.setDid(2);
        assertEquals(1, organizations.findAllDpm(filter).size());
        assertEquals(1, organizations.tjSelMajor(filter).size());
        filter.setMid(3);
        assertEquals(1, organizations.findAllMajor(filter).size());
        assertEquals(1, organizations.tjSelGrade(filter).size());
        filter.setGid(2);
        assertEquals(1, organizations.findAllGrade(filter).size());
        filter.setClassid(3);
        assertEquals(1, organizations.findAllClass(filter).size());
        db.update("update department set is_del=1 where did=2");
        assertTrue(organizations.tjSelClass(filter).isEmpty());
        assertTrue(organizations.jlSelMajor(filter).isEmpty());
        assertTrue(organizations.jlSelGrade(filter).isEmpty());
    }

    @Test
    @Transactional
    public void directoryTotalsFollowTheFilteredActiveRecords() {
        StudentVO student = new StudentVO();
        student.setClassid(2);
        assertEquals(1, studentDirectory.selCount(student));
        TeacherDB teacher = new TeacherDB();
        teacher.setTchid("T001");
        assertEquals(1, teacherDirectory.selTeacherCount(teacher));
        db.update("insert into dropout (drreason, sid) values ('left', 10), ('left', 11)");
        StudentDB departed = new StudentDB();
        departed.setStuid("S001");
        assertEquals(1, dropoutDirectory.selDropoutCount(departed));
    }
}
