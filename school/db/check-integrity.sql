-- Read-only checks. Each returned row is a case for review.
START TRANSACTION WITH CONSISTENT SNAPSHOT, READ ONLY;

-- Cached course counts and capacity use the same active enrollment rule as the application.
-- For confirmed cached_count discrepancies, see repair-course-counts.sql.
SELECT c.cid, c.cselcount AS cached_count, COUNT(sc.scid) AS active_count, c.cmaxcount AS capacity
FROM course c
LEFT JOIN stu_course sc ON sc.cid = c.cid AND sc.is_del = 0
WHERE c.is_del = 0
GROUP BY c.cid, c.cselcount, c.cmaxcount
HAVING c.cselcount <> COUNT(sc.scid) OR c.cmaxcount < COUNT(sc.scid)
ORDER BY c.cid;

-- More than one active row for an enrollment, term grade or teacher evaluation.
SELECT sid, cid, COUNT(*) AS active_enrollments
FROM stu_course WHERE is_del = 0
GROUP BY sid, cid HAVING COUNT(*) > 1;

SELECT scid, stime, COUNT(*) AS active_term_grades
FROM stu_exam WHERE is_del = 0
GROUP BY scid, stime HAVING COUNT(*) > 1;

SELECT stuid, tchid, COUNT(*) AS active_evaluations
FROM evaluate_record WHERE is_del = 0
GROUP BY stuid, tchid HAVING COUNT(*) > 1;

-- An active grade should belong to the student on the active enrollment.
SELECT e.seid, e.scid, e.sid AS grade_student, sc.sid AS enrolled_student, sc.is_del AS enrollment_deleted
FROM stu_exam e
LEFT JOIN stu_course sc ON sc.scid = e.scid
WHERE e.is_del = 0 AND (sc.scid IS NULL OR sc.is_del <> 0 OR sc.sid <> e.sid)
ORDER BY e.seid;

-- An active student on an active course needs an active teacher assignment for their own class.
SELECT sc.scid, s.sid, s.classid, sc.cid
FROM stu_course sc
JOIN student s ON s.sid = sc.sid AND s.is_del = 0 AND s.stustate = 0
JOIN course c ON c.cid = sc.cid AND c.is_del = 0
WHERE sc.is_del = 0 AND NOT EXISTS (
    SELECT 1 FROM tch_course tc
    JOIN tch_class cl ON cl.tcid = tc.tcid AND cl.tid = tc.tid AND cl.is_del = 0
    JOIN teacher t ON t.tid = tc.tid AND t.is_del = 0 AND t.tchstate = 0
    WHERE tc.cid = sc.cid AND tc.is_del = 0 AND cl.classid = s.classid
)
ORDER BY sc.scid;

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
