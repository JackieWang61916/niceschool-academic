package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.common.util.ResponseEntity;
import com.nsapi.niceschoolapi.service.AcademicCalendar;
import com.nsapi.niceschoolapi.service.TermService;
import org.apache.shiro.authz.annotation.RequiresAuthentication;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/terms")
@RequiresAuthentication
public class CalendarController {
    private final AcademicCalendar calendar;
    private final TermService terms;
    public CalendarController(AcademicCalendar calendar, TermService terms) {
        this.calendar = calendar;
        this.terms = terms;
    }
    @GetMapping("/current")
    public TermService.Term current() { return terms.current(); }

    @GetMapping("/options")
    public List<AcademicCalendar.Choice> options() { return calendar.options(); }

    @GetMapping
    @RequiresRoles(SchoolRoles.ADMIN)
    public List<Map<String,Object>> list() { return calendar.list(); }

    @PostMapping("/save")
    @RequiresRoles(SchoolRoles.ADMIN)
    @SysLog("保存学期设置")
    public ResponseEntity save(@RequestBody AcademicCalendar.Change change) {
        calendar.save(change);
        return ResponseEntity.success("学期设置已保存");
    }

    @PostMapping("/activate")
    @RequiresRoles(SchoolRoles.ADMIN)
    @SysLog("切换当前学期")
    public ResponseEntity activate(@RequestBody AcademicCalendar.Switch change) {
        calendar.activate(change);
        return ResponseEntity.success("当前学期已切换");
    }
}
