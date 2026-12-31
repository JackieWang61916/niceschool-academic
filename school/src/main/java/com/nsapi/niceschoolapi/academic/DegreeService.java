package com.nsapi.niceschoolapi.academic;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nsapi.niceschoolapi.service.ActivityService;
import com.nsapi.niceschoolapi.service.TermService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Service
public class DegreeService {
    public record Batch(List<Integer> students) {}
    public record Pick(int id,int revision) {}
    public record Decision(List<Pick> rows,String action,String note) {}
    public record Student(int sid,String number,String name,int status,String cohort,String groupName,int gid) {}
    public record Mark(int id,int version,int term,String termName,String course,BigDecimal score,BigDecimal credit,String type) {}
    public record Report(Student student,CreditLedger.Progress progress,List<Mark> marks,List<String> alerts,
                         List<String> blockers,boolean ready) {}
    public record Status(int id,String state,String note,String date) {}
    public record File(Report report,Status latest) {}
    private record Review(int id,int sid,int term,int version,String state,String evidence) {}

    private final JdbcTemplate db;
    private final NamedParameterJdbcTemplate named;
    private final Academics data;
    private final CreditLedger credits;
    private final ObjectMapper json;
    private final TermService terms;
    private final ActivityService activity;
    public DegreeService(JdbcTemplate db,NamedParameterJdbcTemplate named,Academics data,CreditLedger credits,ObjectMapper json,
                         TermService terms,ActivityService activity) {
        this.db=db; this.named=named; this.data=data; this.credits=credits; this.json=json; this.terms=terms; this.activity=activity;
    }

    private final static String ROSTER="""
            from student s join classinfo b on b.classid=s.classid join grade g on b.gid=g.gid
            join major m on g.mid=m.mid join department d on m.did=d.did
            """;
    private record Subject(Student student,int pending,boolean delayed) {}

    private List<Subject> subjects(Set<Integer> ids) {
        // Independent counts avoid multiplying corrections, applications, exams and waitlist rows.
        var people=named.query("""
                select s.sid,s.stuid,s.sname,s.stustate,concat(d.dname,' · ',m.mname,' · ',g.gname) cohort,b.classname,g.gid,
                  (select count(*) from stu_exam e left join grade_correction p on p.seid=e.seid
                   where e.sid=s.sid and e.is_del=0 and (e.publication<>'PUBLISHED' or p.seid is not null))
                + (select count(*) from academic_case where sid=s.sid and live=1)
                + (select count(*) from wf_case w where w.sid=s.sid and w.live=1 and w.kind in ('GRADE','RECONSIDER','DELAY'))
                + (select count(*) from exam_seat x join exam_session ex on ex.exam_id=x.exam_id
                   where x.sid=s.sid and ex.active=1 and ex.exam_kind in ('MAKEUP','DEFERRED') and x.publication<>'PUBLISHED')
                + (select count(*) from seat_wait w join academic_term t on w.term_id=t.term_id
                   where w.sid=s.sid and w.live=1 and t.is_current=1) pending,
                  exists(select 1 from graduation_delay gd join academic_term ct on ct.term_id=gd.term_id
                   where gd.sid=s.sid and ct.is_current=1) has_delay
                """+ROSTER+" where s.sid in (:ids) and s.is_del=0 order by s.sid",Map.of("ids",ids),
                (r,i)->new Subject(new Student(r.getInt("sid"),r.getString("stuid"),r.getString("sname"),
                        r.getInt("stustate"),r.getString("cohort"),r.getString("classname"),r.getInt("gid")),r.getInt("pending"),r.getBoolean("has_delay")));
        require(people.size()==ids.size(),"找不到有效学籍");
        return people;
    }

    public Map<String,Object> roster(int page,Integer gid,String input) {
        String keyword=input==null?"":input.trim();
        require(keyword.length()<=60,"查询关键词过长");
        String filter=" where s.is_del=0 and (? is null or g.gid=?) and (s.stuid like ? or s.sname like ?)";
        String value=keyword+"%";
        var count=db.queryForObject("select count(*) "+ROSTER+filter,Long.class,gid,gid,value,value);
        var rows=db.queryForList("""
                select s.sid,s.sname,s.stuid,s.stustate,m.mname,g.gname,b.classname,
                  h.review_id as id,h.revision,h.earned,h.average_point as gpa,h.risk_count as risks,
                  h.state,h.decision_note as note,h.created_at as checked
                """+ROSTER+"""
                 left join degree_review h on h.review_id=(select max(d.review_id) from degree_review d where d.sid=s.sid)
                """+filter+" order by s.sid limit 25 offset ?",gid,gid,value,value,Math.max(0L,page-1L)*25);
        return Map.of("cohorts",data.cohorts(),"count",count,"rows",rows);
    }

