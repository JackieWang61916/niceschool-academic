package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.common.util.ResponseEntity;
import com.nsapi.niceschoolapi.service.ActivityService;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@org.apache.shiro.authz.annotation.RequiresAuthentication
@RequestMapping("/api")
public class ActivityController {
    private final ActivityService activity;
    public ActivityController(ActivityService activity) { this.activity = activity; }

    @GetMapping("/notifications/count")
    public long count() { return activity.unread(MySysUser.id()); }

    @GetMapping("/notifications")
    public Map<String,Object> inbox(@RequestParam(defaultValue="1") int page,
            @RequestParam(defaultValue="10") int limit, @RequestParam(defaultValue="false") boolean unread) {
        return activity.inbox(MySysUser.id(),page,limit,unread);
    }
    @PostMapping("/notifications/read")
    public ResponseEntity read(@RequestParam long id, @RequestParam(defaultValue="false") boolean all) {
        activity.mark(MySysUser.id(),id,all);
        return ResponseEntity.success("已标记为已读");
    }
    @GetMapping("/audit")
    @RequiresRoles(SchoolRoles.ADMIN)
    public Map<String,Object> audit(@RequestParam(defaultValue="1") int page,
            @RequestParam(defaultValue="10") int limit, @RequestParam(required=false) String keyword,
            @RequestParam(required=false) String outcome) {
        return activity.logs(keyword,outcome,page,limit);
    }
    @GetMapping("/lookup")
    @RequiresRoles(SchoolRoles.ADMIN)
    public List<ActivityService.Match> lookup(@RequestParam String q) { return activity.search(q); }
}
