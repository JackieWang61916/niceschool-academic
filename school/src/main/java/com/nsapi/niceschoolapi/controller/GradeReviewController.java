package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.common.util.ResponseEntity;
import com.nsapi.niceschoolapi.service.GradePublication;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/grades")
public class GradeReviewController {
    private final GradePublication publication;
    public GradeReviewController(GradePublication publication) { this.publication = publication; }

    @RequiresRoles(SchoolRoles.ADMIN)
    @GetMapping("/queue")
    public Map<String,Object> queue(@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int limit,
                                   @RequestParam(required=false) Integer termId,@RequestParam(required=false) String kind,
                                   @RequestParam(required=false) String keyword) {
        return publication.queue(termId,kind,keyword,page,limit);
    }

    @RequiresRoles(SchoolRoles.ADMIN)
    @PostMapping("/review")
    @SysLog("复核成绩")
    public ResponseEntity review(@RequestBody GradePublication.Decision request) {
        int count = publication.review(MySysUser.loginName(),request);
        return ResponseEntity.success((request.approve() ? "已通过 " : "已退回 ") + count + " 条");
    }

    @RequiresRoles(SchoolRoles.TEACHER)
    @PostMapping("/revise")
    @SysLog("修订成绩")
    public ResponseEntity revise(@RequestBody GradePublication.Revision request) {
        return ResponseEntity.success(publication.revise(MySysUser.loginName(),request));
    }
}
