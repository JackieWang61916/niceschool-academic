package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.entity.Menu;
import com.nsapi.niceschoolapi.entity.Role;
import com.nsapi.niceschoolapi.entity.ShowMenuVo;
import com.nsapi.niceschoolapi.entity.User;
import com.nsapi.niceschoolapi.service.MenuService;
import com.nsapi.niceschoolapi.service.RoleService;
import com.nsapi.niceschoolapi.service.UserService;
import org.apache.shiro.SecurityUtils;
import org.apache.shiro.authz.annotation.RequiresAuthentication;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.IntStream;

/** Explicit form projections, so account secrets and unrelated memberships never enter the SPA. */
@RestController
@RequestMapping("/api")
@RequiresAuthentication
public class SessionController {
    private static final String[] ACTIONS = {
            "sys:user:list", "sys:user:add", "sys:user:edit", "sys:user:lock", "sys:user:delete",
            "sys:role:list", "sys:role:add", "sys:role:edit", "sys:role:delete",
            "sys:menu:list", "sys:menu:add", "sys:menu:edit", "sys:menu:delete"
    };
    private final UserService users;
    private final RoleService roles;
    private final MenuService menus;

    public SessionController(UserService users, RoleService roles, MenuService menus) {
        this.users = users;
        this.roles = roles;
        this.menus = menus;
    }

    public record RoleOption(String id, String name) {
        static RoleOption from(Role role) { return new RoleOption(role.getId(), role.getName()); }
    }

    public record Account(String id, String loginName, String nickName, String tel, String email, String icon,
                          String remarks, Boolean locked, Boolean adminUser, List<RoleOption> roles) {
        static Account from(User user) {
            return new Account(user.getId(), user.getLoginName(), user.getNickName(), user.getTel(),
                    user.getEmail(), user.getIcon(), user.getRemarks(), user.getLocked(), user.getAdminUser(),
                    user.getRoleLists().stream().map(RoleOption::from).toList());
        }
    }

    public record Session(Account account, List<ShowMenuVo> menus, List<String> permissions) {}

    @GetMapping("/session")
    public Session session() {
        var subject = SecurityUtils.getSubject();
        var user = users.findUserById(MySysUser.id());
        if (user == null || Boolean.TRUE.equals(user.getLocked()) || Boolean.TRUE.equals(user.getDelFlag())
                || !Objects.equals(user.getLoginName(), MySysUser.loginName())) {
            subject.logout();
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        boolean[] allowed = subject.isPermitted(ACTIONS);
        List<String> permissions = IntStream.range(0, ACTIONS.length)
                .filter(i -> allowed[i]).mapToObj(i -> ACTIONS[i]).toList();
        return new Session(Account.from(user), menus.getShowMenuByUser(user.getId()), permissions);
    }

    public record AccountEditor(Account account, List<RoleOption> roles) {}

    @GetMapping("/accounts/new")
    @RequiresPermissions("sys:user:add")
    public AccountEditor createAccount() {
        return new AccountEditor(null, roles.selectAll().stream().map(RoleOption::from).toList());
    }

    @GetMapping("/accounts/edit")
    @RequiresPermissions("sys:user:edit")
    public AccountEditor editAccount(@RequestParam String id) {
        User user = users.findUserById(id);
        if (user == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return new AccountEditor(Account.from(user), roles.selectAll().stream().map(RoleOption::from).toList());
    }

    public record RoleEditor(String id, String name, String remarks, boolean builtIn,
                             List<String> menuIds, List<Menu> menus) {}

    @GetMapping("/roles/new")
    @RequiresPermissions("sys:role:add")
    public RoleEditor createRole() {
        return new RoleEditor(null, "", "", false, List.of(), menuOptions());
    }

    @GetMapping("/roles/edit")
    @RequiresPermissions("sys:role:edit")
    public RoleEditor editRole(@RequestParam String id) {
        Role role = roles.getRoleById(id);
        if (role == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return new RoleEditor(id, role.getName(), role.getRemarks(), SchoolRoles.isBuiltIn(role.getName()),
                role.getMenuSet().stream().map(Menu::getId).toList(), menuOptions());
    }

    private List<Menu> menuOptions() {
        // The editor builds a tree from the flat list, including non-visible button permissions.
        return menus.selectAllMenuList(Map.of("del_flag", false));
    }

    @GetMapping("/menus/item")
    @RequiresPermissions("sys:menu:edit")
    public Menu editMenu(@RequestParam String id) {
        var menu = menus.selectById(id);
        if (menu == null || Boolean.TRUE.equals(menu.getDelFlag())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return menu;
    }
}
