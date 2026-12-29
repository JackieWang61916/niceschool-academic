package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.common.util.ResponseEntity;
import org.apache.shiro.SecurityUtils;
import org.apache.shiro.authz.UnauthorizedException;
import org.apache.shiro.authz.annotation.RequiresAuthentication;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/academic")
@RequiresAuthentication
public class DegreeController {
    private final DegreeService degrees;
    private final Academics people;
    private final Insights insights;
    public DegreeController(DegreeService degrees,Academics people,Insights insights) {
        this.degrees=degrees;this.people=people;this.insights=insights;
    }

    @GetMapping("/degree")
    @RequiresRoles(SchoolRoles.ADMIN)
    public Map<String,Object> roster(@RequestParam(defaultValue="1") int page,
            @RequestParam(required=false) Integer gid,@RequestParam(defaultValue="") String keyword) {
        return degrees.roster(page,gid,keyword);
    }

    @GetMapping("/degree/mine")
    @RequiresRoles(SchoolRoles.STUDENT)
    public DegreeService.File personal() { return degrees.file(people.student(MySysUser.loginName())); }

    @GetMapping("/degree/detail")
    @RequiresRoles(SchoolRoles.ADMIN)
    public Map<String,Object> detail(@RequestParam int sid) {
        return Map.of("file",degrees.file(sid),"history",degrees.history(sid));
    }

    @GetMapping("/degree/snapshot/{id}")
    @RequiresRoles(SchoolRoles.ADMIN)
    public DegreeService.Report snapshot(@PathVariable int id) { return degrees.snapshot(id); }

    @PostMapping("/degree/check")
    @RequiresRoles(SchoolRoles.ADMIN)
    @SysLog("毕业预审")
    public ResponseEntity check(@RequestBody DegreeService.Batch batch) {
        int ready=degrees.preflight(batch,MySysUser.loginName());
        return ResponseEntity.success("已完成预审，"+ready+" 人满足终审条件");
    }

    @PostMapping("/degree/decide")
    @RequiresRoles(SchoolRoles.ADMIN)
    @SysLog("毕业审核与归档")
    public ResponseEntity decide(@RequestBody DegreeService.Decision decision) {
        degrees.decide(decision,MySysUser.loginName());
        return ResponseEntity.success("已处理 "+decision.rows().size()+" 份毕业审核记录");
    }

    @GetMapping("/insights")
    public List<Insights.Series> charts(@RequestParam String role) {
        String name=switch (role) {
            case "student" -> SchoolRoles.STUDENT;
            case "teacher" -> SchoolRoles.TEACHER;
            case "admin" -> SchoolRoles.ADMIN;
            default -> throw new UnauthorizedException();
        };
        if (!SecurityUtils.getSubject().hasRole(name)) throw new UnauthorizedException();
        return insights.charts(role,MySysUser.loginName());
    }
}
