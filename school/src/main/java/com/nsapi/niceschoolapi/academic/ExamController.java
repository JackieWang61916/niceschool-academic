package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.common.util.ResponseEntity;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/academic/exams")
public class ExamController {
    private final ExamOffice exams;
    public ExamController(ExamOffice exams) { this.exams=exams; }

    @GetMapping
    @RequiresRoles(SchoolRoles.ADMIN)
    public Map<String,Object> office() { return exams.office(); }

    @PostMapping("/preview")
    @RequiresRoles(SchoolRoles.ADMIN)
    public ExamOffice.Layout preview(@RequestBody ExamOffice.Arrange input) { return exams.preview(input); }

    @PostMapping("/publish")
    @RequiresRoles(SchoolRoles.ADMIN)
    @SysLog("发布考试")
    public ResponseEntity publish(@RequestBody ExamOffice.Publish input) {
        return ResponseEntity.success("考场和座位已发布").setAny("id",exams.publish(input,MySysUser.loginName()));
    }

    @PostMapping("/cancel")
    @RequiresRoles(SchoolRoles.ADMIN)
    @SysLog("取消考试")
    public ResponseEntity cancel(@RequestBody ExamOffice.Cancel input) {
        exams.cancel(input.exam());
        return ResponseEntity.success("已取消本次考试");
    }

    @GetMapping("/mine")
    @RequiresRoles(SchoolRoles.STUDENT)
    public List<Map<String,Object>> tickets() { return exams.tickets(MySysUser.loginName()); }

    @GetMapping("/duties")
    @RequiresRoles(SchoolRoles.TEACHER)
    public Map<String,Object> duties() { return exams.teaching(MySysUser.loginName()); }

    @PostMapping("/score")
    @RequiresRoles(SchoolRoles.TEACHER)
    @SysLog("提交补缓考成绩")
    public ResponseEntity score(@RequestBody ExamOffice.Score input) {
        exams.submit(MySysUser.loginName(),input);
        return ResponseEntity.success("成绩已提交复核");
    }

    @PostMapping("/review")
    @RequiresRoles(SchoolRoles.ADMIN)
    @SysLog("复核补缓考成绩")
    public ResponseEntity review(@RequestBody ExamOffice.Review input) {
        exams.review(MySysUser.loginName(),input);
        return ResponseEntity.success(input.approve()?"成绩已发布":"成绩已退回");
    }
}
