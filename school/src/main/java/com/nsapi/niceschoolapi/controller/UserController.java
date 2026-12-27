package com.nsapi.niceschoolapi.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.nsapi.niceschoolapi.common.pagination.PageHelperFacade;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.nsapi.niceschoolapi.entity.User;
import com.nsapi.niceschoolapi.service.UploadService;
import com.nsapi.niceschoolapi.service.UserService;
import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.base.PageData;
import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.common.config.MyWebMvcConfigurer;
import com.nsapi.niceschoolapi.common.exception.InvalidAccountException;
import com.nsapi.niceschoolapi.common.util.ResponseEntity;
import org.apache.commons.lang3.StringUtils;
import org.apache.shiro.SecurityUtils;
import org.apache.shiro.authz.annotation.RequiresAuthentication;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.util.WebUtils;

import jakarta.servlet.ServletRequest;
import java.io.IOException;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Controller
@RequestMapping("admin/system/user")
public class UserController {
    private static final Logger log = LoggerFactory.getLogger(UserController.class);

    @Autowired
    UserService userService;

    @Autowired
    UploadService uploadService;

    @GetMapping("list")
    @RequiresPermissions("sys:user:list")
    @SysLog("跳转系统用户列表页面")
    public String list() {
        return PageController.APP;
    }

    @RequiresPermissions("sys:user:list")
    @PostMapping("list")
    @ResponseBody
    public PageData<User> list(@RequestParam(value = "page",defaultValue = "1")Integer page,
                               @RequestParam(value = "limit",defaultValue = "10")Integer limit,
                               ServletRequest request){
        Map map = WebUtils.getParametersStartingWith(request, "s_");
        QueryWrapper<User> userWrapper = new QueryWrapper<>();
        userWrapper.eq("del_flag", false);
        if(!map.isEmpty()){
            String type = (String) map.get("type");
            if(StringUtils.isNotBlank(type)) {
                userWrapper.eq("is_admin", "admin".equals(type) ? true : false);
            }
            String keys = (String) map.get("key");
            if(StringUtils.isNotBlank(keys)) {
                userWrapper.and(wrapper -> wrapper.like("login_name", keys).or().like("tel", keys).or().like("email", keys));
            }
        }
        PageHelperFacade.startPage(page, limit);
        PageData<User> result = PageData.fromRows(userService.list(userWrapper));
        return result;
    }

    @GetMapping("add")
    @RequiresPermissions("sys:user:add")
    public String addPage() {
        return PageController.APP;
    }

    @RequiresPermissions("sys:user:add")
    @PostMapping("add")
    @ResponseBody
    @SysLog("保存新增系统用户数据")
    public ResponseEntity add(@RequestBody AdminAccountForm form) {
        return saveAccount(form, true);
    }

    @GetMapping("edit")
    @RequiresPermissions("sys:user:edit")
    public String editPage() {
        return PageController.APP;
    }

    @RequiresPermissions("sys:user:edit")
    @PostMapping("edit")
    @ResponseBody
    @SysLog("保存系统用户编辑数据")
    public ResponseEntity edit(@RequestBody AdminAccountForm form) {
        if (StringUtils.isBlank(form.id)) {
            return ResponseEntity.failure("用户ID不能为空");
        }
        return saveAccount(form, false);
    }

