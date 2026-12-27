package com.nsapi.niceschoolapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nsapi.niceschoolapi.common.exception.InvalidAccountException;
import com.nsapi.niceschoolapi.common.realm.AuthRealm.ShiroUser;
import com.nsapi.niceschoolapi.common.util.Encodes;
import com.nsapi.niceschoolapi.controller.UserController;
import com.nsapi.niceschoolapi.entity.User;
import com.nsapi.niceschoolapi.mapper.UserMapper;
import com.nsapi.niceschoolapi.service.UserService;
import com.nsapi.niceschoolapi.service.impl.UserServiceImpl;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.apache.shiro.authz.UnauthenticatedException;
import org.apache.shiro.spring.security.interceptor.AuthorizationAttributeSourceAdvisor;
import org.apache.shiro.subject.Subject;
import org.apache.shiro.util.ThreadContext;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.ui.ModelMap;

import java.io.InputStream;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.Assert.*;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

public class UserControllerSecurityTest {
    private UserService users;
    private UserMapper mapper;
    private UserServiceImpl service;
    private UserController controller;
    private Subject subject;
    private MockMvc mvc;

    @Before
    public void setUp() {
        users = mock(UserService.class);
        mapper = mock(UserMapper.class);
        service = new UserServiceImpl();
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
        UserController target = new UserController();
        ReflectionTestUtils.setField(target, "userService", users);
        ProxyFactory factory = new ProxyFactory(target);
        factory.addAdvisor(new AuthorizationAttributeSourceAdvisor());
        controller = (UserController) factory.getProxy();
        mvc = MockMvcBuilders.standaloneSetup(controller).build();

        subject = mock(Subject.class);
        when(subject.isAuthenticated()).thenReturn(true);
        when(subject.getPrincipal()).thenReturn(new ShiroUser("current", "student", "Student", null));
        ThreadContext.bind(subject);
    }

    @After
    public void releaseSubject() {
        ThreadContext.unbindSubject();
    }

    @Test
    public void anonymousAndRememberedPrincipalsCannotChangeAccounts() {
        when(subject.isAuthenticated()).thenReturn(false);
        try {
            controller.saveUserInfo("new", null, null, null, null);
            fail("profile requires authentication");
        } catch (UnauthenticatedException expected) {
            // A remembered subject can have a principal without authenticating.
        }
        when(subject.getPrincipal()).thenReturn(null);
        try {
            controller.changePassword("previous", "changed", "changed");
            fail("password change requires authentication");
        } catch (UnauthenticatedException expected) {
            verifyNoInteractions(users);
        }
    }

