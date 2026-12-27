package com.nsapi.niceschoolapi;

import com.google.code.kaptcha.impl.DefaultKaptcha;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.common.util.Encodes;
import com.nsapi.niceschoolapi.entity.Role;
import com.nsapi.niceschoolapi.entity.User;
import com.nsapi.niceschoolapi.service.UserService;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.test.web.servlet.MockMvc;
import jakarta.servlet.http.Cookie;
import java.net.HttpCookie;
import org.springframework.mock.web.MockHttpServletResponse;
import java.util.Collections;
import static org.mockito.Mockito.*;
import static org.junit.Assert.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@RunWith(SpringRunner.class)
@SpringBootTest(classes = NiceschoolapiApplication.class)
@ActiveProfiles("test")
@AutoConfigureMockMvc
public class LoginFlowTest {
    @Autowired private MockMvc web;
    @MockitoBean private UserService users;
    @MockitoSpyBean(name = "captchaProducer") private DefaultKaptcha captcha;

    private Cookie sessionCookie(MockHttpServletResponse response) {
        for (String header : response.getHeaders("Set-Cookie")) {
            HttpCookie cookie = HttpCookie.parse(header).get(0);
            if ("JSESSIONID".equals(cookie.getName()) && !cookie.hasExpired()) {
                return new Cookie(cookie.getName(), cookie.getValue());
            }
        }
        return null;
    }

    @Test
    public void administratorAndPortalEntryKeepTheirOwnLoginMode() throws Exception {
        var entry = web.perform(get("/admin")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/toLogin")).andReturn().getResponse();
        Cookie session = sessionCookie(entry);
        assertNotNull(session);
        web.perform(get("/toLogin").cookie(session)).andExpect(forwardedUrl("/static/ui/index.html"));
        web.perform(get("/home").cookie(session)).andExpect(forwardedUrl("/static/ui/index.html"));
        web.perform(get("/toLogin").cookie(session)).andExpect(redirectedUrl("/home"));
    }

    @Test
    public void onlySuccessfulLegacyAuthenticationTriggersAnUpgrade() throws Exception {
        User account = new User();
        account.setId("legacy-id");
        account.setLoginName("legacy");
        account.setSalt("0102030405060708");
        account.setPassword("b4856f071672ca53e2c37c0564d351d1f866f700");
        when(users.findUserByLoginName("legacy")).thenReturn(account);
        when(users.upgradeLegacyPassword(eq("legacy-id"), eq(account.getPassword()), eq(account.getSalt()),
                any(char[].class))).thenReturn(true);
        doReturn("abcd").when(captcha).createText();

        for (String supplied : new String[]{"incorrect", "fixture-旧"}) {
            Cookie session = sessionCookie(web.perform(get("/getCaptcha")).andReturn().getResponse());
            boolean valid = supplied.equals("fixture-旧");
            web.perform(post("/admin/login").cookie(session).header("Origin", "http://localhost")
                    .param("username", "legacy").param("password", supplied).param("code", "abcd"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.success").value(valid));
            verify(users, times(valid ? 1 : 0)).upgradeLegacyPassword(eq("legacy-id"),
                    eq(account.getPassword()), eq(account.getSalt()), any(char[].class));
        }
    }

    @Test
    public void sessionUsesCurrentRolesAndEndsOnLogout() throws Exception {
        User account = new User();
        account.setId("fixture-id");
        account.setLoginName("fixture-login");
        account.setPassword("fixture-password");
        Encodes.entryptPassword(account);
        Role role = new Role();
        role.setName(SchoolRoles.ADMIN);
        account.setRoleLists(Collections.singleton(role));
        when(users.findUserByLoginName("fixture-login")).thenReturn(account);
        when(users.findUserById("fixture-id")).thenReturn(account);
        doReturn("abcd").when(captcha).createText();

        Cookie session = sessionCookie(web.perform(get("/getCaptcha")).andReturn().getResponse());
        assertNotNull(session);
        MockHttpServletResponse login = web.perform(post("/admin/login").cookie(session)
                .header("Origin", "http://localhost").param("username", "fixture-login")
                .param("password", "fixture-password").param("code", "abcd"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true)).andReturn().getResponse();
        Cookie authenticated = sessionCookie(login);
        assertNotNull("Login must issue a new session cookie", authenticated);
        org.junit.Assert.assertNotEquals(session.getValue(), authenticated.getValue());
        web.perform(get("/admin/system/user/changePassword").cookie(authenticated))
                .andExpect(status().isOk()).andExpect(forwardedUrl("/static/ui/index.html"));
        web.perform(get("/selCou").cookie(authenticated)).andExpect(status().isOk());
        account.setRoleLists(Collections.emptySet());
        web.perform(get("/selCou").cookie(authenticated)).andExpect(status().isForbidden());
        web.perform(post("/systemLogout").cookie(authenticated).header("Origin", "http://localhost"))
                .andExpect(status().is3xxRedirection());
        web.perform(get("/admin/system/user/changePassword").cookie(authenticated))
                .andExpect(status().is3xxRedirection());
    }
}
