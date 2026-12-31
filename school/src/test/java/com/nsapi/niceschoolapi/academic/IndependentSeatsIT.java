package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.metrics.EnrollmentTiming;
import com.nsapi.niceschoolapi.service.CourseEnrollmentService;
import org.junit.*;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.junit4.SpringRunner;

import java.util.*;
import java.util.concurrent.*;

import static org.junit.Assert.*;

@RunWith(SpringRunner.class)
@SpringBootTest(properties={"school.bootstrap-admin=false","school.seat-recovery=false"})
public class IndependentSeatsIT {
    private static final TemporaryCampus CAMPUS=new TemporaryCampus();
    @DynamicPropertySource public static void register(DynamicPropertyRegistry registry) { CAMPUS.register(registry); }
    @AfterClass public static void clean() { CAMPUS.close(); }
    @Autowired ApplicationContext context;
    @Autowired JdbcTemplate db;
    @Autowired TeachingPlan plans;
    @Autowired CourseEnrollmentService enrollment;
    @Autowired EnrollmentTiming timing;

    private int section(int capacity,int period) {
        int task=plans.create(new TeachingPlan.Request(1,99,6,99,capacity,true,1,16,0,1,1,"普通教室",null));
        plans.place(List.of(new TeachingPlan.Placement(task,1,List.of(new TeachingPlan.Meeting(7,period,"博学楼 201")))));
        return db.queryForObject("select tcid from tch_course where task_id=?",Integer.class,task);
    }

    @Test
    public void concurrentIndependentAndSharedSectionsRespectEveryLimitAndTheCourseTotal() throws Exception {
        String secret=UUID.randomUUID().toString();
        var campus=new SampleCampus(context);
        campus.install(secret);
        campus.loadStudents(secret,64,3);
        int[] limits={3,7,9};
        int[] ids={99,section(7,2),section(9,4)};
        var workers=Executors.newFixedThreadPool(16);
        try {
            var ready=new CountDownLatch(1);
            List<Future<String>> results=new ArrayList<>();
            for (int i=0;i<64;i++) {
                int n=i;
                results.add(workers.submit(()->{
                    ready.await();
                    return enrollment.enroll("load-"+(n+1),99,ids[n%3]);
                }));
            }
            ready.countDown();
            int[] accepted=new int[3];
            for (int i=0;i<64;i++) {
                String message=results.get(i).get(40,TimeUnit.SECONDS);
                if ("已选择".equals(message)) accepted[i%3]++;
                else assertEquals("该课程已满或未开放",message);
            }
            assertArrayEquals(limits,accepted);
            for (int i=0;i<3;i++) assertEquals(limits[i],db.queryForObject(
                    "select count(distinct sid) from stu_course where tcid=? and is_del=0",Integer.class,ids[i]).intValue());
            assertEquals(19,db.queryForObject("select cselcount from course where cid=99",Integer.class).intValue());
            var measured=timing.snapshot();
            for (String phase:List.of("connection","section_lock","student_lock","course_lock","course_held","count_sync"))
                assertTrue(phase,measured.get(phase).get("count").longValue()>0);
        } finally { workers.shutdownNow(); }
    }
}