    @Test
    public void profileUsesSessionIdAndOnlyBindsProfileFields() throws Exception {
        when(users.updateProfile(any(User.class))).thenReturn(true);
        mvc.perform(post("/admin/system/user/saveUserinfo")
                .param("id", "other").param("loginName", "other").param("nickName", "new nickname")
                .param("adminUser", "true").param("locked", "true").param("password", "ignored"))
                .andExpect(jsonPath("$.success").value(true));
        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).updateProfile(saved.capture());
        assertEquals("current", saved.getValue().getId());
        assertEquals("new nickname", saved.getValue().getNickName());
        assertNull(saved.getValue().getLoginName());
        assertNull(saved.getValue().getPassword());
        assertNull(saved.getValue().getAdminUser());
        assertNull(saved.getValue().getLocked());
    }

    @Test
    public void passwordUsesSessionIdAndChecksConfirmation() throws Exception {
        mvc.perform(post("/admin/system/user/changePassword").param("userName", "other")
                .param("oldPwd", "previous").param("newPwd", "changed").param("confirmPwd", "different"))
                .andExpect(jsonPath("$.success").value(false));
        verifyNoInteractions(users);
        verify(subject, never()).logout();
        when(users.changePassword("current", "previous", "changed")).thenReturn(true);
        mvc.perform(post("/admin/system/user/changePassword").param("userName", "other")
                .param("oldPwd", "previous").param("newPwd", "changed").param("confirmPwd", "changed"))
                .andExpect(jsonPath("$.success").value(true));
        verify(users).changePassword("current", "previous", "changed");
        verifyNoMoreInteractions(users);
        verify(subject).logout();
    }

    @Test
    public void disabledAccountsAreLoggedOutOnProfileRead() {
        User locked = new User();
        locked.setLocked(true);
        when(users.findUserById("current")).thenReturn(locked);
        assertEquals("redirect:/home", controller.toEditMyInfo());
        verify(subject).logout();
    }

    @Test
    public void concurrentLegacyLoginCannotOverwriteANewPassword() {
        String oldHash = "b4856f071672ca53e2c37c0564d351d1f866f700";
        String oldSalt = "0102030405060708";
        char[] supplied = "fixture-旧".toCharArray();
        User current = new User();
        current.setPassword("a-new-password");
        Encodes.entryptPassword(current);
        when(mapper.selectById("current")).thenReturn(current);

        assertFalse(service.upgradeLegacyPassword("current", oldHash, oldSalt, supplied));
        ArgumentCaptor<String> nextHash = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> nextSalt = ArgumentCaptor.forClass(String.class);
        verify(mapper).changePassword(eq("current"), eq(oldHash), eq(oldSalt), nextHash.capture(), nextSalt.capture());
        assertTrue(com.nsapi.niceschoolapi.common.util.PasswordStorage.matches(supplied, nextHash.getValue(), nextSalt.getValue()));
        current.setPassword(nextHash.getValue());
        current.setSalt(nextSalt.getValue());
        assertTrue(service.upgradeLegacyPassword("current", oldHash, oldSalt, supplied));
        current.setLocked(true);
        assertFalse(service.upgradeLegacyPassword("current", oldHash, oldSalt, supplied));
    }

    @Test
    public void passwordChangeValidatesCurrentHashAndRequiresMatchingStoredCredentials() {
        User account = new User();
        account.setPassword("previous");
        Encodes.entryptPassword(account);
        when(mapper.selectById("current")).thenReturn(account);
        assertFalse(service.changePassword("current", "incorrect", "changed"));
        verify(mapper, never()).changePassword(anyString(), anyString(), anyString(), anyString(), anyString());

        when(mapper.changePassword(eq("current"), eq(account.getPassword()), eq(account.getSalt()),
                anyString(), anyString())).thenReturn(0, 1);
        assertFalse(service.changePassword("current", "previous", "changed"));
        assertTrue(service.changePassword("current", "previous", "changed"));
        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> salt = ArgumentCaptor.forClass(String.class);
        verify(mapper, times(2)).changePassword(eq("current"), eq(account.getPassword()), eq(account.getSalt()),
                hash.capture(), salt.capture());
        assertNotEquals("changed", hash.getValue());
        assertNotEquals(account.getSalt(), salt.getValue());
    }

    @Test
    public void batchDeletionStopsBeforeWritingIfAnyIdIsProtectedOrMissing() {
        Set<String> ids = new LinkedHashSet<>(Arrays.asList("normal", "protected"));
        when(mapper.lockDeletableUsers(ids)).thenReturn(Collections.singletonList("normal"));
        assertFalse(service.deleteUsers(ids, "current"));
        verify(mapper, never()).deleteUsers(anySet(), anyString());
    }

    @Test
    public void administrativeFormCannotAssignInternalFieldsOrReplaceCredentialsOnEdit() throws Exception {
        String json = "{\"id\":\"target\",\"loginName\":\"teacher\",\"password\":\"initial\","
                + "\"salt\":\"ignored\",\"delFlag\":true,\"createId\":\"ignored\","
                + "\"roleLists\":[{\"id\":\"teacher-role\"}]}";
        UserController.AdminAccountForm form = new ObjectMapper().readValue(json, UserController.AdminAccountForm.class);
        Set<String> roles = Collections.singleton("teacher-role");
        assertTrue((Boolean) controller.add(form).get("success"));
        ArgumentCaptor<User> added = ArgumentCaptor.forClass(User.class);
        verify(users).saveUser(added.capture(), eq(roles));
        assertNull(added.getValue().getId());
        assertNull(added.getValue().getSalt());
        assertNull(added.getValue().getCreateId());
        assertFalse(added.getValue().getDelFlag());
        assertEquals("initial", added.getValue().getPassword());

        when(users.updateUser(any(User.class), eq(roles), eq("current"))).thenReturn(true);
        assertTrue((Boolean) controller.edit(form).get("success"));
        ArgumentCaptor<User> edited = ArgumentCaptor.forClass(User.class);
        verify(users).updateUser(edited.capture(), eq(roles), eq("current"));
        assertEquals("target", edited.getValue().getId());
        assertNull(edited.getValue().getPassword());
        assertNull(edited.getValue().getSalt());
    }

    @Test
    public void provisioningRequiresAnInitialPasswordAndUnusedLoginIdentifiers() {
        User account = new User();
        account.setLoginName("fixture-login");
        Set<String> roles = Collections.singleton("teacher-role");
        assertThatThrownBy(() -> service.saveUser(account, roles)).isInstanceOf(InvalidAccountException.class);
        verifyNoInteractions(mapper);
        account.setPassword("initial");
        when(mapper.lockIdentifierConflicts(Collections.singleton("fixture-login"), null))
                .thenReturn(Collections.singletonList("existing-account"));
        assertThatThrownBy(() -> service.saveUser(account, roles)).isInstanceOf(InvalidAccountException.class);
        verify(mapper, never()).insert(any(User.class));
    }

    @Test
    public void credentialMaterialIsNeverSerialized() throws Exception {
        ObjectMapper json = new ObjectMapper();
        User user = json.readValue("{\"password\":\"credential\",\"salt\":\"secret\",\"nickName\":\"name\"}", User.class);
        assertEquals("credential", user.getPassword());
        JsonNode output = json.readTree(json.writeValueAsString(user));
        assertEquals("name", output.get("nickName").asText());
        assertFalse(output.has("password"));
        assertFalse(output.has("salt"));
    }

    @Test
    public void mapperUpdatesOnlySubmittedProfileFieldsAndChecksCredentialVersion() throws Exception {
        UnpooledDataSource db = new UnpooledDataSource("org.h2.Driver", "jdbc:h2:mem:accountMapper;MODE=MySQL", "sa", "");
        Configuration config = new Configuration(new Environment("test", new JdbcTransactionFactory(), db));
        String resource = "mapper/UserMapper.xml";
        try (InputStream stream = getClass().getClassLoader().getResourceAsStream(resource)) {
            new XMLMapperBuilder(stream, config, resource, config.getSqlFragments()).parse();
        }
        try (SqlSession session = new SqlSessionFactoryBuilder().build(config).openSession();
             Statement sql = session.getConnection().createStatement()) {
            sql.execute("create table sys_user(id varchar primary key, login_name varchar, nick_name varchar,"
                    + " password varchar, salt varchar, email varchar, tel varchar, icon varchar, remarks varchar,"
                    + " locked boolean, del_flag boolean, is_admin boolean, update_by varchar, update_date timestamp)");
            sql.execute("insert into sys_user(id,login_name,nick_name,password,salt,email,locked,del_flag,is_admin)"
                    + " values ('current','login','before','old-hash','old-salt','mail',false,false,true)");
            UserMapper accounts = session.getMapper(UserMapper.class);
            User partial = new User();
            partial.setId("current");
            partial.setNickName("after");
            partial.setAdminUser(false);
            partial.setLocked(true);
            partial.setPassword("ignored");
            assertEquals(1, accounts.updateProfile(partial));
            assertEquals(0, accounts.changePassword("current", "stale", "old-salt", "no", "change"));
            assertEquals(1, accounts.changePassword("current", "old-hash", "old-salt", "new-hash", "new-salt"));
            assertEquals(0, accounts.changePassword("current", "old-hash", "old-salt", "no", "change"));
            assertEquals(Collections.singletonList("current"),
                    accounts.lockIdentifierConflicts(Collections.singleton("mail"), null));
            assertTrue(accounts.lockIdentifierConflicts(Collections.singleton("mail"), "current").isEmpty());
            assertTrue(accounts.lockDeletableUsers(Collections.singleton("current")).isEmpty());
            assertEquals(0, accounts.deleteUsers(Collections.singleton("current"), "staff"));
            try (ResultSet row = sql.executeQuery("select * from sys_user where id='current'")) {
                assertTrue(row.next());
                assertEquals("after", row.getString("nick_name"));
                assertEquals("mail", row.getString("email"));
                assertEquals("new-hash", row.getString("password"));
                assertTrue(row.getBoolean("is_admin"));
                assertFalse(row.getBoolean("locked"));
                assertFalse(row.getBoolean("del_flag"));
            }
        }
    }
}
