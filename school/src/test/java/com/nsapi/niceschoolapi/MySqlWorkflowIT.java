package com.nsapi.niceschoolapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.code.kaptcha.impl.DefaultKaptcha;
import com.nsapi.niceschoolapi.common.util.PasswordStorage;
import jakarta.servlet.http.Cookie;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.net.HttpCookie;
import java.util.UUID;
import java.util.Map;
import java.util.List;

import static org.junit.Assert.*;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Opt-in test on a disposable local MySQL database with school.sql installed. No production logins. */
@RunWith(SpringRunner.class)
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:${MYSQL_IT_PORT:3306}/niceschool_academic_it?characterEncoding=UTF-8&serverTimezone=Asia/Shanghai",
        "school.bootstrap-admin=false", "school.seat-recovery=false"
})
@Transactional
@AutoConfigureMockMvc
public class MySqlWorkflowIT {
    @Autowired private MockMvc web;
    @Autowired private JdbcTemplate db;
    @Autowired private ObjectMapper json;
    @MockitoSpyBean(name = "captchaProducer") private DefaultKaptcha captcha;
    private final String password = UUID.randomUUID().toString();
    private Cookie admin;

    @Before
    public void createFixture() throws Exception {
        assertEquals("niceschool_academic_it", db.queryForObject("select database()", String.class));
        assertEquals(0, count("sys_user"));
        var stored = PasswordStorage.hash(password.toCharArray());
        db.update("insert into sys_user(id,login_name,nick_name,password,salt,locked,is_admin)"
                + " values ('fixture','it-admin','测试管理员',?,?,0,1)", stored.digest(), stored.salt());
        db.update("insert into sys_user_role values ('fixture','admin')");
        admin = login("it-admin");
    }

    private int count(String table) {
        return db.queryForObject("select count(*) from " + table, Integer.class);
    }

    private Cookie cookie(MockHttpServletResponse response) {
        return response.getHeaders("Set-Cookie").stream().map(h -> HttpCookie.parse(h).get(0))
                .filter(c -> "JSESSIONID".equals(c.getName()) && !c.hasExpired())
                .map(c -> new Cookie(c.getName(), c.getValue())).findFirst().orElseThrow();
    }

    private Cookie login(String username) throws Exception {
        doReturn("test").when(captcha).createText();
        Cookie before = cookie(web.perform(get("/getCaptcha")).andReturn().getResponse());
        return cookie(web.perform(post("/admin/login").cookie(before).header("Origin", "http://localhost")
                        .param("username", username).param("password", password).param("code", "test"))
                .andExpect(jsonPath("$.success").value(true)).andReturn().getResponse());
    }

    private MockHttpServletRequestBuilder form(Cookie user, String url, String... pairs) {
        var builder = post(url).cookie(user).header("Origin", "http://localhost");
        for (int i = 0; i < pairs.length; i += 2) builder.param(pairs[i], pairs[i + 1]);
        return builder;
    }

    private MockHttpServletRequestBuilder body(Cookie actor, String url, Object data) throws Exception {
        return form(actor,url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(data));
    }

    private JsonNode read(MockHttpServletRequestBuilder builder) throws Exception {
        var result = web.perform(builder).andExpect(status().isOk()).andReturn().getResponse();
        return json.readTree(result.getContentAsByteArray());
    }

    private void written(Cookie user, String url, String expected, String... pairs) throws Exception {
        web.perform(form(user, url, pairs)).andExpect(status().isOk()).andExpect(content().string(expected));
    }

    private String firstId(String table, String key) {
        return db.queryForObject("select min(" + key + ") from " + table, String.class);
    }

