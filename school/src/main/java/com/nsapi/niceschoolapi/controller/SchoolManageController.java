package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import org.apache.shiro.authz.annotation.RequiresRoles;
import com.nsapi.niceschoolapi.common.pagination.PageHelperFacade;
import com.nsapi.niceschoolapi.common.base.PageData;
import com.nsapi.niceschoolapi.entity.*;
import com.nsapi.niceschoolapi.service.SchoolManageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

@Controller
@RequiresRoles(SchoolRoles.ADMIN)
@RequestMapping("schoolmanage")
public class SchoolManageController extends BaseController {
    @Autowired
    private SchoolManageService schoolManageService;

    /**
     * 进入班级管理页面
     */
    @RequestMapping("classmanage")
    public String classmanage() {
        return PageController.APP;
    }

    /**
     * 进入年级管理页面
     */
    @RequestMapping("grademanage")
    public String grademanage() {
        return PageController.APP;
    }

    /**
     * 进入专业管理页面
     */
    @RequestMapping("majormanage")
    public String majormanage() {
        return PageController.APP;
    }

    /**
     * 进入学院管理页面
     */
    @RequestMapping("dpmmanage")
    public String dpmmanage() {
        return PageController.APP;
    }

    /*******************************************************************学院管理*********************************************************************/

    /**
     * 添加学院
     */
    @SysLog("新增学院")
    @PostMapping("addonedpm")
    @ResponseBody
    public Object addOneDpm(DepartmentDB departmentDB) {
        int check = schoolManageService.checkOneDpm(departmentDB);
        if (check > 0) {
            return false;
        } else {
            int r = schoolManageService.addOneDpm(departmentDB);
            if (r == 1) {
                return true;
            } else {
                return false;
            }
        }

    }

    /**
     * 获取学院列表
     */
    @RequestMapping("findalldpm")
    @ResponseBody
    public Object findAllDpm(SchoolManageVO schoolManageVO, Integer page, Integer limit) {
        PageHelperFacade.startPage(page, limit);
        return PageData.fromRows(schoolManageService.findAllDpm(schoolManageVO));
    }

    /**
     * 编辑学院
     */
    @SysLog("修改学院")
    @PostMapping("editonedpm")
    @ResponseBody
    public Object editOneDpm(DepartmentDB departmentDB) {
        int check = schoolManageService.checkOneDpm(departmentDB);
        if (check > 0) {
            return false;
        } else {
            int r = schoolManageService.editOneDpm(departmentDB);
            if (r == 1) {
                return true;
            } else {
                return false;
            }
        }
    }

    /*******************************************************************专业管理*********************************************************************/

    /**
     * 添加专业
     */
    @SysLog("新增专业")
    @PostMapping("addonemajor")
    @ResponseBody
    public Object addOneMajor(MajorDB majorDB) {
        int check = schoolManageService.checkOneMajor(majorDB);
        if (check > 0) {
            return false;
        } else {
            int r = schoolManageService.addOneMajor(majorDB);
            if (r == 1) {
                return true;
            } else {
                return false;
            }
        }
    }

    /**
     * 获取专业列表
     */
    @RequestMapping("findallmajor")
    @ResponseBody
    public Object findAllMajor(SchoolManageVO schoolManageVO, Integer page, Integer limit) {
        PageHelperFacade.startPage(page, limit);
        return PageData.fromRows(schoolManageService.findAllMajor(schoolManageVO));
    }

    /**
     * 编辑专业
     */
    @SysLog("修改专业")
    @PostMapping("editonemajor")
    @ResponseBody
    public Object editOneMajor(MajorDB majorDB) {
        int check = schoolManageService.checkOneMajor(majorDB);
        if (check > 0) {
            return false;
        } else {
            int r = schoolManageService.editOneMajor(majorDB);
            if (r == 1) {
                return true;
            } else {
                return false;
            }
        }
    }

    /*******************************************************************年级管理*********************************************************************/

    /**
     * 添加年级
     */
    @SysLog("新增年级")
    @PostMapping("addonegrade")
    @ResponseBody
    public Object addOneGrade(GradeDB gradeDB) {
        int check = schoolManageService.checkOneGrade(gradeDB);
        if (check > 0) {
            return false;
        } else {
            int r = schoolManageService.addOneGrade(gradeDB);
            if (r == 1) {
                return true;
            } else {
                return false;
            }
        }
    }