    @Transactional(readOnly=true)
    public Report inspect(int sid) {
        var ids=Set.of(sid);
        return report(subjects(ids).get(0),credits.read(ids));
    }

    @Transactional(readOnly=true)
    public List<Report> inspectBatch(Set<Integer> ids) {
        if (ids.isEmpty()) return List.of();
        require(ids.size()<=100,"单次查询人数超过上限");
        var people=subjects(ids);
        var records=credits.read(ids);
        return people.stream().map(subject->report(subject,records)).toList();
    }

    private Report report(Subject subject,CreditLedger.Records records) {
        var student=subject.student();
        var progress=records.progress(student.sid());
        var marks=records.marks(student.sid()).stream().filter(m->m.termName()!=null)
                .map(m->new Mark(m.recordId(),m.revision(),m.term(),m.termName(),m.grade().title(),
                        m.grade().score(),m.grade().credit(),m.type())).toList();
        List<String> alerts=new ArrayList<>(),blockers=new ArrayList<>(progress.gaps());
        var plan=progress.plan();
        BigDecimal pass=plan==null?BigDecimal.valueOf(60):plan.passMark();
        if (student.status()!=0) blockers.add("学籍状态不在读");
        if (plan!=null && plan.gid()!=student.gid()) blockers.add("专业或年级已变更，请核对培养方案");
        if (progress.inProgress().signum()>0) blockers.add("本学期仍有未结课的修读记录");
        int pending=subject.pending();
        if (subject.delayed()) blockers.add("本学期已批准延期毕业");
        if (pending>0) blockers.add("尚有 "+pending+" 项成绩、申请或候补待处理");
        var failed=new LinkedHashMap<Integer,Boolean>();
        for (var m:marks) failed.merge(m.term(),m.score().compareTo(pass)<0,Boolean::logicalOr);
        List<Boolean> history=new ArrayList<>(failed.values());
        if (history.size()>=2 && history.get(history.size()-1) && history.get(history.size()-2))
            alerts.add("最近两个有成绩的学期均出现过不及格记录，请核对补修进度");
        if (plan!=null && plan.minGpa().signum()>0 && progress.average().gpa()!=null
                && progress.average().gpa().compareTo(plan.minGpa())<0) alerts.add("平均绩点低于方案要求");
        var incomplete=progress.courses().stream().filter(course->course.required() &&
                course.earned().compareTo(course.credit())<0 && !"在修".equals(course.state())).toList();
        if (!incomplete.isEmpty()) alerts.add("尚有 "+incomplete.size()+" 门必修课待完成，建议优先核对开课时间");
        if (plan!=null && progress.earned().add(progress.inProgress()).compareTo(plan.minimum())<0)
            alerts.add("即使本学期在修课程全部通过，总学分仍有缺口");
        if (progress.outside().signum()>0 && plan!=null) alerts.add("有方案外课程，仅计入总学分，请核对模块要求");
        if (marks.stream().anyMatch(m->m.score().compareTo(pass)<0))
            alerts.add("成绩单存在不及格记录，请结合已获学分检查是否需要补考或重修");
        return new Report(student,progress,marks,alerts,blockers,blockers.isEmpty());
    }

    @Transactional(readOnly=true)
    public File file(int sid) {
        var latest=db.query("""
                select review_id,state,coalesce(archive_note,decision_note),coalesce(archived_at,decided_at,created_at)
                from degree_review where sid=? order by review_id desc limit 1
                """,(r,i)->new Status(r.getInt(1),r.getString(2),r.getString(3),r.getString(4)),sid);
        Status state=latest.isEmpty()?null:latest.get(0);
        return new File(state!=null && "ARCHIVED".equals(state.state())?snapshot(state.id()):inspect(sid),state);
    }

    public Report snapshot(int id) {
        List<String> rows=db.queryForList("select evidence from degree_review where review_id=?",String.class,id);
        require(rows.size()==1,"预审快照不存在");
        try { return json.readValue(rows.get(0),Report.class); }
        catch (JsonProcessingException e) { throw new IllegalStateException("无法读取预审快照",e); }
    }

    public List<Map<String,Object>> history(int sid) {
        return db.queryForList("""
                select review_id as id,state,created_by as reviewer,created_at as created,
                    decided_by as approver,decision_note as note,archived_by as archivist,archived_at as archived,archive_note as archiveNote
                from degree_review where sid=? order by review_id desc
                """,sid);
    }

