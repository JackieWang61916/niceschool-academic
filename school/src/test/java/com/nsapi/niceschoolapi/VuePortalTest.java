package com.nsapi.niceschoolapi;

import com.google.code.kaptcha.impl.DefaultKaptcha;
import com.nsapi.niceschoolapi.common.util.PasswordStorage;
import jakarta.servlet.http.Cookie;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.test.web.servlet.MockMvc;

import java.net.HttpCookie;

import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@RunWith(SpringRunner.class)
@ActiveProfiles("test")
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:vue-test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.sql.init.schema-locations=classpath:business-access-fixture.sql,classpath:portal-fixture.sql"
})
@AutoConfigureMockMvc
public class VuePortalTest {
    @Autowired private MockMvc web;
    @Autowired private JdbcTemplate db;
    @MockitoSpyBean(name = "captchaProducer") private DefaultKaptcha captcha;

    @Before
    public void provision() {
        if (db.queryForObject("select count(*) from sys_user", Integer.class) > 0) return;
        account("manager", "admins");
        account("T001", "teachers");
        account("S001", "students");
    }

    private void account(String login, String role) {
        var credential = PasswordStorage.hash("fixture-only".toCharArray());
        db.update("insert into sys_user(id,login_name,nick_name,password,salt,locked,is_admin) values(?,?,?,?,?,false,true)",
                login, login, "Demo", credential.digest(), credential.salt());
        db.update("insert into sys_user_role values(?,?)", login, role);
    }

    private Cookie session(MockHttpServletResponse response) {
        return response.getHeaders("Set-Cookie").stream().map(h -> HttpCookie.parse(h).get(0))
                .filter(c -> "JSESSIONID".equals(c.getName()) && !c.hasExpired())
                .map(c -> new Cookie(c.getName(), c.getValue())).findFirst().orElseThrow();
    }

    private Cookie login(String name) throws Exception {
        doReturn("demo").when(captcha).createText();
        Cookie before = session(web.perform(get("/getCaptcha")).andReturn().getResponse());
        return session(web.perform(post("/admin/login").cookie(before).header("Origin", "http://localhost")
                        .param("username", name).param("password", "fixture-only").param("code", "demo"))
                .andExpect(jsonPath("$.success").value(true)).andReturn().getResponse());
    }

    @Test
    public void bootstrapOnlyReturnsProfileAndEffectiveNavigation() throws Exception {
        web.perform(get("/api/session")).andExpect(status().is3xxRedirection());
        var student = login("S001");
        web.perform(get("/api/session").cookie(student)).andExpect(status().isOk())
                .andExpect(jsonPath("$.account.loginName").value("S001"))
                .andExpect(jsonPath("$.account.roles[0].name").value("学生"))
                .andExpect(jsonPath("$.menus[0].href").value("/selectGrade"))
                .andExpect(jsonPath("$.permissions").isEmpty())
                .andExpect(jsonPath("$..password").doesNotExist()).andExpect(jsonPath("$..salt").doesNotExist());
        web.perform(get("/api/accounts/edit?id=manager").cookie(student)).andExpect(status().isForbidden());
        web.perform(get("/api/roles/new").cookie(student)).andExpect(status().isForbidden());
        web.perform(get("/api/people/teacher?id=20").cookie(student)).andExpect(status().isForbidden());
        web.perform(get("/api/grades/options").cookie(student)).andExpect(status().isForbidden());
    }

    @Test
    public void enrollmentAndSummaryFollowSessionEvenWithForgedRequestIds() throws Exception {
        var student = login("S001");
        web.perform(get("/api/courses/selected?stuid=S002").cookie(student))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0]").value(30));
        web.perform(get("/api/grades/summary?stuid=S002").cookie(student))
                .andExpect(jsonPath("$.student[0].stuid").value("S001")).andExpect(jsonPath("$.credits").value(2));
        web.perform(get("/api/grades/detail?stuid=S002").cookie(student)).andExpect(status().isForbidden());
        web.perform(get("/selGrade?stime=1&stuid=S002").cookie(student))
                .andExpect(jsonPath("$.data[0].sumexam").value(80));
    }

    @Test
    public void teacherOptionsAndEditsAreLimitedToOwnTeaching() throws Exception {
        var teacher = login("T001");
        web.perform(get("/api/grades/options?teacherLogin=T002").cookie(teacher))
                .andExpect(jsonPath("$.courses[*].cid", contains(30, 31)))
                .andExpect(jsonPath("$.grades[0].gid").value(1));
        web.perform(get("/tchSelStuExam?page=1&limit=10&cid=30&stime=1").cookie(teacher))
                .andExpect(jsonPath("$.count").value(1)).andExpect(jsonPath("$.data[0].stuid").value("S001"))
                .andExpect(jsonPath("$.data[0].seid").value(60));
        web.perform(get("/selScs?classid=2&cid=30").cookie(teacher)).andExpect(jsonPath("$.count").value(0));
        web.perform(get("/api/grades/detail?stuid=S002&stime=1").cookie(teacher)).andExpect(jsonPath("$").isEmpty());
        web.perform(get("/api/grades/detail?stuid=S001&stime=1").cookie(teacher)).andExpect(jsonPath("$[0].seid").value(60));
        web.perform(post("/saveupdate").cookie(teacher).header("Origin", "http://localhost").param("seid", "61")
                .param("scid", "51").param("normalexam", "88").param("testexam", "92")
                .param("sumexam", "90").param("stime", "1")).andExpect(status().isForbidden());
    }

    @Test
    public void adminEditorsEnforceAddAndEditIndependently() throws Exception {
        var admin = login("manager");
        web.perform(get("/api/session").cookie(admin))
                .andExpect(jsonPath("$.permissions", hasItems("sys:user:list", "sys:user:edit")))
                .andExpect(jsonPath("$.menus.length()").value(2));
        web.perform(get("/api/accounts/new").cookie(admin)).andExpect(status().isForbidden());
        web.perform(get("/api/accounts/edit?id=T001").cookie(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.account.roles[0].name").value("教师"))
                .andExpect(jsonPath("$..password").doesNotExist()).andExpect(jsonPath("$..salt").doesNotExist());
        web.perform(get("/api/roles/edit?id=admins").cookie(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.builtIn").value(true)).andExpect(jsonPath("$.menuIds", hasItem("edit")));
        web.perform(get("/api/people/student?id=10").cookie(admin)).andExpect(jsonPath("$.stuid").value("S001"));
        web.perform(get("/api/people/student?id=404").cookie(admin)).andExpect(status().isNotFound());
        web.perform(get("/api/people/politics").cookie(admin)).andExpect(jsonPath("$[0].pname").value("群众"));
        web.perform(get("/selAllExam?page=1&limit=10").cookie(admin)).andExpect(jsonPath("$.count").value(2));
        web.perform(get("/api/grades/summary").cookie(admin)).andExpect(status().isForbidden());
    }
}
