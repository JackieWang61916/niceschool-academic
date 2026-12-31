package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/academic/operations")
@RequiresRoles(SchoolRoles.ADMIN)
public class OperationsController {
    private final Operations operations;
    public OperationsController(Operations operations) {this.operations=operations;}
    @GetMapping public Map<String,Object> board() {return operations.board();}
    @GetMapping("/charts") public List<Insights.Series> charts(@RequestParam int week) {return operations.charts(week);}
    @GetMapping("/suggest") public List<Operations.Suggestion> suggest(@RequestParam int cid) {return operations.suggest(cid);}
    @GetMapping("/free") public List<TeachingPlan.Room> rooms(@RequestParam int week,@RequestParam int day,@RequestParam int period) {
        return operations.free(week,day,period);
    }
}
