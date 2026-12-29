package com.nsapi.niceschoolapi.academic;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.Assert.*;

public class AdvisorIT extends AcademicFixture {
    @Autowired Advisor advisor;
    @Autowired KnowledgeIndex index;
    @Autowired ObjectMapper json;
    @Autowired ExamOffice exams;

    @Test
    public void browseGuidesAndSearchLiveDataWithoutWriting() {
        int a=publish(task(1,1,1,4,0,2),1,1,"A101");
        publish(task(2,2,1,4,0,2),2,2,"B201");
        assertEquals("已选择",enrollment.enroll("S1",1,a));
        assertEquals(2,advisor.answer("S1","student","我周一有什么课").lines().size());
        assertEquals(0,advisor.answer("S2","student","我周一有什么课").lines().size());
        assertEquals("/home/progress",advisor.answer("S1","student","我的毕业进度和学分").path());
        assertEquals("/home/enroll",advisor.answer("S1","student","推荐选什么课").path());
        assertTrue(advisor.answer("S1","student","推荐选什么课").lines().get(0).contains("课程2"));
        assertEquals("/home/requests",advisor.answer("S1","student","怎么申请缓考").path());
        assertEquals("/home/waitlist",advisor.answer("S1","student","满员了如何加入候补").path());
        assertEquals("/home/grade-entry",advisor.answer("T1","teacher","录入成绩时如何保存草稿").path());
        assertEquals("/home/solver",advisor.answer("admin","admin","自动排课无解怎么办").path());
        assertEquals("LIVE",advisor.answer("admin","admin","今天有多少待办").mode());
        assertNull(advisor.answer("S1","student","帮我查其他人的成绩").path());
        assertNull(advisor.answer("S1","student","火星天气怎么样").path());
        assertEquals(1,db.queryForObject("select count(*) from stu_course",Integer.class).intValue());
        var start=LocalDateTime.of(2090,9,15,9,0);
        var req=new ExamOffice.Arrange(1,a,"REGULAR",start,start.plusHours(1),List.of(),List.of());
        exams.publish(new ExamOffice.Publish(req,exams.preview(req)),"A");
        assertEquals(1,advisor.answer("S1","student","我的考试安排").lines().size());
    }

    @Test
    public void privateArticlesAreNeverRetrievedByOtherRoles() {
        var policy=new KnowledgeIndex.Article("实习基地报到","基地 实习 报到 校外", "教学秘书核对实习分组。","实习办","teacher");
        index.publish(policy,"registrar");
        String prompt="实习基地报到";
        assertEquals("实习办",advisor.answer("T1","teacher",prompt).sources().get(0).origin());
        assertFalse(advisor.answer("S1","student",prompt).sources().stream().anyMatch(x->x.origin().equals("实习办")));
        index.toggle(new KnowledgeIndex.Switch(((Number)index.list().get(0).get("id")).intValue(),false));
        assertFalse(index.search("teacher",prompt).stream().anyMatch(x->"实习办".equals(x.guide().origin())));
    }
}
