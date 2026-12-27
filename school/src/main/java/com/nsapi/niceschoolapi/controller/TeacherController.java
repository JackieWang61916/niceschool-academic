package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import org.apache.shiro.SecurityUtils;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import org.apache.shiro.authz.annotation.RequiresRoles;
import com.nsapi.niceschoolapi.entity.LayuiResult;
import com.nsapi.niceschoolapi.entity.TeacherDB;
import com.nsapi.niceschoolapi.entity.pageCount;
import com.nsapi.niceschoolapi.service.DeleteService;
import com.nsapi.niceschoolapi.service.TeacherService;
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
public class TeacherController {
    @Autowired
    private TeacherService lxxTeacherService;
    @Autowired
    private DeleteService deleteService;

    // 跳转教师查询页面
    @RequestMapping("/selectTeacher")
    public String selectTeacher() {
        return PageController.APP;
    }

    //  查询教师信息
    @RequestMapping("selTeacher")
    @ResponseBody
    public Object selTeacher(TeacherDB teacherDB, pageCount pageCount,
                             @RequestParam(value = "cursor", required = false) String cursor,
                             @RequestParam(value = "count", defaultValue = "true") boolean includeCount){
        if (cursor != null && !cursor.isBlank()) {
            int limit = Math.max(1, Math.min(pageCount.getLimit(), 200));
            int afterTid;
            try {
                afterTid = Integer.parseInt(cursor);
            } catch (NumberFormatException invalidCursor) {
                return com.nsapi.niceschoolapi.common.base.PageData.fromCursor(java.util.List.of(), null, false);
            }
            List<Map> rows = lxxTeacherService.selTeacherAfter(teacherDB, afterTid, limit + 1);
            boolean hasMore = rows.size() > limit;
            if (hasMore) rows = rows.subList(0, limit);
            String next = hasMore && !rows.isEmpty() ? String.valueOf(rows.get(rows.size() - 1).get("tid")) : null;
            return com.nsapi.niceschoolapi.common.base.PageData.fromCursor(rows, next, hasMore);
        }
        LayuiResult<Map> result = new LayuiResult<>();
        //  查询所有教师信息/模糊查询教师信息
        List<Map> list = lxxTeacherService.selTeacher(teacherDB,pageCount);
        //  查询符合条件的教师数量
        int count = includeCount ? lxxTeacherService.selTeacherCount(teacherDB) : -1;
        result.setData(list);
        result.setCount(count);
        return result;
    }

    //  根据教师编号查询教师信息
    @RequestMapping("/selTeacherId")
    public String selTeacherId() {
        return PageController.APP;
    }

    //  根据教师编号查询教师详细信息
    @RequestMapping("/selectTeaMessage")
    public String selectTeaMessage() {
        return PageController.APP;
    }

    //  修改教师信息
    @SysLog("修改教师")
    @PostMapping("/updateTeacher")
    @ResponseBody
    public LayuiResult<TeacherDB> updTeacher(TeacherDB teacherDB, String birthday,Integer expectedTerm) throws Exception{
        LayuiResult result= new LayuiResult();
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd");
        Date date=format.parse(birthday);
        teacherDB.setTbirthday(date);
        Integer state = teacherDB.getTchstate();
        boolean changed;
        if (Integer.valueOf(1).equals(state)) {
            SecurityUtils.getSubject().checkPermission("sys:user:lock");
            changed = deleteService.retireTeacher(teacherDB,expectedTerm);
        } else {
            changed = lxxTeacherService.updTeacher(teacherDB) == 1;
        }
        result.setMsg(changed ? "修改成功！" : "没有可修改的教师记录");
        return result;
    }
}
