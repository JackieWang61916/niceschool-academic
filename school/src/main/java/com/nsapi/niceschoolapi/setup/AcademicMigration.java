package com.nsapi.niceschoolapi.setup;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/** Do not baseline a populated, unknown database at startup. Only a verified v1 copy can opt in. */
@Configuration(proxyBeanMethods = false)
public class AcademicMigration {
    @Bean
    FlywayMigrationStrategy migrateAcademic(@Value("${school.upgrade-v1:false}") boolean acceptV1) {
        return flyway -> {
            var db = new JdbcTemplate(flyway.getConfiguration().getDataSource());
            int populated = db.queryForObject("""
                    select count(*) from information_schema.tables where table_schema=database()
                    """, Integer.class);
            int history = db.queryForObject("""
                    select count(*) from information_schema.tables
                    where table_schema=database() and table_name='flyway_schema_history'
                    """, Integer.class);
            if (populated > 0 && history == 0) {
                if (!acceptV1) throw new IllegalStateException("请在已备份的 v1.0.0 副本上显式启用 school.upgrade-v1");
                db.queryForList("""
                        select s.sid, sc.term_id, sc.tcid, e.publication, e.grade_version, d.revision,
                               a.revision, h.change_id, p.seid, u.role_id, c.ccredit
                        from student s, stu_course sc, stu_exam e, grade_draft d, academic_term a,
                             grade_history h, grade_correction p, sys_role_menu u, course c where 1=0
                        """);
                int current = db.queryForObject("select count(*) from academic_term where is_current=1", Integer.class);
                int duplicate = db.queryForObject("""
                        select count(*) from (select term_id, sid, cid from stu_course where is_del=0
                        group by term_id, sid, cid having count(*)>1) duplicates
                        """, Integer.class);
                if (current != 1 || duplicate != 0)
                    throw new IllegalStateException("请先核对当前学期和重复选课记录");
                flyway.baseline();
            }
            flyway.migrate();
        };
    }
}
