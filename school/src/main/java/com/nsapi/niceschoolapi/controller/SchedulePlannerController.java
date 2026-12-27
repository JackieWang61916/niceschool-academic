package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.common.util.ResponseEntity;
import com.nsapi.niceschoolapi.service.SchedulePlanner;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/planner")
@RequiresRoles(SchoolRoles.ADMIN)
public class SchedulePlannerController {
    private final SchedulePlanner planner;
    public SchedulePlannerController(SchedulePlanner planner) { this.planner = planner; }

    @GetMapping("/occupied")
    public List<SchedulePlanner.Occupancy> occupied(@RequestParam(required=false) Integer tid,
            @RequestParam(required=false) Integer classid, @RequestParam(required=false) String room,
            @RequestParam(required=false) Integer moving) {
        return planner.occupied(tid, classid, room, moving);
    }
    @SysLog("调整课表")
    @PostMapping("/move")
    public ResponseEntity move(@RequestBody SchedulePlanner.Move request) {
        planner.move(request);
        return ResponseEntity.success("课表已更新");
    }
    @SysLog("批量复制排课")
    @PostMapping("/copy")
    public ResponseEntity copy(@RequestBody SchedulePlanner.Batch request) {
        return ResponseEntity.success("已复制 " + planner.copy(request) + " 条授课安排");
    }
    @GetMapping("/rooms")
    public List<Map<String,Object>> rooms() { return planner.rooms(); }
    @SysLog("管理教室")
    @PostMapping("/room")
    public ResponseEntity room(@RequestParam String name, @RequestParam boolean enabled) {
        planner.room(name,enabled);
        return ResponseEntity.success("教室状态已保存");
    }
}
