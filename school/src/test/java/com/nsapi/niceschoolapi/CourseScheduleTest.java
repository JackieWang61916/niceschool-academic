package com.nsapi.niceschoolapi;

import com.github.pagehelper.PageHelper;
import com.nsapi.niceschoolapi.common.base.PageData;
import com.nsapi.niceschoolapi.entity.Course;
import com.nsapi.niceschoolapi.entity.TchCourseVO;
import com.nsapi.niceschoolapi.service.CourseService;
import com.nsapi.niceschoolapi.service.TchCourseService;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.math.BigDecimal;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

@RunWith(SpringRunner.class)
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:course-schedule;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.sql.init.schema-locations=classpath:course-schedule-fixture.sql",
        "spring.sql.init.encoding=UTF-8"
})
@ActiveProfiles("test")
public class CourseScheduleTest {
    @Autowired private TchCourseService teaching;
    @Autowired private CourseService catalog;
    @Autowired private JdbcTemplate db;

    @Test
    @Transactional
    public void existingCourseClassAndTimeConflictsAreRejected() {
        assertTrue(teaching.assign(assignment(10, 1, 30, 1, 1)));
        assertFalse(teaching.assign(assignment(20, 1, 30, 2, 2))); // Same course and class
        assertFalse(teaching.assign(assignment(20, 1, 31, 1, 1))); // Same class and slot
        assertFalse(teaching.assign(assignment(10, 2, 31, 1, 1))); // Same teacher and slot
        assertTrue(teaching.assign(assignment(20, 1, 31, 1, 2)));
        TchCourseVO row = teaching.findCourseByTch(assignment(10, 1, 30, 1, 1)).get(0);
        assertEquals("T-001", row.getTchid());
        assertEquals("Monday", row.getWname());
        assertEquals("First", row.getSchname());
        assertEquals(1, teaching.findAllTchByName().size());
    }

    @Test
    @Transactional
    public void invalidAssignmentDoesNotCreateEitherRecord() {
        TchCourseVO wrongGrade = assignment(10, 1, 30, 1, 1);
        wrongGrade.setGid(2);
        assertFalse(teaching.assign(wrongGrade));
        assertFalse(teaching.assign(assignment(10, 1, 30, 1, 999)));
        db.update("update course set is_del=1 where cid=30");
        assertFalse(teaching.assign(assignment(10, 1, 30, 1, 1)));
        db.update("update teacher set tchstate=1 where tid=10");
        assertFalse(teaching.assign(assignment(10, 1, 31, 1, 1)));
        assertEquals(0, count("select count(*) from tch_course where is_del=0"));
        assertEquals(0, count("select count(*) from tch_class where is_del=0"));
    }

    @Test
    public void failedClassWriteRollsBackTheCourseWrite() {
        db.execute("alter table tch_class add constraint simulate_class_failure check (classid <> 9)");
        try {
            teaching.assign(assignment(10, 9, 30, 1, 1));
            fail("The failed class insert must propagate out of the service transaction");
        } catch (DataIntegrityViolationException expected) {
            assertEquals(0, count("select count(*) from tch_course where is_del=0"));
        } finally {
            db.execute("alter table tch_class drop constraint simulate_class_failure");
        }
    }

    @Test
    @Transactional
    public void removingOneOfTwoClassesPreservesTheOtherAndReleasesTheSlotAfterTheLast() {
        TchCourseVO record = assignment(10, 1, 30, 1, 1);
        assertTrue(teaching.assign(record));
        db.update("insert into tch_class (tid, classid, tcid) values (10, 2, ?)", record.getTcid());
        List<TchCourseVO> rows = teaching.findCourseByTch(record);
        assertEquals(2, rows.size());
        assertTrue(teaching.removeAssignment(rows.get(0).getTcsid()));
        assertFalse(teaching.removeAssignment(rows.get(0).getTcsid()));
        assertEquals(1, teaching.findCourseByTch(record).size());
        assertFalse(teaching.assign(assignment(10, 1, 31, 1, 1)));
        assertTrue(teaching.removeAssignment(rows.get(1).getTcsid()));
        assertTrue(teaching.findCourseByTch(record).isEmpty());
        assertTrue(teaching.assign(assignment(10, 1, 31, 1, 1)));
    }

