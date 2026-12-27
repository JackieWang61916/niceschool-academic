package com.nsapi.niceschoolapi;

import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.common.realm.AuthRealm.ShiroUser;
import com.nsapi.niceschoolapi.controller.EvaluatelistController;
import org.apache.shiro.authz.UnauthorizedException;
import org.apache.shiro.subject.Subject;
import org.apache.shiro.util.ThreadContext;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import com.nsapi.niceschoolapi.common.exception.AuthorizationErrorHandler;


import static org.junit.Assert.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@RunWith(SpringRunner.class)
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:subjectiveEvaluation;MODE=MySQL;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
public class SubjectiveEvaluationTest {
    @Autowired private EvaluatelistController controller;
    @Autowired private JdbcTemplate db;
    private MockMvc mvc;
    private Subject actor;

    @Before
    public void prepare() {
        db.execute("drop table if exists evaluatelistinfo");
        db.execute("create table if not exists academic_term(term_id int primary key,name varchar(70),is_current int,"
                + "starts_on date,ends_on date,enrollment_open int,grading_open int,survey_open int)");
        db.update("merge into academic_term key(term_id) values(1,'Current',1,null,null,1,1,1)");
        db.execute("create table evaluatelistinfo(eid int auto_increment primary key, etitle varchar(200) not null,"
                + " term_id int default 1, econtent text not null, eauthor varchar(100) not null, etime timestamp default current_timestamp)");
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new AuthorizationErrorHandler()).build();
        actor = mock(Subject.class);
        when(actor.getPrincipal()).thenReturn(new ShiroUser("user-id", "S101", "Student", null));
        when(actor.hasRole(SchoolRoles.STUDENT)).thenReturn(true);
        ThreadContext.bind(actor);
    }

    @After public void clearSubject() { ThreadContext.unbindSubject(); }

    @Test
    public void studentPublishesUnderOwnNameAndAdminManagesByEvaluationId() throws Exception {
        mvc.perform(post("/appraise/addingevaluatelists").param("etitle", "Title")
                .param("eauthor", "Other").param("econtent", "Feedback"))
                .andExpect(status().isOk()).andExpect(content().string("true"));
        assertEquals("S101", db.queryForObject("select eauthor from evaluatelistinfo", String.class));

        when(actor.hasRole(SchoolRoles.ADMIN)).thenReturn(true);
        mvc.perform(get("/appraise/findallevaluatelists").param("page", "1").param("limit", "10"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].eid").value(1))
                .andExpect(jsonPath("$.data[0].econtent").value("Feedback"));
        mvc.perform(post("/appraise/editingevaluatelists").param("eid", "1").param("etitle", "Edited")
                .param("eauthor", "Editor").param("econtent", "Edited feedback"))
                .andExpect(content().string("true"));
        assertEquals("Edited", db.queryForObject("select etitle from evaluatelistinfo where eid=1", String.class));
        mvc.perform(post("/appraise/deleteevaluatelists").param("eid", "1")).andExpect(content().string("true"));
        assertEquals(0, db.queryForObject("select count(*) from evaluatelistinfo", Integer.class).intValue());
    }

    @Test
    public void formsUseVueRoutesAndNeverExposeOtherStudentsEvaluations() throws Exception {
        when(actor.hasRole(SchoolRoles.ADMIN)).thenReturn(true);
        mvc.perform(get("/appraise/evlistscontrol")).andExpect(forwardedUrl("/static/ui/index.html"));
        when(actor.hasRole(SchoolRoles.ADMIN)).thenReturn(false);
        doThrow(new UnauthorizedException()).when(actor).checkRole(SchoolRoles.ADMIN);
        mvc.perform(get("/appraise/findallevaluatelists")).andExpect(status().isForbidden());
    }

    @Test
    public void studentCanOpenTheSubmissionFormButCannotManageOtherEvaluations() throws Exception {
        doThrow(new UnauthorizedException()).when(actor).checkRole(SchoolRoles.ADMIN);
        mvc.perform(get("/appraise/addevlist")).andExpect(status().isOk())
                .andExpect(forwardedUrl("/static/ui/index.html"));
        mvc.perform(post("/appraise/deleteevaluatelists").param("eid", "1"))
                .andExpect(status().isForbidden());
    }
}
