package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.common.util.ResponseEntity;
import org.apache.shiro.SecurityUtils;
import org.apache.shiro.authz.annotation.Logical;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api/academic/care")
public class StudyCareController {
    private final StudyCare care;
    private final CreditLedger credits;
    private final Academics people;
    public StudyCareController(StudyCare care,CreditLedger credits,Academics people) {
        this.care=care; this.credits=credits; this.people=people;
    }
    private boolean admin() {return SecurityUtils.getSubject().hasRole(SchoolRoles.ADMIN);}
    private String login() {return MySysUser.loginName();}
    @GetMapping("/mine") @RequiresRoles(SchoolRoles.STUDENT)
    public Map<String,Object> mine() { return care.personal(login()); }
    @PostMapping("/estimate") @RequiresRoles(SchoolRoles.STUDENT)
    public CreditLedger.Progress estimate(@RequestBody List<CreditLedger.Estimate> input) {
        return credits.forecast(people.student(login()),input);
    }
    @GetMapping @RequiresRoles(value={SchoolRoles.ADMIN,SchoolRoles.TEACHER},logical=Logical.OR)
    public Map<String,Object> list(@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="") String keyword,
                                  @RequestParam(defaultValue="") String status,@RequestParam(required=false) Integer gid) {
        return care.overview(login(),admin(),page,keyword,status,gid);
    }
    @GetMapping("/history") @RequiresRoles(value={SchoolRoles.ADMIN,SchoolRoles.TEACHER},logical=Logical.OR)
    public List<Map<String,Object>> history(@RequestParam int sid) { return care.history(login(),admin(),sid); }
    @PostMapping("/threshold") @RequiresRoles(SchoolRoles.ADMIN) @SysLog("设置学分进度提醒线")
    public ResponseEntity configure(@RequestBody StudyCare.Threshold input) {
        care.configure(input);
        return ResponseEntity.success("提醒线已保存，毕业条件不变");
    }
    @PostMapping @RequiresRoles(value={SchoolRoles.ADMIN,SchoolRoles.TEACHER},logical=Logical.OR) @SysLog("更新学业帮扶记录")
    public ResponseEntity follow(@RequestBody StudyCare.Note input) {
        care.follow(login(),admin(),input);
        return ResponseEntity.success("跟进已记录，学生可查看建议");
    }
}