    private ResponseEntity saveAccount(AdminAccountForm form, boolean creating) {
        String targetId = creating ? null : form.id;
        if (StringUtils.isBlank(form.loginName)) {
            return ResponseEntity.failure("登录名不能为空");
        }
        Set<String> roleIds = idsOf(form.roleLists);
        if (roleIds.isEmpty()) {
            return ResponseEntity.failure("请至少选择一个有效角色");
        }
        User user = new User();
        user.setId(targetId);
        user.setLoginName(form.loginName);
        user.setNickName(form.nickName);
        user.setTel(form.tel);
        user.setEmail(form.email);
        user.setLocked(form.locked);
        user.setAdminUser(form.adminUser);
        try {
            if (creating) {
                user.setPassword(form.password);
                user.setLocked(Boolean.TRUE.equals(form.locked));
                user.setAdminUser(Boolean.TRUE.equals(form.adminUser));
                userService.saveUser(user, roleIds);
            } else if (!userService.updateUser(user, roleIds, MySysUser.id())) {
                return ResponseEntity.failure("用户不存在或已删除");
            }
        } catch (InvalidAccountException e) {
            return ResponseEntity.failure(e.getMessage());
        }
        return ResponseEntity.success("操作成功");
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class AdminAccountForm {
        public String id;
        public String loginName;
        public String nickName;
        public String tel;
        public String email;
        public Boolean locked;
        public Boolean adminUser;
        public List<IdReference> roleLists;
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        public String password;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class IdReference {
        public String id;
    }

    private static Set<String> idsOf(List<IdReference> items) {
        Set<String> ids = new LinkedHashSet<>();
        if (items != null) {
            for (IdReference item : items) {
                if (item == null || StringUtils.isBlank(item.id)) {
                    return Collections.emptySet();
                }
                ids.add(item.id);
            }
        }
        return ids;
    }

    @RequiresPermissions("sys:user:lock")
    @PostMapping("lock")
    @ResponseBody
    @SysLog("锁定或开启系统用户")
    public ResponseEntity lock(@RequestParam(value = "id",required = false)String id){
        if(StringUtils.isBlank(id)){
            return ResponseEntity.failure("参数错误");
        }
        if (!userService.lockUser(id, MySysUser.id())) {
            return ResponseEntity.failure("用户不存在");
        }
        return ResponseEntity.success("操作成功");
    }

    @RequiresPermissions("sys:user:delete")
    @PostMapping("delete")
    @ResponseBody
    @SysLog("删除系统用户数据(单个)")
    public ResponseEntity delete(@RequestParam(value = "id",required = false)String id){
        if(StringUtils.isBlank(id)){
            return ResponseEntity.failure("参数错误");
        }
        if (!userService.deleteUsers(Collections.singleton(id), MySysUser.id())) {
            return ResponseEntity.failure("用户不存在或属于后台账户");
        }
        return ResponseEntity.success("操作成功");
    }

    @RequiresPermissions("sys:user:delete")
    @PostMapping("deleteSome")
    @ResponseBody
    @SysLog("删除系统用户数据(多个)")
    public ResponseEntity deleteSome(@RequestBody List<IdReference> users){
        Set<String> ids = idsOf(users);
        if (ids.isEmpty()) {
            return ResponseEntity.failure("请选择需要删除的用户");
        }
        if (!userService.deleteUsers(ids, MySysUser.id())) {
            return ResponseEntity.failure("所选用户中包含不存在的用户或后台账户");
        }
        return ResponseEntity.success("操作成功");
    }

    @GetMapping("userinfo")
    @RequiresAuthentication
    public String toEditMyInfo() {
        String userId = MySysUser.id();
        User user = userService.findUserById(userId);
        if (user == null || Boolean.TRUE.equals(user.getLocked())) {
            SecurityUtils.getSubject().logout();
            return "redirect:/home";
        }
        return PageController.APP;
    }

    @SysLog("系统用户个人信息修改")
    @RequiresAuthentication
    @PostMapping("saveUserinfo")
    @ResponseBody
    public ResponseEntity saveUserInfo(@RequestParam(value = "nickName", required = false) String nickName,
                                       @RequestParam(value = "tel", required = false) String tel,
                                       @RequestParam(value = "email", required = false) String email,
                                       @RequestParam(value = "remarks", required = false) String remarks,
                                       @RequestParam(value = "icon", required = false) String icon) {
        String id = MySysUser.id();
        if (StringUtils.isNotBlank(icon) && !(icon.startsWith("/static/upload/")
                && MyWebMvcConfigurer.isAvatarFileName(icon.substring("/static/upload/".length())))) {
            User stored = userService.getById(id);
            if (stored == null || !icon.equals(stored.getIcon())) {
                return ResponseEntity.failure("头像地址无效，请重新上传");
            }
            icon = null;
        }
        User profile = new User();
        profile.setId(id);
        profile.setNickName(nickName);
        profile.setTel(tel);
        profile.setEmail(email);
        profile.setRemarks(remarks);
        profile.setIcon(icon);
        try {
            if (!userService.updateProfile(profile)) {
                return ResponseEntity.failure("账户不可用");
            }
        } catch (InvalidAccountException e) {
            return ResponseEntity.failure(e.getMessage());
        }
        return ResponseEntity.success("操作成功");
    }

    @GetMapping("changePassword")
    @RequiresAuthentication
    public String changePassword() {
        return PageController.APP;
    }

    @RequiresAuthentication
    @SysLog("用户修改密码")
    @PostMapping("changePassword")
    @ResponseBody
    public ResponseEntity changePassword(@RequestParam(value = "oldPwd",required = false)String oldPwd,
                                       @RequestParam(value = "newPwd",required = false)String newPwd,
                                       @RequestParam(value = "confirmPwd",required = false)String confirmPwd){
        if(StringUtils.isBlank(oldPwd)){
            return ResponseEntity.failure("旧密码不能为空");
        }
        if (StringUtils.isBlank(newPwd) || newPwd.length() < 6) {
            return ResponseEntity.failure("新密码不能少于6位");
        }
        if(StringUtils.isBlank(confirmPwd)){
            return ResponseEntity.failure("确认密码不能为空");
        }
        if(!confirmPwd.equals(newPwd)){
            return ResponseEntity.failure("确认密码与新密码不一致");
        }
        if (!userService.changePassword(MySysUser.id(), oldPwd, newPwd)) {
            return ResponseEntity.failure("旧密码错误或账户状态已变化");
        }
        SecurityUtils.getSubject().logout();
        return ResponseEntity.success("操作成功");
    }

    @SysLog("上传头像")
    @RequiresAuthentication
    @PostMapping("uploadFace")
    @ResponseBody
    public ResponseEntity uploadFile(@RequestParam("icon") MultipartFile file) {
        try {
            String url = uploadService.upload(file);
            Map<String, String> data = new HashMap<>();
            data.put("url", url);
            data.put("name", file.getOriginalFilename());
            return ResponseEntity.success("操作成功").setAny("data", data);
        } catch (IllegalArgumentException invalid) {
            return ResponseEntity.failure(invalid.getMessage());
        } catch (IOException | NoSuchAlgorithmException e) {
            log.error("头像保存失败", e);
            return ResponseEntity.failure("头像保存失败，请稍后重试");
        }
    }

}
