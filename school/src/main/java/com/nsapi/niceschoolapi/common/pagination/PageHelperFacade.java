package com.nsapi.niceschoolapi.common.pagination;

import com.github.pagehelper.PageHelper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

public final class PageHelperFacade {
    private PageHelperFacade() {
    }

    public static void startPage(Integer page, Integer limit) {
        boolean includeCount = true;
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes != null) {
            HttpServletRequest request = attributes.getRequest();
            includeCount = !"false".equalsIgnoreCase(request.getParameter("count"));
        }
        PageHelper.startPage(Math.max(1, page == null ? 1 : page),
                Math.max(1, limit == null ? 10 : limit), includeCount);
    }
}