    private String encode(Report report) {
        try { return json.writeValueAsString(report); }
        catch (JsonProcessingException e) { throw new IllegalStateException("无法保存预审快照",e); }
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public int preflight(Batch input,String actor) {
        require(input.students()!=null && !input.students().isEmpty() && input.students().size()<=100
                && input.students().stream().noneMatch(Objects::isNull),"请选择 1 至 100 名学生");
        int term=terms.forChange().id();
        var ids=new TreeSet<>(input.students());
        var locked=named.queryForList("""
                select sid from student where sid in (:ids) and is_del=0 and stustate in (0,1)
                order by sid for update
                """,Map.of("ids",ids),Integer.class);
        require(locked.size()==ids.size(),"已离校或已归档学籍不能再次预审");
        var people=subjects(ids);
        var records=credits.read(ids);
        Map<Integer,String> notices=new LinkedHashMap<>();
        int ready=0;
        var snapshots=new ReviewWriter(term,actor);
        for (var person:people) {
            var review=report(person,records);
            snapshots.add(review);
            notices.put(person.student().sid(),review.ready()?"毕业预审通过，等待教务终审":"毕业预审有待补项目，请核对学业明细");
            if (review.ready()) ready++;
        }
        snapshots.flush();
        activity.notifyStudents(notices,"/home/progress");
        return ready;
    }

    // Bound the text kept for a single insert. All inserts and notices still share the same transaction.
    private final class ReviewWriter {
        private static final int TEXT_LIMIT=128*1024;
        private static final String ROW="(?,?,?,?,?,?,?,?,?,?)";
        private final int term;
        private final String actor;
        private final List<Object> values=new ArrayList<>();
        private int characters;
        private int rows;

        ReviewWriter(int term,String actor) {
            this.term=term;
            this.actor=actor;
        }

        void add(Report review) {
            String evidence=encode(review);
            if (characters+evidence.length()>TEXT_LIMIT) flush();
            var progress=review.progress();
            Collections.addAll(values,review.student().sid(),progress.plan()==null?null:progress.plan().id(),term,
                    review.ready()?1:0,review.alerts().size(),progress.earned(),progress.average().gpa(),
                    evidence,review.ready()?"READY":"INCOMPLETE",actor);
            characters+=evidence.length();
            rows++;
        }

        void flush() {
            if (rows==0) return;
            db.update("""
                    insert into degree_review(sid,plan_id,term_id,eligible,risk_count,earned,average_point,evidence,state,created_by)
                    values
                    """+String.join(",",Collections.nCopies(rows,ROW)),values.toArray());
            values.clear();
            characters=rows=0;
        }
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void decide(Decision input,String actor) {
        require(input.action()!=null && Set.of("APPROVED","RETURNED","ARCHIVED").contains(input.action()),"未知审核操作");
        require(input.rows()!=null && !input.rows().isEmpty() && input.rows().size()<=100
                && input.rows().stream().noneMatch(Objects::isNull),"请选择 1 至 100 条记录");
        int term=terms.forChange().id();
        String note=Academics.text(input.note(),300,"审核意见");
        boolean archive=input.action().equals("ARCHIVED");
        for (var item:input.rows().stream().sorted(Comparator.comparingInt(Pick::id)).toList()) {
            var results=db.query("""
                    select review_id,sid,term_id,revision,state,evidence from degree_review where review_id=? for update
                    """,(r,i)->new Review(r.getInt(1),r.getInt(2),r.getInt(3),r.getInt(4),r.getString(5),r.getString(6)),item.id());
            require(results.size()==1,"预审记录已变化");
            var row=results.get(0);
            require(row.term()==term && row.version()==item.revision() &&
                    db.queryForObject("select max(review_id) from degree_review where sid=?",Integer.class,row.sid())==item.id(),
                    "存在旧版预审结果，请刷新");
            require(row.state().equals(archive?"APPROVED":"READY"),"只允许终审通过后归档，未达标请先补齐要求");
            data.id("select sid from student where sid=? and stustate=0 and is_del=0 for update",row.sid(),"学籍发生变化");
            if (!input.action().equals("RETURNED")) {
                var now=inspect(row.sid());
                require(now.ready() && row.evidence().equals(encode(now)),"成绩、学籍或方案已变化，请重新预审");
            }
            if (archive) {
                db.update("update student set stustate=3,leavetime=? where sid=?",LocalDate.now(ZoneId.of("Asia/Shanghai")),row.sid());
                db.update("""
                        update degree_review set archived_at=current_timestamp,archived_by=?,state='ARCHIVED',
                          revision=revision+1,archive_note=? where review_id=?
                        """,actor,note,row.id());
            } else {
                db.update("""
                        update degree_review set decided_at=current_timestamp,decided_by=?,decision_note=?,state=?,
                          revision=revision+1 where review_id=?
                        """,actor,note,input.action(),row.id());
            }
            activity.notifyStudent(row.sid(),archive?"毕业学籍已归档":"毕业审核结果已更新","/home/progress");
        }
    }
}
