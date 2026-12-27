package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import org.apache.shiro.authz.annotation.RequiresRoles;
import com.nsapi.niceschoolapi.common.pagination.PageHelperFacade;
import com.nsapi.niceschoolapi.common.base.PageData;
import com.nsapi.niceschoolapi.entity.*;
import com.nsapi.niceschoolapi.service.TchCourseService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

@Controller
@RequiresRoles(SchoolRoles.ADMIN)
@RequestMapping("tchcoursemanage")
public class TchCourseController extends BaseController {
    @Autowired
    private TchCourseService tchCourseService;

    /**
     * 进入教师授课管理页面
     */
    @RequestMapping("tchcoursemanage")
    public String classmanage() {
        return PageController.APP;
    }

/*******************************************************************查询*********************************************************************/

    /**
     * 查询全部教师
     */
    @RequestMapping("findalltch")
    @ResponseBody
    public Object findAllTch(TeacherDB teacherDB, Integer page, Integer limit){
        PageHelperFacade.startPage(page, limit);
        return PageData.fromRows(tchCourseService.findAllTch(teacherDB));
    }
    /**
     * 查询全部教师姓名
     */
    @RequestMapping("findalltchbyname")
    @ResponseBody
    public Object findAllTchByName(Integer page, Integer limit){
        PageHelperFacade.startPage(page, limit);
        return PageData.fromRows(tchCourseService.findAllTchByName());
    }
    /**
     * 通过学院查询全部课程
     */
    @RequestMapping("findallcoursebydepartmentname")
    @ResponseBody
    public Object findAllCourseByDepartmentName(TchCourseVO tchCourseVO,Integer page, Integer limit){
        PageHelperFacade.startPage(page, limit);
        return PageData.fromRows(tchCourseService.findAllCourseByDepartmentName(tchCourseVO));
    }
    /**
     * 查询教师授课中级联班级
     */
    @RequestMapping("findtchcourseclassname")
    @ResponseBody
    public Object findTchCourseClassName(ClassinfoDB classinfoDB,Integer page, Integer limit){
        PageHelperFacade.startPage(page, limit);
        return PageData.fromRows(tchCourseService.findTchCourseClassName(classinfoDB));
    }

    /**
     * 查询周
     */
    @RequestMapping("findallweeks")
    @ResponseBody
    public Object findAllWeeks(Integer page, Integer limit){
        PageHelperFacade.startPage(page, limit);
        return PageData.fromRows(tchCourseService.findAllWeeks());
    }
    /**
     * 查询节段
     */
    @RequestMapping("findallschedule")
    @ResponseBody
    public Object findAllSchedule(Integer page, Integer limit){
        PageHelperFacade.startPage(page, limit);
        return PageData.fromRows(tchCourseService.findAllSchedule());
    }

    /**
     * 添加教师授课表记录并返回新数据id
     */

    @SysLog("新增授课安排")
    @PostMapping("addonetchcourse")
    @ResponseBody
    public Object addOneTchCourse(TchCourseVO tchCourseVO){
        return tchCourseService.assign(tchCourseVO);
    }

    /**
     * 查询指定老师教授所有课程
     */
    @RequestMapping("findcoursebytch")
    @ResponseBody
    public Object findCourseByTch(TchCourseVO tchCourseVO,Integer page, Integer limit){
        PageHelperFacade.startPage(page, limit);
        return PageData.fromRows(tchCourseService.findCourseByTch(tchCourseVO));
    }

    /**
     * 教师授课及班级删除
     */

    @SysLog("移除授课安排")
    @PostMapping("deltchcourse")
    @ResponseBody
    public Object delTchCourse(TchCourseVO tchCourseVO){
        return tchCourseService.removeAssignment(tchCourseVO.getTcsid());
    }

}
