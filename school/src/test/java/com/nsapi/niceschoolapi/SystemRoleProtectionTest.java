package com.nsapi.niceschoolapi;

import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.common.realm.AuthRealm.ShiroUser;
import com.nsapi.niceschoolapi.controller.RoleController;
import com.nsapi.niceschoolapi.entity.Menu;
import com.nsapi.niceschoolapi.entity.Role;
import com.nsapi.niceschoolapi.entity.User;
import com.nsapi.niceschoolapi.service.RoleService;
import com.nsapi.niceschoolapi.service.UserService;
import org.apache.shiro.subject.Subject;
import org.apache.shiro.util.ThreadContext;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import static org.junit.Assert.*;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.Mockito.*;

@RunWith(SpringRunner.class)
@SpringBootTest(classes = NiceschoolapiApplication.class, properties =
        "spring.datasource.url=jdbc:h2:mem:protectedRoles;MODE=MySQL;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
public class SystemRoleProtectionTest {
    @Autowired private RoleService roles;
    @Autowired private UserService users;
    @Autowired private JdbcTemplate db;
    private RoleController controller;

    @Before
    public void setUp() {
        db.execute("create table if not exists sys_role(id varchar primary key, name varchar, remarks varchar,"
                + " create_date timestamp, create_by varchar, update_date timestamp, update_by varchar, del_flag boolean)");
        db.execute("create table if not exists sys_role_menu(role_id varchar, menu_id varchar)");
        db.execute("create table if not exists sys_user_role(role_id varchar, user_id varchar)");
        db.execute("create table if not exists sys_menu(id varchar, name varchar, permission varchar, icon varchar,"
                + " href varchar, bg_color varchar, sort int, parent_id varchar, del_flag boolean)");
        db.update("delete from sys_menu");
        db.update("insert into sys_menu(id,del_flag) values ('replacement-menu',false)");
        db.update("delete from sys_role_menu");
        db.update("delete from sys_user_role");
        db.update("delete from sys_role");
        for (String name : Arrays.asList(SchoolRoles.ADMIN, SchoolRoles.TEACHER, SchoolRoles.STUDENT, "custom")) {
            db.update("insert into sys_role(id,name,del_flag) values (?,?,false)", name, name);
            db.update("insert into sys_role_menu(role_id,menu_id) values (?,?)", name, "original");
            db.update("insert into sys_user_role(role_id,user_id) values (?,?)", name, "staff");
        }
        Subject subject = mock(Subject.class);
        when(subject.getPrincipal()).thenReturn(new ShiroUser("staff", "staff", "staff", null));
        ThreadContext.bind(subject);
        controller = new RoleController();
        ReflectionTestUtils.setField(controller, "roleService", roles);
    }

    @After
    public void releaseSubject() {
        ThreadContext.unbindSubject();
    }

    private Role role(String id, String name) {
        Role role = new Role();
        role.setId(id);
        role.setName(name);
        return role;
    }

    @Test
    public void roleListLoadsAuditUsersTogetherAndPreservesTheirDetails() {
        db.execute("create table sys_user(id varchar_ignorecase(36) primary key, login_name varchar,"
                + " nick_name varchar, tel varchar, email varchar, password varchar, salt varchar,"
                + " icon varchar, locked boolean, is_admin boolean, del_flag boolean, remarks varchar)");
        db.update("insert into sys_user(id,login_name,nick_name,locked,del_flag) values"
                + " ('staff','staff-login','  ',true,false),('guest','guest-login','Guest',false,false),"
                + " ('retired','retired-login','Retired',false,true)");
        db.update("insert into sys_menu(id,name,permission,del_flag) values ('original','List','sys:role:list',false)");
        db.update("update sys_role set create_by='STAFF',update_by='staff' where id=?", SchoolRoles.ADMIN);
        db.update("update sys_role set create_by='staff',update_by='retired' where id=?", SchoolRoles.TEACHER);
        db.update("update sys_role set create_by='guest',update_by='missing' where id=?", SchoolRoles.STUDENT);
        db.execute("set query_statistics true");
        UserService observed = mock(UserService.class, delegatesTo(users));
        ReflectionTestUtils.setField(controller, "userService", observed);
        MockHttpServletRequest request = new MockHttpServletRequest();
        Map<String, Role> page = controller.list(1, 10, request).getData().stream()
                .collect(Collectors.toMap(Role::getId, Function.identity()));

        verify(observed).findAuditUsers(new HashSet<>(Arrays.asList("STAFF","staff","retired","guest","missing")));
        User staff = page.get(SchoolRoles.ADMIN).getCreateUser();
        assertEquals("staff", staff.getId());
        assertEquals("staff-login", staff.getNickName());
        assertTrue(staff.getLocked());
        assertEquals(4, staff.getRoleLists().size());
        assertEquals(1, staff.getMenus().size());
        assertEquals("sys:role:list", staff.getMenus().iterator().next().getPermission());
        assertEquals("staff-login", page.get(SchoolRoles.ADMIN).getUpdateUser().getNickName());
        assertEquals("staff-login", page.get(SchoolRoles.TEACHER).getCreateUser().getNickName());
        assertNull(page.get(SchoolRoles.TEACHER).getUpdateUser());
        assertEquals("Guest", page.get(SchoolRoles.STUDENT).getCreateUser().getNickName());
        assertNull(page.get(SchoolRoles.STUDENT).getUpdateUser());
        assertNull(page.get("custom").getCreateUser());
        request.addParameter("s_key", "custom");
        assertEquals(1, controller.list(1, 10, request).getData().size());
        verifyNoMoreInteractions(observed);
        assertEquals(1L, db.queryForObject("select sum(execution_count) from information_schema.query_statistics"
                + " where lower(sql_statement) like 'select audit.requested_id,%'", Long.class).longValue());

        LinkedHashSet<String> largePage = new LinkedHashSet<>();
        for (int i = 0; i < 100; i++) {
            largePage.add("missing-" + i);
        }
        largePage.add("staff");
        assertEquals("staff-login", users.findAuditUsers(largePage).get("staff").getNickName());
    }

    @Test
    public void reservedNamesCannotBeRenamedOrDeletedAndMenuPermissionsRemainEditable() {
        for (String name : Arrays.asList(SchoolRoles.ADMIN, SchoolRoles.TEACHER, SchoolRoles.STUDENT)) {
            assertEquals(false, controller.edit(role(name, "replacement")).get("success"));
            assertEquals(false, controller.delete(name).get("success"));
            Role form = role(name, name);
            form.setDelFlag(true);
            Menu menu = new Menu();
            menu.setId("replacement-menu");
            form.setMenuSet(Collections.singleton(menu));
            assertEquals(true, controller.edit(form).get("success"));
            assertEquals(name, db.queryForObject("select name from sys_role where id=? and del_flag=false", String.class, name));
            assertEquals("replacement-menu", db.queryForObject("select menu_id from sys_role_menu where role_id=?", String.class, name));
        }
    }

    @Test
    public void incompleteMenuTreeIsRejectedWithoutRemovingExistingGrants() {
        db.update("insert into sys_menu(id,parent_id,del_flag) values ('edit','replacement-menu',false)");
        Role form = role("custom", "custom");
        Menu action = new Menu();
        action.setId("edit");
        form.setMenuSet(Collections.singleton(action));
        assertThrows(com.nsapi.niceschoolapi.common.exception.WorkflowException.class, () -> controller.edit(form));
        assertEquals("original", db.queryForObject("select menu_id from sys_role_menu where role_id='custom'",String.class));
    }

    @Test
    public void mixedBatchUsesStoredRoleNamesAndPreservesAllMembershipsOnRejection() {
        assertEquals(false, controller.deleteSome(Arrays.asList(role("custom", "custom"),
                role(SchoolRoles.ADMIN, "regular"))).get("success"));
        assertEquals(false, controller.deleteSome(Arrays.asList(role("custom", null), role("missing", null))).get("success"));
        assertEquals(4, db.queryForObject("select count(*) from sys_role where del_flag=false", Integer.class).intValue());
        assertEquals(4, db.queryForObject("select count(*) from sys_role_menu", Integer.class).intValue());
        assertEquals(4, db.queryForObject("select count(*) from sys_user_role", Integer.class).intValue());
        assertEquals(true, controller.deleteSome(Collections.singletonList(role("custom", null))).get("success"));
        assertEquals(3, db.queryForObject("select count(*) from sys_role_menu", Integer.class).intValue());
        assertEquals(3, db.queryForObject("select count(*) from sys_user_role", Integer.class).intValue());
    }

    @Test
    public void customRolesCanBeRenamedButCannotAcquireAReservedName() {
        assertEquals(false, controller.add(role(null, SchoolRoles.ADMIN)).get("success"));
        assertEquals(false, controller.edit(role("custom", SchoolRoles.TEACHER)).get("success"));
        assertEquals(true, controller.edit(role("custom", "adviser")).get("success"));
        assertEquals("adviser", db.queryForObject("select name from sys_role where id='custom'", String.class));
    }
}
