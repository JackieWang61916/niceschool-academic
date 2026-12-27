package com.nsapi.niceschoolapi.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.nsapi.niceschoolapi.common.pagination.PageHelperFacade;
import com.nsapi.niceschoolapi.entity.Role;
import com.nsapi.niceschoolapi.entity.User;
import com.nsapi.niceschoolapi.service.RoleService;
import com.nsapi.niceschoolapi.service.UserService;
import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.base.PageData;
import com.nsapi.niceschoolapi.common.util.ResponseEntity;
import org.apache.commons.lang3.StringUtils;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.WebUtils;

import jakarta.servlet.ServletRequest;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("admin/system/role")
public class RoleController {

    @Autowired
    RoleService roleService;

    @Autowired
    UserService userService;

    @RequiresPermissions("sys:role:list")
    @GetMapping("list")
    public String list() {
        return PageController.APP;
    }

    @RequiresPermissions("sys:role:list")
    @PostMapping("list")
    @ResponseBody
    public PageData<Role> list(@RequestParam(value = "page",defaultValue = "1")Integer page,
                                @RequestParam(value = "limit",defaultValue = "10")Integer limit,
                                ServletRequest request){
        Map map = WebUtils.getParametersStartingWith(request, "s_");
        QueryWrapper<Role> roleWrapper = new QueryWrapper<>();
        roleWrapper.eq("del_flag",false);
        if(!map.isEmpty()){
            String keys = (String) map.get("key");
            if(StringUtils.isNotBlank(keys)) {
                roleWrapper.like("name", keys);
            }
        }
        PageHelperFacade.startPage(page, limit);
        PageData<Role> result = PageData.fromRows(roleService.list(roleWrapper));
        setUserToRole(result.getData());
        return result;
    }

    private List<Role> setUserToRole(List<Role> roles){
        Set<String> ids = new LinkedHashSet<>();
        for (Role role : roles) {
            if (StringUtils.isNotBlank(role.getCreateId())) {
                ids.add(role.getCreateId());
            }
            if (StringUtils.isNotBlank(role.getUpdateId())) {
                ids.add(role.getUpdateId());
            }
        }
        if (!ids.isEmpty()) {
            Map<String, User> users = userService.findAuditUsers(ids);
            for (Role role : roles) {
                role.setCreateUser(users.get(role.getCreateId()));
                role.setUpdateUser(users.get(role.getUpdateId()));
            }
        }
        return roles;
    }

    @RequiresPermissions("sys:role:add")
    @GetMapping("add")
    public String addPage() {
        return PageController.APP;
    }

    @RequiresPermissions("sys:role:add")
    @PostMapping("add")
    @ResponseBody
    @SysLog("保存新增角色数据")
    public ResponseEntity add(@RequestBody Role role){
        if(StringUtils.isBlank(role.getName())){
            return ResponseEntity.failure("角色名称不能为空");
        }
        if (!roleService.saveRole(role)) {
            return ResponseEntity.failure("角色名称已使用或为系统保留");
        }
        return ResponseEntity.success("操作成功");
    }

    @RequiresPermissions("sys:role:edit")
    @GetMapping("edit")
    public String editPage() {
        return PageController.APP;
    }

    @RequiresPermissions("sys:role:edit")
    @PostMapping("edit")
    @ResponseBody
    @SysLog("保存编辑角色数据")
    public ResponseEntity edit(@RequestBody Role role){
        if(StringUtils.isBlank(role.getId())){
            return ResponseEntity.failure("角色ID不能为空");
        }
        if(StringUtils.isBlank(role.getName())){
            return ResponseEntity.failure("角色名称不能为空");
        }
        if (!roleService.updateRole(role)) {
            return ResponseEntity.failure("角色不存在、名称已使用或系统角色名称不可修改");
        }
        return ResponseEntity.success("操作成功");
    }

    @RequiresPermissions("sys:role:delete")
    @PostMapping("delete")
    @ResponseBody
    @SysLog("删除角色数据")
    public ResponseEntity delete(@RequestParam(value = "id",required = false)String id){
        if(StringUtils.isBlank(id)){
            return ResponseEntity.failure("角色ID不能为空");
        }
        return deleteByIds(Collections.singleton(id));
    }

    @RequiresPermissions("sys:role:delete")
    @PostMapping("deleteSome")
    @ResponseBody
    @SysLog("多选删除角色数据")
    public ResponseEntity deleteSome(@RequestBody List<Role> roles){
        if(roles == null || roles.size()==0){
            return ResponseEntity.failure("请选择需要删除的角色");
        }
        Set<String> ids = new LinkedHashSet<>();
        for (Role role : roles) {
            if (role == null || StringUtils.isBlank(role.getId())) {
                return ResponseEntity.failure("角色ID不能为空");
            }
            ids.add(role.getId());
        }
        return deleteByIds(ids);
    }

    private ResponseEntity deleteByIds(Set<String> ids) {
        if (!roleService.deleteRoles(ids)) {
            return ResponseEntity.failure("所选角色中包含系统角色或不存在的角色");
        }
        return ResponseEntity.success("操作成功");
    }
}
