package com.nsapi.niceschoolapi.setup;

import org.flywaydb.core.Flyway;
import org.junit.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;
import java.util.UUID;

import static org.junit.Assert.*;

/** Opt in locally with a user allowed to create a temporary schema. Never reuses an existing one. */
public class MigrationIT {
    private DataSource source(String schema) {
        int port = Integer.parseInt(System.getenv().getOrDefault("MYSQL_IT_PORT", "3306"));
        return new DriverManagerDataSource("jdbc:mysql://127.0.0.1:" + port + "/" + schema
                + "?characterEncoding=UTF-8&serverTimezone=Asia/Shanghai",
                System.getenv("DB_USERNAME"), System.getenv("DB_PASSWORD"));
    }

    @Test
    public void nativeMySql8DatabaseCollationSupportsLegacyAndPlannedRoomNames() {
        String schema = "ns_ac_migrate_" + UUID.randomUUID().toString().replace("-", "");
        JdbcTemplate server = new JdbcTemplate(source(""));
        server.execute("create database " + schema + " character set utf8mb4 collate utf8mb4_0900_ai_ci");
        try {
            var data=source(schema);
            var db=new JdbcTemplate(data);
            var migrator=Flyway.configure().dataSource(data).cleanDisabled(true).load();
            new AcademicMigration().migrateAcademic(false).migrate(migrator);
            assertEquals(0,db.queryForObject("""
                    select count(*) from academic_slot a left join teaching_task q on a.task_id=q.task_id
                    where a.term_id=1 and a.is_del=0 and a.room=?
                    """,Integer.class,"教学楼 101").intValue());
            assertEquals(0,db.queryForObject("""
                    select count(*) from teaching_room r join academic_slot a on r.name=a.room
                    """,Integer.class).intValue());
            assertEquals(1,db.queryForObject("""
                    select count(distinct collation_name) from information_schema.columns
                    where table_schema=database() and
                    ((table_name in ('lesson_slot','academic_slot','tch_course') and column_name='room')
                     or (table_name='teaching_room' and column_name='name'))
                    """,Integer.class).intValue());
            migrator.validate();
        } finally {
            server.execute("drop database " + schema);
        }
    }

    @Test
    public void preserveLegacyEnrollmentsAndRevalidateHistory() {
        String schema = "ns_ac_migrate_" + UUID.randomUUID().toString().replace("-", "");
        JdbcTemplate server = new JdbcTemplate(source(""));
        server.execute("create database " + schema + " character set utf8mb4 collate utf8mb4_general_ci");
        try {
            DataSource ds = source(schema);
            JdbcTemplate db = new JdbcTemplate(ds);
            new ResourceDatabasePopulator(new ClassPathResource("db/base/school.sql")).execute(ds);
            db.update("insert into department(did,dname) values(1,'engineering')");
            db.update("insert into major(mid,mname,did) values(1,'CS',1)");
            db.update("insert into grade(gid,gname,mid) values(1,'2025',1)");
            db.update("insert into classinfo(classid,classname,gid) values(1,'A',1)");
            db.update("""
                    insert into student(sid,stuid,sname,sgender,sbirthday,pid,snation,scardid,sphone,saddress,entertime,classid)
                    values(1,'legacy','Demo','-','2006-01-01',1,'-','-','-','-','2025-09-01',1)
                    """);
            db.update("insert into course(cid,cname,ccredit,cperiod,cmaxcount,studytype,ctid,did) values(1,'DB',2.5,32,10,'选修',1,1)");
            db.update("insert into stu_course(scid,sid,cid) values(1,1,1)");
            db.update("insert into stu_exam(seid,sid,scid,normalexam,testexam,sumexam,stime,studynature) values(1,1,1,82,90,86,2,0)");

            Flyway flyway = Flyway.configure().dataSource(ds).cleanDisabled(true).load();
            AcademicMigration config = new AcademicMigration();
            assertThrows(IllegalStateException.class, () -> config.migrateAcademic(false).migrate(flyway));
            db.update("insert into stu_course(scid,sid,cid) values(2,1,1)");
            assertThrows(IllegalStateException.class, () -> config.migrateAcademic(true).migrate(flyway));
            db.update("update stu_course set is_del=1 where scid=2");
            config.migrateAcademic(true).migrate(flyway);
            config.migrateAcademic(false).migrate(flyway);
            flyway.validate();
            assertEquals(0, flyway.info().pending().length);
            assertEquals(1, db.queryForObject("""
                    select count(*) from stu_exam e join stu_course sc on sc.scid=e.scid
                    join course_version v on v.cid=sc.cid and v.edition=sc.edition
                    where e.sumexam=86 and e.publication='PUBLISHED' and v.credit=2.5
                      and v.title='DB' and sc.term_id=1 and e.stime=2
                    """, Integer.class).intValue());
            assertThrows(org.springframework.dao.DuplicateKeyException.class,
                    () -> db.update("insert into stu_course(scid,sid,cid) values(3,1,1)"));
        } finally {
            server.execute("drop database " + schema);
        }
    }
}