    @Test
    public void organizationToEnrollmentToGrades() throws Exception {
        written(admin, "/schoolmanage/addonedpm", "true", "dname", "测试学院");
        String did = firstId("department", "did");
        written(admin, "/schoolmanage/addonemajor", "true", "mname", "测试专业", "did", did);
        String mid = firstId("major", "mid");
        written(admin, "/schoolmanage/addonegrade", "true", "gname", "2026级", "mid", mid);
        String gid = firstId("grade", "gid");
        written(admin, "/schoolmanage/addoneclass", "true", "classname", "测试班", "gid", gid);
        String classId = firstId("classinfo", "classid");
        assertEquals(did, read(get("/schoolmanage/findallclass").cookie(admin)).at("/data/0/did").asText());

        assertTrue(read(form(admin, "/addTeacher", "tname", "测试教师", "tgender", "女", "pid", "1",
                "tnation", "汉族", "tcardid", "test-teacher-card", "tphone", "00000000001",
                "taddress", "示例地址", "birthday", "1990-01-01", "tertime", "2020-09-01",
                "initialPassword", password)).path("success").asBoolean());
        assertTrue(read(form(admin, "/addStudent", "sname", "测试学生", "sgender", "男", "pid", "1",
                "snation", "汉族", "scardid", "test-student-card", "sphone", "00000000002",
                "saddress", "示例地址", "birthday", "2006-01-01", "tertime", "2026-09-01",
                "initialPassword", password, "classid", classId)).path("success").asBoolean());
        String tid = firstId("teacher", "tid");
        String teacherLogin = firstId("teacher", "tchid");
        String studentLogin = firstId("student", "stuid");
        var teacher = login(teacherLogin);
        var student = login(studentLogin);
        assertEquals("学生", read(get("/api/session").cookie(student)).at("/account/roles/0/name").asText());
        assertEquals("教师", read(get("/api/session").cookie(teacher)).at("/account/roles/0/name").asText());
        assertEquals(studentLogin, read(get("/selStudent").cookie(admin).param("did", did)).at("/data/0/stuid").asText());

        written(admin, "/addcou", "添加成功", "cname", "数据库基础", "ccredit", "2.5", "cperiod", "32", "cstate", "0",
                "studytype", "选修", "cmaxcount", "10", "ctid", "1", "did", did);
        String cid = firstId("course", "cid");
        web.perform(get("/api/academic/programs").cookie(student)).andExpect(status().isForbidden());
        web.perform(get("/api/academic/requests").cookie(student).param("mode","registrar")).andExpect(status().isForbidden());
        assertTrue(read(get("/api/academic/requests").cookie(student).param("mode","student")).has("rows"));
        web.perform(body(student,"/api/academic/requests/reviewers",
                Map.of("department",did,"teacher",tid,"responsibility","FACULTY","enabled",true))).andExpect(status().isForbidden());
        web.perform(get("/api/academic/insights").cookie(student).param("role","admin")).andExpect(status().isForbidden());
        web.perform(get("/api/academic/degree").cookie(teacher)).andExpect(status().isForbidden());
        web.perform(body(student,"/api/academic/assistant",Map.of("role","admin","question","今天的待办")))
                .andExpect(status().isForbidden());
        web.perform(get("/api/academic/assistant/policies").cookie(student)).andExpect(status().isForbidden());
        var program = Map.of("gid",gid,"title","专业教学计划","minimum",2.5,"limit",32,"passMark",60,
                "modules",List.of(Map.of("name","核心","minimum",2.5)),
                "units",List.of(Map.of("cid",cid,"module","核心","required",true,"semester",1)));
        int curriculum=read(body(admin,"/api/academic/programs",program)).get("id").asInt();
        var decision=Map.of("id",curriculum,"approve",true);
        web.perform(body(teacher,"/api/academic/programs/review",decision)).andExpect(status().isForbidden());
        assertTrue(read(body(admin,"/api/academic/programs/review",decision)).get("success").asBoolean());
        assertFalse(read(get("/api/academic/progress").cookie(student)).get("eligible").asBoolean());
        String[] slot = {"cid", cid, "tid", tid, "gid", gid, "classid", classId, "wid", "1", "schid", "1"};
        written(admin, "/tchcoursemanage/addonetchcourse", "true", slot);
        written(admin, "/tchcoursemanage/addonetchcourse", "false", slot);
        String tcid=firstId("tch_course","tcid");
        assertTrue(read(form(admin, "/api/planner/room", "name","教一 203","enabled","true")).get("success").asBoolean());
        assertTrue(read(form(admin, "/api/planner/move").contentType(MediaType.APPLICATION_JSON)
                .content("{\"tcid\":" + tcid + ",\"sourceWid\":1,\"sourceSchid\":1,\"wid\":3,\"schid\":2,\"room\":\"教一 203\"}"))
                .get("success").asBoolean());
        assertEquals(3, read(get("/api/planner/occupied").param("tid",tid).cookie(admin)).at("/0/wid").intValue());
        web.perform(form(admin, "/api/planner/room","name","教一 203","enabled","false")).andExpect(status().isConflict());
        written(admin, "/schoolmanage/addoneclass", "true", "classname", "第二班", "gid", gid);
        String otherClass = db.queryForObject("select max(classid) from classinfo",String.class);
        String batch = "{\"sections\":[" + tcid + "],\"classid\":" + otherClass + ",\"shift\":1}";
        assertTrue(read(form(admin, "/api/planner/copy").contentType(MediaType.APPLICATION_JSON)
                .content(batch)).get("success").asBoolean());
        assertEquals(4,read(get("/api/schedule").cookie(admin).param("classid",otherClass)).at("/0/wid").asInt());
        web.perform(form(admin, "/api/planner/move").contentType(MediaType.APPLICATION_JSON)
                .content("{\"tcid\":" + tcid + ",\"sourceWid\":3,\"sourceSchid\":2,\"wid\":4,\"schid\":2,\"room\":\"教一 203\"}"))
                .andExpect(status().isConflict());
        assertEquals(3,read(get("/api/schedule").cookie(admin).param("classid",classId)).at("/0/wid").asInt());
        assertEquals(1, read(get("/course/selectCourse").cookie(student).param("cname", "数据库")).path("count").asInt());
        written(student, "/course/selcourse", "已选择", "cid", cid);
        assertEquals(0, read(get("/course/selectCourse").param("available","true").cookie(student)).path("count").asInt());
        var inbox = read(get("/api/notifications").cookie(student));
        assertEquals(1,inbox.get("unread").asInt());
        String notice = inbox.at("/data/0/id").asText();
        web.perform(form(teacher,"/api/notifications/read","id",notice)).andExpect(status().isConflict());
        assertTrue(read(form(student,"/api/notifications/read","id",notice)).get("success").asBoolean());
        assertEquals(0,read(get("/api/notifications/count").cookie(student)).asInt());
        assertEquals("数据库基础",read(get("/api/lookup").cookie(admin).param("q","数据库")).at("/0/name").asText());
        assertEquals("数据库基础", read(get("/api/lookup").cookie(admin).param("q",cid)).findValuesAsText("name")
                .stream().filter("数据库基础"::equals).findFirst().orElseThrow());
        assertEquals("成功",read(get("/api/audit").cookie(admin).param("keyword","选课")).at("/data/0/outcome").asText());
        web.perform(get("/api/lookup").cookie(student).param("q","学生")).andExpect(status().isForbidden());
        web.perform(get("/api/audit").cookie(teacher)).andExpect(status().isForbidden());
        assertEquals(cid, read(get("/api/courses/selected").cookie(student)).get(0).asText());
        written(student, "/dropcou", "退课成功", "cid", cid);
        written(student, "/course/selcourse", "已选择", "cid", cid);
        String scid = firstId("stu_course", "scid");
        assertEquals(1,read(get("/api/workspace").param("role","学生").cookie(student)).get("slots").size());
        assertEquals(1,read(get("/api/workspace").param("role","教师").cookie(teacher)).at("/progress/0/total").asInt());
        assertEquals(1,read(get("/api/workspace").param("role","管理员").cookie(admin)).at("/stats/courses").asInt());
        web.perform(get("/api/workspace").param("role","管理员").cookie(student)).andExpect(status().isForbidden());
        web.perform(get("/api/schedule").param("tid",tid).cookie(teacher)).andExpect(status().isForbidden());
        assertEquals(scid, read(get("/selSc").cookie(admin).param("did", did)).at("/data/0/scid").asText());
        assertEquals(scid, read(get("/selScs").cookie(teacher).param("classid", classId).param("cid", cid)).at("/data/0/scid").asText());
        written(admin, "/appraise/addoneev", "true", "elcontent", "备课是否充分？");
        assertFalse(read(get("/appraise/findalltch").cookie(student)).at("/data/0/rated").booleanValue());
        written(student, "/appraise/addoneappraise", "true", "tchid", teacherLogin, "erexam", "8");
        written(student, "/appraise/addoneappraise", "false", "tchid", teacherLogin, "erexam", "8");
        assertTrue(read(get("/appraise/findalltch").cookie(student)).at("/data/0/rated").asBoolean());
        String draftRow = "{\"scid\":"+scid+",\"tcid\":"+tcid+",\"normal\":\"82.25\",\"exam\":\"91\",\"weight\":30,\"revision\":0}";
        String draftBatch = "{\"stime\":2,\"termId\":1,\"rows\":["+draftRow+"]}";
        assertEquals("draft",read(form(teacher,"/api/grades/drafts").contentType(MediaType.APPLICATION_JSON)
                .content(draftBatch)).at("/0/status").asText());
        written(student,"/dropcou","教师已录入成绩草稿，请联系教师核对后再退选","cid",cid,"scid",scid);
        assertEquals(1, read(get("/api/workspace").param("role","教师").cookie(teacher)).at("/drafts/0/total").asInt());
        assertEquals("82.25",read(get("/selScs").cookie(teacher).param("stime","2")).at("/data/0/normalText").asText());
        assertEquals("failed",read(form(teacher,"/api/grades/drafts").contentType(MediaType.APPLICATION_JSON)
                .content(draftBatch)).at("/0/status").asText());
        web.perform(form(student,"/api/grades/batch").contentType(MediaType.APPLICATION_JSON).content(draftBatch))
                .andExpect(status().isForbidden());
        written(teacher, "/selmessage", "添加成功", "scid", scid, "stime", "8",
                "normalexam", "80", "testexam", "90", "sumexam", "87");
        String seid = firstId("stu_exam", "seid");
        written(teacher, "/saveupdate", "修改成功", "scid", scid, "seid", seid, "stime", "8",
                "normalexam", "90", "testexam", "90", "sumexam", "90");
        assertTrue(read(get("/selGrade?stime=8").cookie(student)).get("data").isEmpty());
        assertTrue(read(get("/api/workspace").cookie(student).param("role","学生")).get("recent").isEmpty());
        assertEquals(0,read(get("/api/grades/summary").cookie(student)).path("credits").asInt());
        int id = Integer.parseInt(seid);
        assertEquals(2, read(get("/api/grades/queue").cookie(admin)).at("/data/0/gradeVersion").asInt());
        var publish = Map.of("approve",true,"rows",List.of(Map.of("seid",id,"version",2)));
        web.perform(body(teacher,"/api/grades/review",publish)).andExpect(status().isForbidden());
        assertTrue(read(body(admin,"/api/grades/review",publish)).path("success").asBoolean());
        web.perform(body(admin,"/api/grades/review",publish)).andExpect(status().isConflict());
        assertEquals("PUBLISHED",db.queryForObject("select publication from stu_exam where seid=?",String.class,id));
        assertEquals(90, read(get("/selGrade?stime=8").cookie(student)).at("/data/0/sumexam").intValue());
        assertEquals(2.5,read(get("/api/grades/summary").cookie(student)).path("credits").asDouble(),0.0);
        assertTrue(read(get("/api/academic/progress").cookie(student)).get("eligible").asBoolean());
        written(teacher,"/saveupdate","已发布成绩须提交更正申请","seid",seid,"stime","8","normalexam","40","testexam","40","sumexam","40");
        var correction = Map.of("seid",id,"version",3,"stime",8,"normal","90","exam","100","weight",40,"reason","更正录入错误");
        assertTrue(read(body(teacher,"/api/grades/revise",correction)).path("success").asBoolean());
        assertEquals(90, read(get("/selGrade?stime=8").cookie(student)).at("/data/0/sumexam").intValue());
        assertEquals(96,read(get("/api/grades/queue?kind=correction").cookie(admin)).at("/data/0/newTotal").asInt());
        assertTrue(read(body(admin,"/api/grades/review",Map.of("approve",true,
                "rows",List.of(Map.of("seid",id,"version",4))))).get("success").asBoolean());
        assertEquals(96,read(get("/selGrade?stime=8").cookie(student)).at("/data/0/sumexam").asInt());
        assertEquals(2.5,read(get("/api/grades/summary").cookie(student)).path("credits").asDouble(),0.0);
        assertEquals(1, read(get("/selAllExam?stime=8").cookie(admin)).get("count").asInt());
        String revised = draftRow.replace("\"revision\":0", "\"revision\":1");
        var results = read(form(teacher,"/api/grades/batch").contentType(MediaType.APPLICATION_JSON).content(
                "{\"stime\":2,\"termId\":1,\"rows\":["+revised.replace("82.25","101")+","+revised+","+revised+"]}"));
        assertEquals("failed",results.at("/0/status").asText());
        assertEquals("submitted",results.at("/1/status").asText());
        assertEquals("duplicate",results.at("/2/status").asText());
        assertEquals("88.38",db.queryForObject("select sumexam from stu_exam where stime=2",String.class));
        assertEquals(0,count("grade_draft"));
        assertEquals(5,read(get("/api/grades/history").cookie(teacher).param("seid",seid)).size());
        assertEquals(0, read(get("/seld").cookie(student)).get("count").asInt());
        assertEquals(1, read(get("/api/enrollments/teacher-impact").cookie(admin).param("tid",tid)).get("students").asInt());
        assertEquals(1, read(get("/api/enrollments/impact").cookie(admin).param("stuid",studentLogin)).get("termId").asInt());
        verifyTermSwitch(teacher, student, teacherLogin, slot, cid, draftBatch);
        web.perform(form(admin,"/delStudent","stuid",studentLogin,"drreason","测试","expectedTerm","1")).andExpect(status().isConflict());
        assertEquals("操作成功", read(form(admin, "/delStudent", "stuid", studentLogin, "drreason", "测试")).get("msg").asText());
        assertEquals(1, read(get("/selDropout").cookie(admin)).path("count").intValue());
        assertEquals(96,db.queryForObject("select sumexam from stu_exam where stime=8 and is_del=0",Integer.class).intValue());
    }