    /**
     * 获取年级列表
     */
    @RequestMapping("findallgrade")
    @ResponseBody
    public Object findAllGrade(SchoolManageVO schoolManageVO, Integer page, Integer limit) {
        PageHelperFacade.startPage(page, limit);
        return PageData.fromRows(schoolManageService.findAllGrade(schoolManageVO));
    }

    /**
     * 级联获取专业列表
     */
    @RequestMapping("jlselmajor")
    @ResponseBody
    public Object jlSelMajor(SchoolManageVO schoolManageVO, Integer page, Integer limit) {
        PageHelperFacade.startPage(page, limit);
        return PageData.fromRows(schoolManageService.jlSelMajor(schoolManageVO));
    }

    /**
     * 编辑年级
     */
    @SysLog("修改年级")
    @PostMapping("editonegrade")
    @ResponseBody
    public Object editOneGrade(GradeDB gradeDB) {
        int check = schoolManageService.checkOneGrade(gradeDB);
        if (check > 0) {
            return false;
        } else {
            int r = schoolManageService.editOneGrade(gradeDB);
            if (r == 1) {
                return true;
            } else {
                return false;
            }
        }
    }

/*******************************************************************年级管理*********************************************************************/

    /**
     * 添加班级
     */
    @SysLog("新增班级")
    @PostMapping("addoneclass")
    @ResponseBody
    public Object addOneClass(ClassinfoDB classinfoDB) {
        int check = schoolManageService.checkOneClass(classinfoDB);
        if (check > 0) {
            return false;
        } else {
            int r = schoolManageService.addOneClass(classinfoDB);
            if (r == 1) {
                return true;
            } else {
                return false;
            }
        }
    }

    /**
     * 获取班级列表
     */
    @RequestMapping("findallclass")
    @ResponseBody
    public Object findAllClass(SchoolManageVO schoolManageVO, Integer page, Integer limit) {
        PageHelperFacade.startPage(page, limit);
        return PageData.fromRows(schoolManageService.findAllClass(schoolManageVO));
    }

    /**
     * 级联获取年级列表
     */
    @RequestMapping("jlselgrade")
    @ResponseBody
    public Object jlSelGrade(SchoolManageVO schoolManageVO, Integer page, Integer limit) {
        PageHelperFacade.startPage(page, limit);
        return PageData.fromRows(schoolManageService.jlSelGrade(schoolManageVO));
    }

    /**
     * 编辑班级
     */
    @SysLog("修改班级")
    @PostMapping("editoneclass")
    @ResponseBody
    public Object editOneClass(ClassinfoDB classinfoDB) {
        int check = schoolManageService.checkOneClass(classinfoDB);
        if (check > 0) {
            return false;
        } else {
            int r = schoolManageService.editOneClass(classinfoDB);
            if (r == 1) {
                return true;
            } else {
                return false;
            }
        }
    }

/*******************************************************************条件查询*********************************************************************/

    /**
     * 条件查询班级
     */
    @RequestMapping("tjselclass")
    @ResponseBody
    public Object tjSelClass(SchoolManageVO schoolManageVO, Integer page, Integer limit) {
        PageHelperFacade.startPage(page, limit);
        return PageData.fromRows(schoolManageService.tjSelClass(schoolManageVO));
    }

    /**
     * 条件查询学院
     */
    @RequestMapping("tjseldpm")
    @ResponseBody
    public Object tjSelDpm(SchoolManageVO schoolManageVO, Integer page, Integer limit) {
        PageHelperFacade.startPage(page, limit);
        return PageData.fromRows(schoolManageService.tjSelDpm(schoolManageVO));
    }

    /**
     * 条件查询专业
     */
    @RequestMapping("tjselmajor")
    @ResponseBody
    public Object tjSelMajor(SchoolManageVO schoolManageVO, Integer page, Integer limit) {
        PageHelperFacade.startPage(page, limit);
        return PageData.fromRows(schoolManageService.tjSelMajor(schoolManageVO));
    }

    /**
     * 条件查询年级
     */
    @RequestMapping("tjselgrade")
    @ResponseBody
    public Object tjSelGrade(SchoolManageVO schoolManageVO, Integer page, Integer limit) {
        PageHelperFacade.startPage(page, limit);
        return PageData.fromRows(schoolManageService.tjSelGrade(schoolManageVO));
    }

}
