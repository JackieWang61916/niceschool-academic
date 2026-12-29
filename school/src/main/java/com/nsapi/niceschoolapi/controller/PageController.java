package com.nsapi.niceschoolapi.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
public class PageController {
    // Keep each bookmarked URL and its existing Shiro checks. Vue resolves the path on first load.
    static final String APP = "forward:/static/ui/index.html";

    @RequestMapping({"/page", "/myTimetable", "/academicAudit", "/academicCalendar", "/academy/programs", "/academy/progress", "/academy/sections", "/academy/rounds", "/academy/waitlist", "/academy/solver", "/academy/exam-office", "/academy/exam-desk", "/academy/requests", "/academy/graduation", "/academy/insights", "/academy/assistant", "/academicReview"})
    public String page() {
        return PageController.APP;
    }

}