    private void verifyTermSwitch(Cookie teacher, Cookie student, String login, String[] slot, String cid, String stale)
            throws Exception {
        String save = "/api/terms/save";
        var inactive = Map.of("name","下一学期","start","2001-01-01","end","2099-12-31",
                "enrollment",false,"grading",false,"survey",false);
        web.perform(body(teacher,save,inactive)).andExpect(status().isForbidden());
        assertTrue(read(body(admin,save,inactive)).get("success").asBoolean());
        int term = read(get("/api/terms").cookie(admin)).at("/1/id").asInt();
        assertTrue(term>1);
        var activate = Map.of("id",term,"revision",1,"currentId",1,"currentRevision",1);
        assertTrue(read(body(admin,"/api/terms/activate",activate)).get("success").asBoolean());
        assertEquals(term,read(get("/api/terms/current").cookie(student)).get("id").asInt());
        assertEquals(0,db.queryForObject("select cselcount from course",Integer.class).intValue());
        assertTrue(read(get("/api/courses/selected").cookie(student)).isEmpty());
        assertEquals(96, read(get("/selGrade?stime=8").cookie(student)).at("/data/0/sumexam").asInt());
        assertEquals(0, read(get("/tchSelStuExam").cookie(teacher)).get("count").asInt());
        assertEquals(2, read(get("/tchSelStuExam?termId=1").cookie(teacher)).get("count").asInt());
        written(admin,"/tchcoursemanage/addonetchcourse","true",slot);
        written(student,"/course/selcourse","当前学期未开放选退课","cid",cid);
        assertEquals("failed",read(form(teacher,"/api/grades/drafts").contentType(MediaType.APPLICATION_JSON)
                .content(stale)).at("/0/status").asText());
        var enabled = Map.of("id",term,"revision",2,"name","下一学期","start","2001-01-01","end","2099-12-31",
                "enrollment",true,"grading",true,"survey",true);
        assertTrue(read(body(admin,save,enabled)).get("success").asBoolean());
        web.perform(body(admin,save,enabled)).andExpect(status().isConflict());
        written(student,"/course/selcourse","已选择","cid",cid);
        written(student,"/appraise/addoneappraise","false","tchid",login,"erexam","10","termId","1");
        written(student,"/dropcou","原选课记录已变化，请刷新","cid",cid,"scid","0");
        written(student,"/appraise/addoneappraise","true","tchid",login,"erexam","10");
        written(student,"/appraise/addoneappraise","false","tchid",login,"erexam","10");
        assertEquals(2,count("evaluate_record"));
        assertEquals(2,count("tch_exam"));
        assertEquals(1,read(get("/selTchExam").param("termId",String.valueOf(term)).cookie(teacher)).get("count").asInt());
    }

