-- Read-only checks. Each returned row is a case for review.
START TRANSACTION WITH CONSISTENT SNAPSHOT, READ ONLY;

-- Cached course counts and capacity use the same active enrollment rule as the application.
-- For confirmed cached_count discrepancies, see repair-course-counts.sql.
SELECT c.cid, c.cselcount AS cached_count, COUNT(sc.scid) AS active_count, c.cmaxcount AS capacity
FROM course c
LEFT JOIN stu_course sc ON sc.cid = c.cid AND sc.is_del = 0
    AND sc.term_id=(SELECT term_id FROM academic_term WHERE is_current=1)
WHERE c.is_del = 0
GROUP BY c.cid, c.cselcount, c.cmaxcount
HAVING c.cselcount <> COUNT(sc.scid) OR c.cmaxcount < COUNT(sc.scid)
ORDER BY c.cid;

-- More than one active row for an enrollment, term grade or teacher evaluation.
SELECT term_id, sid, cid, COUNT(*) AS active_enrollments
FROM stu_course WHERE is_del = 0
GROUP BY term_id, sid, cid HAVING COUNT(*) > 1;

SELECT scid, stime, COUNT(*) AS active_term_grades
FROM stu_exam WHERE is_del = 0
GROUP BY scid, stime HAVING COUNT(*) > 1;

SELECT term_id, stuid, tchid, COUNT(*) AS active_evaluations
FROM evaluate_record WHERE is_del = 0
GROUP BY term_id, stuid, tchid HAVING COUNT(*) > 1;

-- An active grade should belong to the student on the active enrollment.
SELECT e.seid, e.scid, e.sid AS grade_student, sc.sid AS enrolled_student, sc.is_del AS enrollment_deleted
FROM stu_exam e
LEFT JOIN stu_course sc ON sc.scid = e.scid
WHERE e.is_del = 0 AND (sc.scid IS NULL OR sc.is_del <> 0 OR sc.sid <> e.sid)
ORDER BY e.seid;

-- A missing assignment is allowed for a required course awaiting scheduling.
-- Inspect the unmatched rows before opening registration. Never guess among ambiguous sections.
SELECT sc.scid, s.sid, s.classid, sc.cid, sc.tcid
FROM stu_course sc
JOIN student s ON s.sid=sc.sid AND s.is_del=0 AND s.stustate=0
JOIN academic_term a ON a.term_id=sc.term_id AND a.is_current=1
WHERE sc.is_del=0 AND NOT EXISTS (
    SELECT 1 FROM tch_course tc
    JOIN tch_class cl ON cl.tcid=tc.tcid AND cl.tid=tc.tid AND cl.is_del=0
    JOIN teacher t ON t.tid=tc.tid AND t.is_del=0 AND t.tchstate=0
    WHERE tc.tcid=sc.tcid AND tc.cid=sc.cid AND tc.term_id=sc.term_id AND tc.is_del=0
      AND (cl.classid=s.classid OR tc.open_to_all=1)
) ORDER BY sc.scid;

SELECT COUNT(*) AS current_terms FROM academic_term WHERE is_current=1 HAVING COUNT(*)<>1;
SELECT sc.scid FROM stu_course sc LEFT JOIN academic_term a ON a.term_id=sc.term_id
WHERE a.term_id IS NULL;
SELECT tc.tcid FROM tch_course tc LEFT JOIN academic_term a ON a.term_id=tc.term_id
WHERE a.term_id IS NULL;
SELECT e.seid FROM stu_exam e LEFT JOIN grade_correction p ON p.seid=e.seid
WHERE e.publication NOT IN ('SUBMITTED','RETURNED','PUBLISHED')
   OR (p.seid IS NOT NULL AND (e.is_del<>0 OR e.publication<>'PUBLISHED'));
SELECT d.scid,d.stime FROM grade_draft d LEFT JOIN stu_course sc ON sc.scid=d.scid
WHERE (d.normal_text<>'' OR d.exam_text<>'') AND (sc.scid IS NULL OR sc.term_id<>d.term_id OR NOT (sc.tcid <=> d.tcid));
SELECT sc.sid,sc.term_id,tc.wid,tc.schid,COUNT(DISTINCT sc.scid) AS student_conflicts
FROM stu_course sc JOIN tch_course tc ON tc.tcid=sc.tcid AND tc.term_id=sc.term_id
WHERE sc.is_del=0 AND tc.is_del=0 GROUP BY sc.sid,sc.term_id,tc.wid,tc.schid HAVING COUNT(DISTINCT sc.scid)>1;
SELECT term_id,room,wid,schid,COUNT(*) AS room_conflicts FROM tch_course
WHERE room IS NOT NULL AND is_del=0 GROUP BY term_id,room,wid,schid HAVING COUNT(*)>1;

-- Login accepts any of three fields. Report conflicting account IDs without exposing contact details.
WITH identifiers AS (
    SELECT id, login_name AS identifier FROM sys_user WHERE del_flag = 0
    UNION ALL SELECT id, tel FROM sys_user WHERE del_flag = 0
    UNION ALL SELECT id, email FROM sys_user WHERE del_flag = 0
)
SELECT GROUP_CONCAT(DISTINCT id ORDER BY id) AS conflicting_accounts, COUNT(DISTINCT id) AS account_count
FROM identifiers WHERE identifier IS NOT NULL AND TRIM(identifier) <> ''
GROUP BY identifier HAVING COUNT(DISTINCT id) > 1;

COMMIT;
