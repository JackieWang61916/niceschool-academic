package com.nsapi.niceschoolapi.service;

import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Shared locks allow simultaneous registrations. Changes of term or timetable take an exclusive lock. */
@Service
public class TermService {
    public record Term(int id, String name, LocalDate start, LocalDate end, boolean enrollment,
                       boolean grading, boolean survey) {}
    private final JdbcTemplate db;
    private final String readLock;
    public TermService(JdbcTemplate db, @Value("${spring.datasource.url}") String url) {
        this.db = db;
        this.readLock = url.startsWith("jdbc:h2:") ? " for update" : " for share";
    }
    public Term current() { return get(""); }
    public Term forWork() { return get(readLock); }
    public Term forChange() { return get(" for update"); }
    private Term get(String lock) {
        var today = LocalDate.now(java.time.ZoneId.of("Asia/Shanghai"));
        return db.queryForObject("select * from academic_term where is_current=1" + lock, (row,i) -> {
            var start = row.getObject("starts_on", LocalDate.class);
            var end = row.getObject("ends_on", LocalDate.class);
            boolean active = (start==null || !today.isBefore(start)) && (end==null || !today.isAfter(end));
            return new Term(row.getInt("term_id"), row.getString("name"),start,end,
                    active && row.getBoolean("enrollment_open"),active && row.getBoolean("grading_open"),
                    active && row.getBoolean("survey_open"));
        });
    }
}
