package com.nsapi.niceschoolapi.common.aspect;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import java.util.concurrent.TimeUnit;

@Aspect
@Component
public class LogAspect {
    private static final Logger LOG = LoggerFactory.getLogger(LogAspect.class);

    @Around("@annotation(action)")
    public Object audit(ProceedingJoinPoint call, SysLog action) throws Throwable {
        long start = System.nanoTime();
        try {
            return call.proceed();
        } catch (Exception e) {
            LOG.warn("操作异常 {} ({})", action.value(), e.getClass().getSimpleName());
            throw e;
        } finally {
            LOG.info("操作 {}，耗时 {} ms", action.value(), TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
        }
    }
}
