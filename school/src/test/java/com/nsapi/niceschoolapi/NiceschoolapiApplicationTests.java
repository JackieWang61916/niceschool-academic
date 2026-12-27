package com.nsapi.niceschoolapi;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.sql.Connection;
import static org.junit.Assert.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@RunWith(SpringRunner.class)
@SpringBootTest(classes = NiceschoolapiApplication.class)
@ActiveProfiles("test")
@AutoConfigureMockMvc
public class NiceschoolapiApplicationTests {
    @Autowired private MockMvc web;
    @Autowired private DataSource dataSource;

    @Test
    public void homeLoadsUsingAnIsolatedTestDatabase() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            assertEquals("H2", connection.getMetaData().getDatabaseProductName());
        }
        web.perform(get("/")).andExpect(status().isOk()).andExpect(forwardedUrl("/static/ui/index.html"));
    }

    @Test
    public void vueEntryAndFingerprintAssetsAreServedFromTheSameApplication() throws Exception {
        String index = web.perform(get("/static/ui/index.html"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-cache")))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        org.junit.Assert.assertTrue(index.contains("学生选课系统"));
        var refs = java.util.regex.Pattern.compile("/static/ui/assets/[A-Za-z0-9_.-]+").matcher(index);
        int count = 0;
        while (refs.find()) {
            web.perform(get(refs.group())).andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("immutable")));
            count++;
        }
        org.junit.Assert.assertTrue("Missing Vue JS or CSS", count >= 2);
    }

    @Test
    public void loginChallengeIsADecodableImage() throws Exception {
        byte[] image = web.perform(get("/getCaptcha")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        org.junit.Assert.assertNotNull(javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(image)));
    }

    @Test
    public void passwordPageRequiresSignIn() throws Exception {
        web.perform(get("/admin/system/user/changePassword"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", org.hamcrest.Matchers.endsWith("/home")));
    }
}
