package com.nsapi.niceschoolapi.common.aspect;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.entity.LayuiResult;
import com.nsapi.niceschoolapi.service.ActivityService;
import com.nsapi.niceschoolapi.service.GradeWorkbook;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.shiro.SecurityUtils;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Aspect
@Component
public class LogAspect {
    private static final Logger LOG = LoggerFactory.getLogger(LogAspect.class);
    private final ActivityService activity;
    public LogAspect(ActivityService activity) { this.activity = activity; }

    @Around("@annotation(action)")
    public Object audit(ProceedingJoinPoint call, SysLog action) throws Throwable {
        long start = System.nanoTime();
        var context = RequestContextHolder.getRequestAttributes();
        HttpServletRequest request = context instanceof ServletRequestAttributes web ? web.getRequest() : null;
        boolean write = request != null && request.getMethod().equals("POST");
        String actor = write ? actor() : null;
        String outcome = "失败";
        try {
            var result = call.proceed();
            outcome = outcome(result);
            return result;
        } finally {
            if (write) {
                try {
                    // Never serialize request bodies, form values, results or exception text into the log.
                    String name = actor == null ? actor() : actor;
                    if (name!=null) activity.log(name, action.value(), resource(request),outcome);
                } catch (RuntimeException ex) {
                    // The original operation may already have committed. Do not report a false rollback.
                    LOG.warn("记录操作失败 {} ({})",action.value(),ex.getClass().getSimpleName());
                }
            }
            LOG.info("操作 {}，结果 {}，耗时 {} ms",action.value(),outcome,TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start));
        }
    }

    private static String actor() {
        return SecurityUtils.getSubject().getPrincipal()==null ? null : MySysUser.loginName();
    }
    private static String resource(HttpServletRequest request) {
        for (String key : List.of("seid","scid","tcsid","tcid","cid","sid","tid","classid","gid","mid","did","nid","id")) {
            String value = request.getParameter(key);
            if (value!=null && value.matches("[A-Za-z0-9_-]{1,36}")) return key + "=" + value;
        }
        return null;
    }
    private static String outcome(Object result) {
        if (result instanceof Map<?,?> map && map.containsKey("success")) return Boolean.TRUE.equals(map.get("success")) ? "成功" : "拒绝";
        if (result instanceof Boolean accepted) return accepted ? "成功" : "拒绝";
        if (result instanceof List<?> rows && !rows.isEmpty() && rows.get(0) instanceof GradeWorkbook.Result) {
            long passed = rows.stream().filter(r -> ((GradeWorkbook.Result)r).status().equals("submitted")).count();
            return passed==0 ? "拒绝" : passed==rows.size() ? "成功" : "部分成功";
        }
        String message = result instanceof LayuiResult<?> response ? response.getMsg() : result instanceof String s ? s : null;
        if (message != null) return message.contains("成功") || message.equals("已选择") ? "成功" : "拒绝";
        return "已处理";
    }
}
