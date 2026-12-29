package com.nsapi.niceschoolapi.service.impl;

import com.nsapi.niceschoolapi.entity.*;
import com.nsapi.niceschoolapi.mapper.CourseMapper;
import com.nsapi.niceschoolapi.mapper.SelectCourseMapper;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import com.nsapi.niceschoolapi.service.CourseService;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;


@Service
public class CourseServiceImpl implements CourseService {
    private final CourseMapper courseMapper;
    private final SelectCourseMapper enrollments;

    public CourseServiceImpl(CourseMapper courseMapper, SelectCourseMapper enrollments) {
        this.courseMapper = courseMapper;
        this.enrollments = enrollments;
    }
    @Override
    @Transactional(readOnly = true)
    public List<Course> selCourse(Course course) {
        List<Course> rows = courseMapper.selCourse(course);
        return attachSchedules(rows);
    }

    @Override
    public List<Course> selCourseAfter(Course course, Integer afterCid, int limit) {
        return attachSchedules(courseMapper.selCourseAfter(course, afterCid, limit));
    }

    private List<Course> attachSchedules(List<Course> rows) {
        if (rows.isEmpty()) {
            return rows;
        }
        List<Integer> ids = rows.stream().map(Course::getCid).collect(Collectors.toList());
        Map<Integer, List<Course>> schedules = courseMapper.schedulesForCourses(ids).stream()
                .collect(Collectors.groupingBy(Course::getCid));
        for (Course row : rows) {
            List<Course> slots = schedules.get(row.getCid());
            if (slots != null) {
                row.setWname(slots.stream().map(Course::getWname).collect(Collectors.joining("、")));
                row.setTimeinterval(slots.stream().map(Course::getTimeinterval).collect(Collectors.joining("、")));
                row.setSchname(slots.stream().map(Course::getSchname).collect(Collectors.joining("、")));
            }
        }
        return rows;
    }

    @Override
    public List<DepartmentDB> selJson() {
        return courseMapper.selJson();
    }
    @Override
    public List<WeeksDB> selWeeks() { return courseMapper.selWeeks(); }
    @Override
    public List<ScheduleDB> selSch() {
        return courseMapper.selSch();
    }
    @Override
    public List<CourseTypeDB> selCoutu() {
        return courseMapper.selCoutu();
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public int update(Course course) {
        if (enrollments.lockCourse(course.getCid()) == null) {
            return 0;
        }
        courseMapper.archive(course.getCid());
        int count = courseMapper.update(course);
        if (count == 1) courseMapper.archive(course.getCid());
        return count;
    }

    @Override
    @Transactional
    public int addcou(Course course) {
        int count = courseMapper.addcou(course);
        if (count == 1) courseMapper.archive(course.getCid());
        return count;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public int delcou(Integer cid) {
        if (enrollments.lockCourse(cid) == null) {
            return 0;
        }
        return courseMapper.delcou(cid);
    }

    @Override
    public int hfcou(Integer cid) {
        return courseMapper.hfcou(cid);
    }

    @Override
    public int delercou(Integer cid) {
        return courseMapper.delercou(cid);
    }
}
