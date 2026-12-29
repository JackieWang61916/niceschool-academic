package com.nsapi.niceschoolapi.academic;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.junit4.SpringRunner;

/** Explicit local demo installer. Its name excludes it from both the ordinary and *IT test suites. */
@RunWith(SpringRunner.class)
@SpringBootTest(properties={
        "spring.datasource.url=jdbc:mysql://127.0.0.1:${DB_PORT:3306}/niceschool_academic_demo?characterEncoding=UTF-8&serverTimezone=Asia/Shanghai",
        "school.bootstrap-admin=false","school.seat-recovery=false"})
public class DemoBootstrap {
    @Autowired ApplicationContext context;
    @Test public void installSyntheticCampus() {
        new SampleCampus(context).install(System.getenv("ACADEMIC_DEMO_PASSWORD"));
    }
}
