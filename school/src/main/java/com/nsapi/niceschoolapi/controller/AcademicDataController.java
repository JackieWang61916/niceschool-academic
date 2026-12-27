package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.entity.*;
import com.nsapi.niceschoolapi.mapper.SelectCourseMapper;
import com.nsapi.niceschoolapi.service.GradeService;
import com.nsapi.niceschoolapi.service.StudentService;
import com.nsapi.niceschoolapi.service.TeacherService;
import com.nsapi.niceschoolapi.service.TchSelStuExamService;
import org.apache.shiro.SecurityUtils;
import org.apache.shiro.authz.annotation.Logical;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

/** Read models previously injected into student, teacher and grade pages. */
@RestController
@RequestMapping("/api")
public class AcademicDataController {
    private final StudentService students;
    private final TeacherService teachers;
    private final GradeService grades;
    private final TchSelStuExamService teaching;
    private final SelectCourseMapper courses;

    public AcademicDataController(StudentService students, TeacherService teachers, GradeService grades,
                                  TchSelStuExamService teaching, SelectCourseMapper courses) {
        this.students = students;
        this.teachers = teachers;
        this.grades = grades;
        this.teaching = teaching;
        this.courses = courses;
    }

    @GetMapping("/people/politics")
    @RequiresRoles(SchoolRoles.ADMIN)
    public List<PoliticsTypeDB> politics() { return students.selPolitics(); }

    @GetMapping("/people/student")
    @RequiresRoles(SchoolRoles.ADMIN)
    public StudentDB student(@RequestParam int id) {
        return students.selStudentId(id).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @GetMapping("/people/teacher")
    @RequiresRoles(SchoolRoles.ADMIN)
    public TeacherDB teacher(@RequestParam int id) {
        return teachers.selTeacherId(id).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public record Summary(List<Map> student, java.math.BigDecimal credits) {}

    @GetMapping("/grades/summary")
    @RequiresRoles(SchoolRoles.STUDENT)
    public Summary summary() {
        String login = MySysUser.loginName();
        return new Summary(grades.selStudentMessage(login), grades.selCcredit(login));
    }

    @GetMapping("/grades/detail")
    @RequiresRoles(value = {SchoolRoles.ADMIN, SchoolRoles.TEACHER}, logical = Logical.OR)
    public List<Map> detail(@RequestParam String stuid, @RequestParam(defaultValue = "1") int stime) {
        return SecurityUtils.getSubject().hasRole(SchoolRoles.ADMIN)
                ? grades.selGrade(stuid, stime)
                : grades.selTeachingGrades(stuid, stime, MySysUser.loginName());
    }

    @GetMapping("/grades/options")
    @RequiresRoles(SchoolRoles.TEACHER)
    public Map<String, List<Map>> options() {
        String login = MySysUser.loginName();
        return Map.of("classes", teaching.selTchClass(login), "grades", teaching.selTchGrade(login),
                "courses", teaching.selTchCourses(login));
    }

    // The drop list intentionally excludes graded courses and cannot tell us all selected IDs.
    @GetMapping("/courses/selected")
    @RequiresRoles(SchoolRoles.STUDENT)
    public List<Integer> selected() { return courses.selectedCourseIds(MySysUser.loginName()); }
}
