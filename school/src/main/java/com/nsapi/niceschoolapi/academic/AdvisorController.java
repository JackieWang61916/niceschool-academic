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
@RequestMapping("/api/academic/assistant")
@RequiresAuthentication
public class AdvisorController {
    private final Advisor advisor;
    private final KnowledgeIndex index;
    public AdvisorController(Advisor advisor,KnowledgeIndex index) { this.advisor=advisor;this.index=index; }

    @PostMapping
    public Advisor.Answer ask(@RequestBody Advisor.Question question) {
        String role=switch (String.valueOf(question.role())) {
            case "admin" -> SchoolRoles.ADMIN;
            case "teacher" -> SchoolRoles.TEACHER;
            case "student" -> SchoolRoles.STUDENT;
            default -> throw new UnauthorizedException();
        };
        if (!SecurityUtils.getSubject().hasRole(role)) throw new UnauthorizedException();
        return advisor.answer(MySysUser.loginName(),question.role(),question.question());
    }

    @GetMapping("/policies")
    @RequiresRoles(SchoolRoles.ADMIN)
    public List<Map<String,Object>> articles() { return index.list(); }

    @PostMapping("/policies")
    @RequiresRoles(SchoolRoles.ADMIN)
    @SysLog("发布教务知识")
    public ResponseEntity publish(@RequestBody KnowledgeIndex.Article article) {
        index.publish(article,MySysUser.loginName());
        return ResponseEntity.success("教务知识已发布");
    }

    @PostMapping("/policies/switch")
    @RequiresRoles(SchoolRoles.ADMIN)
    @SysLog("调整教务知识可见性")
    public ResponseEntity toggle(@RequestBody KnowledgeIndex.Switch change) {
        index.toggle(change);
        return ResponseEntity.success("可见性已更新");
    }
}
