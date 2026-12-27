package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import org.apache.shiro.authz.annotation.RequiresRoles;
import com.nsapi.niceschoolapi.entity.*;
import com.nsapi.niceschoolapi.service.StudentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Map;

@Controller
@RequiresRoles(SchoolRoles.ADMIN)
public class StudentController extends BaseController {
    @Autowired
    private StudentService studentService;
    @Autowired
    private com.nsapi.niceschoolapi.service.StudentStatusService statusService;

    // 跳转学生查询页面
    @RequestMapping({"/selectStudent", "/selAllStudent"})
    public String selectStudent() {
        return PageController.APP;
    }

    //  查询所有学生
    @RequestMapping("selStudent")
    @ResponseBody
    public Object selectStu(pageCount pageCount, StudentVO studentVO,
                            @RequestParam(value = "cursor", required = false) String cursor,
                            @RequestParam(value = "count", defaultValue = "true") boolean includeCount){
        if (cursor != null && !cursor.isBlank()) {
            int limit = Math.max(1, Math.min(pageCount.getLimit(), 200));
            int afterSid;
            try {
                afterSid = Integer.parseInt(cursor);
            } catch (NumberFormatException invalidCursor) {
                return com.nsapi.niceschoolapi.common.base.PageData.fromCursor(java.util.List.of(), null, false);
            }
            List<Map> rows = studentService.selStudentAfter(studentVO, afterSid, limit + 1);
            boolean hasMore = rows.size() > limit;
            if (hasMore) rows = rows.subList(0, limit);
            String next = hasMore && !rows.isEmpty() ? String.valueOf(rows.get(rows.size() - 1).get("sid")) : null;
            return com.nsapi.niceschoolapi.common.base.PageData.fromCursor(rows, next, hasMore);
        }
        LayuiResult<Map> result = new LayuiResult<>();
        List<Map> list = studentService.selStudent(studentVO,pageCount);
        int count = includeCount ? studentService.selCount(studentVO) : -1;
        result.setData(list);
        result.setCount(count);
        return result;
    }

    //  查询所有学院
    @RequestMapping("selDepartment")
    @ResponseBody
    public LayuiResult<Map> selDepartment(){
        List<DepartmentDB> selDepartment = studentService.selDepartment();
        LayuiResult result = new LayuiResult();
        result.setData(selDepartment);
        return result;
    }

    //  根据学院查询专业
    @RequestMapping("selectdid")
    @ResponseBody
    public LayuiResult<Map> selMajorDB(Integer did){
        List<MajorDB> major  =studentService.selMajorDB(did);
        LayuiResult result = new LayuiResult();
        result.setData(major);
        return result;
    }
    //  根据专业查询年级
    @RequestMapping("selectmid")
    @ResponseBody
    public LayuiResult<Map> selGradeDB(Integer mid){
        List<GradeDB> grade = studentService.selGradeDB(mid);
        LayuiResult result = new LayuiResult();
        result.setData(grade);
        return result;
    }

    //  根据年级查询班级
    @RequestMapping("selectgid")
    @ResponseBody
    public LayuiResult<Map> selClassinfoDB(Integer gid){
        List<ClassinfoDB> classinfo = studentService.selClassinfoDB(gid);
        LayuiResult result = new LayuiResult();
        result.setData(classinfo);
        return result;
    }

    //  根据id查询一条学生信息以此进行修改
    @RequestMapping("/selStudentId")
    public String selStudentId() {
        return PageController.APP;
    }

    //  根据id查询显示学生详细信息
    @RequestMapping("/selectMessage")
    public String selectMessage() {
        return PageController.APP;
    }

    //  修改用户信息
    @SysLog("修改学生")
    @PostMapping("/updateStudent")
    @ResponseBody
    public LayuiResult<StudentDB> updateStudent(StudentDB studentDB, String birthday) throws Exception{
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd");
        Date date=format.parse(birthday);
        studentDB.setSbirthday(date);
        LayuiResult<StudentDB> result = new LayuiResult<>();
        result.setMsg(statusService.update(studentDB));
        return result;
    }
}
