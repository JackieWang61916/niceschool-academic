package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.mapper.SelectCourseMapper;
import com.nsapi.niceschoolapi.service.CourseEnrollmentService;
import com.nsapi.niceschoolapi.service.TermService;
import com.nsapi.niceschoolapi.common.metrics.EnrollmentTiming;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

/** Stable receipts for retried forms. The student row serializes identical keys across connections. */
@Service
public class EnrollmentCommands {
    private final JdbcTemplate db;
    private final TermService terms;
    private final EnrollmentTiming timing;
    private final CourseEnrollmentService enrollment;
    private final SelectCourseMapper records;
    private final Map<String,Window> recent=new LinkedHashMap<>(128,0.75f,true);

    public EnrollmentCommands(JdbcTemplate db, TermService terms, CourseEnrollmentService enrollment,
                              SelectCourseMapper records, EnrollmentTiming timing) {
        this.timing=timing;
        this.db=db; this.terms=terms; this.enrollment=enrollment; this.records=records;
    }
    private record Window(long start,int count) {}

    public synchronized void admit(String login) {
        long now=System.nanoTime();
        Window previous=recent.get(login);
        if (previous==null || now-previous.start()>1_000_000_000L) {
            if (recent.size()>=20000) recent.remove(recent.keySet().iterator().next());
            recent.put(login,new Window(now,1));
        } else {
            require(previous.count()<12,"操作过于频繁，请稍后重试");
            recent.put(login,new Window(previous.start(),previous.count()+1));
        }
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public String command(String login, Integer cid, Integer reference, boolean drop, String nonce, Integer expectedTerm) {
        var term=terms.forWork();
        require(expectedTerm==null || expectedTerm==term.id(),"学期已切换，请重新加载选课页");
        if (nonce==null) {
            admit(login);
            return apply(login,cid,reference,drop);
        }
        require(nonce.matches("[a-zA-Z0-9_-]{8,64}"),"请求编号无效");
        long started=System.nanoTime();
        Integer sid=records.studentId(login);
        timing.elapsed(EnrollmentTiming.Phase.STUDENT_LOCK,started);
        require(sid!=null,"当前学籍不可用");
        String action=(drop?"drop":"enroll")+"/"+cid+"/"+reference;
        var result=db.queryForList("""
                select fingerprint,outcome from enrollment_receipt where sid=? and term_id=? and nonce=?
                """,sid,term.id(),nonce);
        if (!result.isEmpty()) {
            require(Objects.equals(action,result.get(0).get("fingerprint")),"该请求编号已用于其他操作");
            return result.get(0).get("outcome").toString();
        }
        admit(login);
        String outcome=enrollment.applyLocked(term,sid,cid,reference,drop);
        db.update("insert into enrollment_receipt(sid,term_id,nonce,fingerprint,outcome) values(?,?,?,?,?)",
                sid,term.id(),nonce,action,outcome);
        return outcome;
    }

    private String apply(String login,Integer cid,Integer reference,boolean drop) {
        return drop?enrollment.dropOwnCourse(login,cid,reference):enrollment.enroll(login,cid,reference);
    }
}
