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
import java.util.Map;

@RestController
@RequiresAuthentication
@RequestMapping("/api/academic/requests")
public class AffairsController {
    private final AcademicAffairs affairs;
    public AffairsController(AcademicAffairs affairs) { this.affairs=affairs; }

    private void authorize(String mode) {
        String role=switch(mode) {
            case "student" -> SchoolRoles.STUDENT;
            case "teacher" -> SchoolRoles.TEACHER;
            case "registrar" -> SchoolRoles.ADMIN;
            default -> throw new UnauthorizedException();
        };
        if (!SecurityUtils.getSubject().hasRole(role)) throw new UnauthorizedException();
    }

    @GetMapping
    public Map<String,Object> board(@RequestParam String mode,@RequestParam(defaultValue="1") int page) {
        authorize(mode);
        return affairs.board(mode,MySysUser.loginName(),page);
    }

    @PostMapping
    @RequiresRoles(SchoolRoles.STUDENT)
    @SysLog("提交教务申请")
    public ResponseEntity submit(@RequestBody AcademicAffairs.Application input) {
        return ResponseEntity.success("申请已提交").setAny("id",affairs.submit(MySysUser.loginName(),input));
    }

    @PostMapping("/cancel")
    @RequiresRoles(SchoolRoles.STUDENT)
    @SysLog("撤回教务申请")
    public ResponseEntity cancel(@RequestBody AcademicAffairs.Cancel request) {
        affairs.cancel(MySysUser.loginName(),request);
        return ResponseEntity.success("已撤回申请");
    }

    @PostMapping("/decision")
    @SysLog("审批教务申请")
    public ResponseEntity decide(@RequestParam String mode,@RequestBody AcademicAffairs.Decision decision) {
        authorize(mode);
        if ("student".equals(mode)) throw new UnauthorizedException();
        affairs.decide(MySysUser.loginName(),"registrar".equals(mode),decision);
        return ResponseEntity.success("处理意见已保存");
    }

    @PostMapping("/reviewers")
    @RequiresRoles(SchoolRoles.ADMIN)
    @SysLog("分配学院审批职责")
    public ResponseEntity grant(@RequestBody AcademicAffairs.Grant grant) {
        affairs.grant(grant);
        return ResponseEntity.success(grant.enabled()?"审核人已添加":"审核职责已移除");
    }
}
