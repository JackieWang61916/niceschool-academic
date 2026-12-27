package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import com.nsapi.niceschoolapi.service.GradeJournal;
import com.nsapi.niceschoolapi.service.ActivityService;
import com.nsapi.niceschoolapi.service.GradeWorkbook;
import com.nsapi.niceschoolapi.service.GradeWorkbook.*;
import org.apache.shiro.SecurityUtils;
import org.apache.shiro.authz.annotation.Logical;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.web.bind.annotation.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.*;
import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@RestController
@RequestMapping("/api/grades")
public class GradeWorkbookController {
    private static final Logger log = LoggerFactory.getLogger(GradeWorkbookController.class);
    private final GradeWorkbook workbook;
    private final GradeJournal journal;
    private final ActivityService activity;
    public GradeWorkbookController(GradeWorkbook workbook, GradeJournal journal, ActivityService activity) {
        this.activity = activity;
        this.workbook = workbook;
        this.journal = journal;
    }

    @PostMapping("/drafts")
    @RequiresRoles(SchoolRoles.TEACHER)
    public List<Result> drafts(@RequestBody Batch batch) { return process(batch,false); }

    @SysLog("批量提交成绩")
    @PostMapping("/batch")
    @RequiresRoles(SchoolRoles.TEACHER)
    public List<Result> submit(@RequestBody Batch batch) { return process(batch,true); }

    private List<Result> process(Batch batch, boolean submit) {
        require(batch.stime()>=1 && batch.stime()<=8 && batch.rows()!=null && batch.rows().size()<=100
                && !batch.rows().isEmpty() && batch.rows().stream().noneMatch(Objects::isNull), "请选择有效学期及 1 至 100 条记录");
        String actor = MySysUser.loginName();
        List<Result> results = new ArrayList<>();
        for (var row : batch.rows()) {
            try {
                results.add(workbook.write(actor,batch.termId(),batch.stime(),row,submit));
            } catch (WorkflowException ex) {
                results.add(new Result(row.scid(),"failed",row.revision(),ex.getMessage()));
            } catch (RuntimeException ex) {
                log.error("Grade row {} failed ({})",row.scid(),ex.getClass().getSimpleName());
                results.add(new Result(row.scid(),"failed",row.revision(),"写入失败，请先刷新核对成绩"));
            }
        }
        if (submit) {
            long count = results.stream().filter(row -> row.status().equals("submitted")).count();
            if (count>0) {
                try {
                    activity.notifyRole(SchoolRoles.ADMIN,"收到 " + count + " 条成绩，请复核发布","/home/approvals");
                } catch (RuntimeException ex) {
                    log.warn("发送复核通知失败 ({})",ex.getClass().getSimpleName());
                }
            }
        }
        return results;
    }

    @GetMapping("/history")
    @RequiresRoles(value = {SchoolRoles.ADMIN, SchoolRoles.TEACHER},logical = Logical.OR)
    public List<Map<String,Object>> history(@RequestParam int seid) {
        return journal.history(seid,SecurityUtils.getSubject().hasRole(SchoolRoles.ADMIN) ? null : MySysUser.loginName());
    }
}