    @Test
    public void concurrentAssignmentsCannotBookTheSameClassOrTeacher() throws Exception {
        race(assignment(10, 1, 30, 1, 1), assignment(20, 1, 31, 1, 1));
        race(assignment(10, 1, 30, 1, 1), assignment(10, 2, 31, 1, 1));
    }

    private void race(TchCourseVO first, TchCourseVO second) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> left = pool.submit(() -> { start.await(); return teaching.assign(first); });
            Future<Boolean> right = pool.submit(() -> { start.await(); return teaching.assign(second); });
            start.countDown();
            assertNotEquals(left.get(10, TimeUnit.SECONDS), right.get(10, TimeUnit.SECONDS));
            assertEquals(1, count("select count(*) from tch_course where is_del=0"));
            assertEquals(1, count("select count(*) from tch_class where is_del=0"));
        } finally {
            pool.shutdownNow();
            for (Integer id : db.queryForList("select tcsid from tch_class where is_del=0", Integer.class)) {
                teaching.removeAssignment(id);
            }
        }
    }

    @Test
    @Transactional
    public void catalogPaginatesCoursesAndIncludesAllDistinctActiveSlots() {
        assertTrue(teaching.assign(assignment(20, 2, 30, 2, 2)));
        assertTrue(teaching.assign(assignment(10, 1, 30, 1, 1)));
        assertTrue(teaching.assign(assignment(20, 9, 30, 1, 1))); // Same slot, different class and teacher
        TchCourseVO retired = assignment(10, 9, 31, 2, 1);
        assertTrue(teaching.assign(retired));
        assertTrue(teaching.removeAssignment(count("select tcsid from tch_class where tcid=" + retired.getTcid())));
        PageHelper.startPage(1, 1);
        PageData<Course> first = PageData.fromRows(catalog.selCourse(new Course()));
        assertEquals(Long.valueOf(2), first.getCount());
        Course math = first.getData().get(0);
        assertEquals("Mathematics", math.getCname());
        assertEquals("Monday、Tuesday", math.getWname());
        assertEquals("First、Second", math.getSchname());
        assertEquals(Integer.valueOf(1), math.getCselcount());
        PageHelper.startPage(2, 1);
        Course biology = catalog.selCourse(new Course()).get(0);
        assertEquals("Biology", biology.getCname());
        assertNull(biology.getWname());
        Course filter = new Course();
        filter.setCname("themat");
        assertEquals(1, catalog.selCourse(filter).size());
    }

    @Test
    @Transactional
    public void newCourseIsImmediatelyVisibleAndDecimalCreditsSurviveAnEdit() {
        Course course = new Course();
        course.setCname("Physics");
        course.setCcredit(new BigDecimal("1.75"));
        course.setCperiod(new BigDecimal("24.50"));
        course.setCmaxcount(10);
        course.setStudytype("选修");
        course.setDid(1);
        course.setCtid(1);
        course.setCstate(0);
        assertEquals(1, catalog.addcou(course));
        Course saved = catalog.selCourse(course).get(0);
        assertNull(saved.getSchname());
        assertEquals(new BigDecimal("1.75"), saved.getCcredit());
        assertEquals(new BigDecimal("24.50"), saved.getCperiod());
        String oldTitle = saved.getCname();
        saved.setCname("Applied Physics");
        assertEquals(1, catalog.update(saved));
        assertEquals(List.of(oldTitle, "Applied Physics"), db.queryForList(
                "select title from course_version where cid=? order by edition", String.class, saved.getCid()));
        saved.setCmaxcount(15);
        assertEquals(1, catalog.update(saved));
        assertEquals(2, db.queryForObject("select count(*) from course_version where cid=?",
                Integer.class, saved.getCid()).intValue());
        assertEquals(new BigDecimal("1.75"), catalog.selCourse(saved).get(0).getCcredit());
    }

    private static TchCourseVO assignment(int tid, int classid, int cid, int wid, int schid) {
        TchCourseVO record = new TchCourseVO();
        record.setTid(tid);
        record.setClassid(classid);
        record.setCid(cid);
        record.setGid(1);
        record.setWid(wid);
        record.setSchid(schid);
        return record;
    }

    private int count(String sql) {
        return db.queryForObject(sql, Integer.class);
    }
}
