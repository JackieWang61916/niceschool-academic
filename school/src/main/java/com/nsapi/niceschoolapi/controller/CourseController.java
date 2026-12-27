package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import org.apache.shiro.authz.annotation.RequiresRoles;
import com.nsapi.niceschoolapi.common.pagination.PageHelperFacade;
import com.nsapi.niceschoolapi.common.base.PageData;
import com.nsapi.niceschoolapi.entity.*;
import com.nsapi.niceschoolapi.service.CourseService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@Controller
@RequiresRoles(SchoolRoles.ADMIN)
public class CourseController {
    @Autowired
    private CourseService courseService;

    @RequestMapping("selCou")
    public String selCourse() {
        return PageController.APP;
    }
    @RequestMapping("sel")
    @ResponseBody
   public Object sel(Integer page, Integer limit, Course course, String cname,
                     @RequestParam(value = "cursor", required = false) String cursor,
                     @RequestParam(value = "count", defaultValue = "true") boolean includeCount){

        course.setCname(cname);
        if (cursor != null && !cursor.isBlank()) {
            int pageLimit = Math.max(1, Math.min(limit == null ? 10 : limit, 200));
            int afterCid;
            try {
                afterCid = Integer.parseInt(cursor);
            } catch (NumberFormatException invalidCursor) {
                return PageData.fromCursor(java.util.List.of(), null, false);
            }
            List<Course> rows = courseService.selCourseAfter(course, afterCid, pageLimit + 1);
            boolean hasMore = rows.size() > pageLimit;
            if (hasMore) rows = rows.subList(0, pageLimit);
            String next = hasMore && !rows.isEmpty() ? String.valueOf(rows.get(rows.size() - 1).getCid()) : null;
            return PageData.fromCursor(rows, next, hasMore);
        }
        PageHelperFacade.startPage(page, limit);
        PageData<Course> result = PageData.fromRows(courseService.selCourse(course));
        if (!includeCount) result.setCount(null);
        return result;
    }

    @RequestMapping("selJson")
    @ResponseBody
    public Object selJson(){
        return courseService.selJson();
    }
    @RequestMapping("selWeeks")
    @ResponseBody
    public Object selWeeks(){
        List<WeeksDB> weeks  = courseService.selWeeks();
        return weeks;
    }
    @RequestMapping("selSch")
    @ResponseBody
    public Object selSch(){
        List<ScheduleDB> sch  = courseService.selSch();
        return sch;
    }
    @RequestMapping("selCoutu")
    @ResponseBody
    public Object selCoutu(){
        List<CourseTypeDB> coursetype= courseService.selCoutu();

        return coursetype;
    }

    @SysLog("修改课程")
    @PostMapping("update")
    @ResponseBody
    public Object update(Course course){
         int update = courseService.update(course);
        if(update==1){
            return "修改成功";
        }else{
            return "修改失败";
        }

    }
    @SysLog("新增课程")
    @PostMapping("addcou")
    @ResponseBody
    public Object addcou(Course course){
        int addcou = courseService.addcou(course);
        if(addcou==1){
            return "添加成功";
        }else{
            return "添加失败";
        }

    }
    @SysLog("删除课程")
    @PostMapping("delcou")
    @ResponseBody
    public Object delcou(Integer cid){

        int delercou = courseService.delercou(cid);
        //System.out.println(delercou);
        if(delercou>0){
            return "✖  该课程有人在读不可删除";
        }else {
            int add = courseService.delcou(cid);
            if(add==1){
                //return sys.succ;
                return "删除成功";
            }else{
                return "删除失败";
            }
        }

    }

    @SysLog("恢复课程")
    @PostMapping("hfcou")
    @ResponseBody
    public Object hfcou(Integer cid){
        int add = courseService.hfcou(cid);
        if(add==1){
            return "恢复成功";
        }else{
            return "恢复失败";
        }
    }
}