    @Test
    public void publishAndAdminister() throws Exception {
        var info = read(get("/api/session").cookie(admin));
        assertEquals("管理员", info.at("/account/roles/0/name").asText());
        assertTrue(info.get("menus").size() > 5);
        written(admin, "/news/addingnews", "true", "ntitle", "校历", "ncontent", "测试", "nauthor", "教务处");
        assertEquals("校历", read(get("/newslist")).at("/data/0/ntitle").asText());
        written(admin, "/news/deletenews", "true", "nid", firstId("newsinfo", "nid"));
        web.perform(form(admin, "/admin/system/role/add").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"缺少依赖\",\"menuSet\":[{\"id\":\"user-edit\"}]}")).andExpect(status().isConflict());
        assertTrue(read(form(admin, "/admin/system/role/add").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"测试角色\",\"menuSet\":[{\"id\":\"courses\"}]}")).get("success").asBoolean());
        String role = db.queryForObject("select id from sys_role where name='测试角色'", String.class);
        assertEquals("courses", read(get("/api/roles/edit").param("id", role).cookie(admin)).at("/menuIds/0").asText());
        assertTrue(read(form(admin, "/admin/system/user/add").contentType(MediaType.APPLICATION_JSON)
                .content("{\"loginName\":\"temporary-test\",\"password\":\"" + password + "\",\"roleLists\":[{\"id\":\"" + role
                        + "\"}]}")).get("success").asBoolean());
        String id = db.queryForObject("select id from sys_user where login_name='temporary-test'", String.class);
        assertFalse(read(get("/api/accounts/edit").cookie(admin).param("id", id)).get("account").has("password"));
        assertTrue(read(form(admin, "/admin/system/user/lock", "id", id)).get("success").asBoolean());
        assertTrue(read(form(admin, "/admin/system/user/delete", "id", id)).get("success").asBoolean());
        assertTrue(read(form(admin, "/admin/system/role/delete", "id", role)).get("success").asBoolean());
        assertTrue(read(form(admin, "/admin/system/menu/add", "name", "测试菜单", "isShow", "true",
                "href", "/selCou")).get("success").asBoolean());
        var menu = db.queryForObject("select id from sys_menu where name='测试菜单'", String.class);
        assertTrue(read(form(admin, "/admin/system/menu/edit", "id", menu, "name", "已编辑", "sort", "1",
                "permission", "demo:view", "isShow", "true")).get("success").asBoolean());
        assertTrue(read(form(admin, "/admin/system/menu/delete", "id", menu)).get("success").asBoolean());
    }
}
