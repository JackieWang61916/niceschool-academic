package com.nsapi.niceschoolapi;

import com.nsapi.niceschoolapi.common.util.Constants;
import com.nsapi.niceschoolapi.controller.LoginController;
import org.junit.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import static org.junit.Assert.*;

public class LoginSecurityTest {
    @Test
    public void failedCaptchaIsConsumedWithoutAuthenticating() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setParameter("username", "fixture");
        request.setParameter("password", "fixture");
        request.setParameter("code", "wrong");
        request.getSession().setAttribute(Constants.VALIDATE_CODE, "test");
        assertEquals(false, new LoginController().adminLogin(request).get("success"));
        assertNull(request.getSession().getAttribute(Constants.VALIDATE_CODE));
    }
}
