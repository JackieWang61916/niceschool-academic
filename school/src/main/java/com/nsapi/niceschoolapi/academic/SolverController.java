package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.service.TermService;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.web.bind.annotation.*;

import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@RestController
@RequestMapping("/api/academic/solver")
@RequiresRoles(SchoolRoles.ADMIN)
public class SolverController {
    private final TeachingPlan board;
    private final TermService terms;
    private final TimetableSolver solver;
    public SolverController(TeachingPlan board,TermService terms,TimetableSolver solver) {
        this.board=board; this.terms=terms; this.solver=solver;
    }
    @PostMapping
    @SysLog("生成排课预览")
    public TimetableSolver.Proposal solve(@RequestBody TimetableSolver.Options options) {
        int term=terms.current().id();
        require(options.term()==term,"学期已切换，请刷新后再排课");
        return solver.preview(options,board.tasks(term),board.rooms(),board.busy(term));
    }
}
