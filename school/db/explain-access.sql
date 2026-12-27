SET @term = (SELECT term_id FROM academic_term WHERE is_current=1);
-- Use the same seed values on both copies for comparison. EXPLAIN does not run the SELECT.
EXPLAIN SELECT COUNT(*) FROM stu_course WHERE term_id=@term AND cid = 49 AND is_del = 0;
EXPLAIN SELECT scid FROM stu_course WHERE term_id=@term AND sid = 20990001 AND cid = 49 AND is_del = 0 FOR UPDATE;
EXPLAIN SELECT seid FROM stu_exam WHERE scid = 483 AND stime = 1 AND is_del = 0;
EXPLAIN SELECT COUNT(*) FROM evaluate_record WHERE term_id=@term AND stuid = '20990001' AND tchid = '2099001' AND is_del = 0;
EXPLAIN SELECT sid FROM student WHERE stuid = '20990001' AND is_del = 0 AND stustate = 0 FOR UPDATE;
EXPLAIN SELECT tid FROM teacher WHERE tchid = '2099001' AND is_del = 0 AND tchstate = 0;
EXPLAIN SELECT id FROM sys_user
WHERE login_name = '20990001' OR tel = '20990001' OR email = '20990001' FOR UPDATE;

-- Student evaluation list joins the student's current courses to teachers through the selected section.
EXPLAIN SELECT DISTINCT t.tchid, c.cname
FROM student s
JOIN stu_course sc ON sc.sid = s.sid AND sc.term_id=@term AND sc.is_del = 0
JOIN course c ON c.cid = sc.cid AND c.is_del = 0
JOIN tch_course tc ON tc.cid = c.cid AND tc.tcid=sc.tcid AND tc.term_id=sc.term_id AND tc.is_del = 0
JOIN tch_class cl ON cl.tcid = tc.tcid AND cl.tid = tc.tid AND cl.is_del = 0
JOIN teacher t ON t.tid = tc.tid AND t.is_del = 0 AND t.tchstate = 0
WHERE s.stuid = '20990001' AND s.is_del = 0 AND s.stustate = 0
ORDER BY t.tchid, c.cname;
