package com.nsapi.niceschoolapi;

import com.nsapi.niceschoolapi.common.config.RequestOriginFilter;
import org.junit.Test;
import org.springframework.mock.web.*;
import static org.junit.Assert.*;

public class RequestOriginTest {
    private boolean reachesHandler(String method, String origin, String referer, boolean ajax) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, "/");
        if (origin != null) request.addHeader("Origin", origin);
        if (referer != null) request.addHeader("Referer", referer);
        if (ajax) request.addHeader("X-Requested-With", "XMLHttpRequest");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain next = new MockFilterChain();
        new RequestOriginFilter().doFilter(request, response, next);
        if (next.getRequest() == null) assertEquals(403, response.getStatus());
        return next.getRequest() != null;
    }

    @Test public void acceptsSameOriginFormsAndNonBrowserAjax() throws Exception {
        assertTrue(reachesHandler("POST", "http://localhost", null, false));
        assertTrue(reachesHandler("POST", null, "http://localhost/form", false));
        assertTrue(reachesHandler("POST", null, null, true));
        assertTrue(reachesHandler("GET", null, null, false));
    }

    @Test public void rejectsCrossOriginOrUnattributedWrites() throws Exception {
        assertFalse(reachesHandler("POST", "http://remote.example", null, true));
        assertFalse(reachesHandler("POST", "http://localhost:90", null, false));
        assertFalse(reachesHandler("POST", "null", null, false));
        assertFalse(reachesHandler("POST", null, null, false));
    }
}
