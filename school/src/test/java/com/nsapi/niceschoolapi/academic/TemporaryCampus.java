package com.nsapi.niceschoolapi.academic;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.DynamicPropertyRegistry;

import java.util.UUID;

/** One randomly named, loopback-only database per committed-transaction test suite. */
final class TemporaryCampus implements AutoCloseable {
    private static final String JDBC="jdbc:mysql://127.0.0.1:"+
            Integer.parseInt(System.getenv().getOrDefault("MYSQL_IT_PORT","3306"))+"/";
    final String schema="ns_http_"+UUID.randomUUID().toString().replace("-","");
    final JdbcTemplate server=new JdbcTemplate(new DriverManagerDataSource(
            JDBC,System.getenv("DB_USERNAME"),System.getenv("DB_PASSWORD")));
    private boolean created;

    void register(DynamicPropertyRegistry registry) {
        server.execute("create database "+schema+" character set utf8mb4 collate utf8mb4_0900_ai_ci");
        created=true;
        registry.add("school.workflow-reminders",()->false);
        registry.add("spring.datasource.url",()->JDBC+schema+"?characterEncoding=UTF-8&serverTimezone=Asia/Shanghai");
    }

    @Override public void close() {
        if (created && schema.matches("ns_http_[a-f0-9]{32}")) {
            server.execute("drop database "+schema);
            created=false;
        }
    }
}
