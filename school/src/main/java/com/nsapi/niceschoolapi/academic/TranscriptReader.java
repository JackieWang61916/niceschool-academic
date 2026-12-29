package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.academic.CreditLedger.Attempt;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.*;

/** Batch reads scoped to the requested students, never to a school-wide materialized transcript. */
@Repository
public class TranscriptReader {
    private final NamedParameterJdbcTemplate db;

    public TranscriptReader(NamedParameterJdbcTemplate db) { this.db=db; }

    record Entry(int scid, int term, String termName, int recordId, int revision, String type, Attempt grade) {}

    // A transcript is displayed chronologically, but credits use the first passing enrollment order.
    private static final Comparator<Entry> CREDIT_ORDER = Comparator.comparingInt(Entry::term)
            .thenComparingInt(Entry::scid).thenComparingInt(e->"COURSE".equals(e.type())?0:1)
            .thenComparingInt(Entry::recordId);

    static List<Attempt> attempts(List<Entry> entries) {
        return entries.stream().sorted(CREDIT_ORDER).map(Entry::grade).toList();
    }

    Map<Integer,List<Entry>> published(Collection<Integer> students) {
        Map<Integer,List<Entry>> results=new HashMap<>();
        // Mirror V9's published_attempt. MySQL may materialize the entire UNION when sid is
        // filtered outside the view, so push the same bound IDs into both sources explicitly.
        db.query("""
                select sc.sid,sc.scid,sc.term_id,t.name,sc.cid,m.record_id,m.revision,m.source_type,m.score,
                       coalesce(v.credit,c.ccredit) credit,coalesce(v.title,c.cname) title
                from (
                    select e.sid,e.scid,e.sumexam score,e.grade_version revision,e.seid record_id,'COURSE' source_type
                    from stu_exam e where e.sid in (:students) and e.is_del=0
                      and e.publication='PUBLISHED' and e.sumexam is not null
                    union all
                    select x.sid,x.scid,x.score,x.revision,x.exam_id,ex.exam_kind
                    from exam_seat x join exam_session ex on ex.exam_id=x.exam_id and ex.active=1
                    where x.sid in (:students) and x.publication='PUBLISHED' and x.score is not null
                ) m join stu_course sc on sc.scid=m.scid and sc.sid=m.sid and sc.is_del=0
                join course c on c.cid=sc.cid left join course_version v on v.cid=sc.cid and v.edition=sc.edition
                left join academic_term t on t.term_id=sc.term_id
                order by sc.sid,coalesce(t.starts_on,'1000-01-01'),sc.term_id,sc.cid,m.source_type,m.record_id
                """,Map.of("students",students),r->{
            var grade=new Attempt(r.getInt("cid"),r.getString("title"),r.getBigDecimal("credit"),r.getBigDecimal("score"),false);
            results.computeIfAbsent(r.getInt("sid"),key->new ArrayList<>()).add(new Entry(
                    r.getInt("scid"),r.getInt("term_id"),r.getString("name"),r.getInt("record_id"),
                    r.getInt("revision"),r.getString("source_type"),grade));
        });
        return results;
    }

    Map<Integer,List<Attempt>> recognized(Collection<Integer> students) {
        Map<Integer,List<Attempt>> results=new HashMap<>();
        db.query("""
                select a.sid,a.cid,c.cname,a.credits from credit_recognition a join course c on c.cid=a.cid
                where a.sid in (:students) order by a.sid,a.cid
                """,Map.of("students",students),r->{
            results.computeIfAbsent(r.getInt("sid"),key->new ArrayList<>())
                    .add(new Attempt(r.getInt("cid"),r.getString("cname"),r.getBigDecimal("credits"),null,true));
        });
        return results;
    }

    Map<Integer,Map<Integer,BigDecimal>> current(Collection<Integer> students) {
        Map<Integer,Map<Integer,BigDecimal>> results=new HashMap<>();
        db.query("""
                select sc.sid,sc.cid,coalesce(v.credit,c.ccredit) credit from stu_course sc
                join course c on c.cid=sc.cid join academic_term t on t.term_id=sc.term_id and t.is_current=1
                left join course_version v on v.cid=sc.cid and v.edition=sc.edition
                where sc.sid in (:students) and sc.is_del=0
                  and not exists (select 1 from exam_seat x join exam_session ex on ex.exam_id=x.exam_id
                      where x.scid=sc.scid and x.publication='PUBLISHED' and ex.active=1)
                  and not exists (select 1 from stu_exam e where e.scid=sc.scid and e.is_del=0 and e.publication='PUBLISHED')
                """,Map.of("students",students),r->{
            results.computeIfAbsent(r.getInt("sid"),key->new HashMap<>()).put(r.getInt("cid"),r.getBigDecimal("credit"));
        });
        return results;
    }
}
