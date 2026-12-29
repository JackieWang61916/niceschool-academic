-- Read-only checks for NiceSchool Academic after all migrations.
-- Run against the selected database. Each result is zero when no known inconsistencies are present.
SELECT 'migration_failures' AS check_name, count(*) AS issues FROM flyway_schema_history WHERE success=0
UNION ALL SELECT 'invalid_current_term',abs(count(*)-1) FROM academic_term WHERE is_current=1
UNION ALL SELECT 'missing_course_version',count(*) FROM stu_course sc LEFT JOIN course_version v
  ON sc.cid=v.cid AND sc.edition=v.edition WHERE sc.is_del=0 AND v.cid IS NULL
UNION ALL SELECT 'duplicate_enrollment',count(*) FROM (
  SELECT sid,cid,term_id FROM stu_course WHERE is_del=0 GROUP BY sid,cid,term_id HAVING count(*)>1
) active_rows
UNION ALL SELECT 'seat_counter_mismatch',count(*) FROM course c WHERE c.is_del=0 AND c.cselcount<>(
  SELECT count(*) FROM stu_course sc JOIN academic_term a ON sc.term_id=a.term_id
  WHERE sc.is_del=0 AND sc.cid=c.cid AND a.is_current=1)
UNION ALL SELECT 'shared_capacity',count(*) FROM course c WHERE c.is_del=0 AND c.cmaxcount<(
  SELECT count(*) FROM stu_course sc JOIN academic_term a ON sc.term_id=a.term_id
  LEFT JOIN tch_course tc ON sc.tcid=tc.tcid
  WHERE sc.cid=c.cid AND sc.is_del=0 AND a.is_current=1 AND tc.task_id IS NULL)
UNION ALL SELECT 'section_capacity',count(*) FROM teaching_task q JOIN tch_course t ON t.task_id=q.task_id
  WHERE t.is_del=0 AND q.capacity<(SELECT count(*) FROM stu_course s WHERE s.tcid=t.tcid AND s.is_del=0)
UNION ALL SELECT 'mismatched_section',count(*) FROM stu_course sc LEFT JOIN tch_course t ON t.tcid=sc.tcid
  WHERE sc.is_del=0 AND sc.tcid IS NOT NULL AND (t.tcid IS NULL OR t.term_id<>sc.term_id OR t.cid<>sc.cid OR t.is_del<>0)
UNION ALL SELECT 'incomplete_meetings',count(*) FROM teaching_task q JOIN tch_course t ON t.task_id=q.task_id
  WHERE q.state='PUBLISHED' AND q.span_count*q.frequency<>(SELECT count(*) FROM lesson_slot s WHERE s.tcid=t.tcid)
UNION ALL SELECT 'student_conflicts',count(*) FROM overlapping_sections o
  JOIN stu_course l ON o.left_section=l.tcid AND l.is_del=0
  JOIN stu_course r ON o.right_section=r.tcid AND r.is_del=0 AND r.sid=l.sid WHERE o.left_section<o.right_section
UNION ALL SELECT 'teaching_conflicts',count(*) FROM overlapping_sections o
  JOIN academic_slot a ON o.left_section=a.tcid AND o.wid=a.wid AND o.schid=a.schid
  JOIN academic_slot b ON o.right_section=b.tcid AND o.wid=b.wid AND o.schid=b.schid
  WHERE a.tcid<b.tcid AND (a.tid=b.tid OR a.room=b.room OR EXISTS(
    SELECT 1 FROM tch_class x JOIN tch_class y ON x.classid=y.classid
    WHERE x.tcid=a.tcid AND y.tcid=b.tcid AND x.is_del=0 AND y.is_del=0))
UNION ALL SELECT 'invalid_waiting_state',count(*) FROM seat_wait w JOIN stu_course sc
  ON w.sid=sc.sid AND sc.cid=w.cid AND w.term_id=sc.term_id AND sc.is_del=0 WHERE w.live=1
UNION ALL SELECT 'overlapping_exams',count(*) FROM exam_session a JOIN exam_session b
  ON a.exam_id<b.exam_id AND a.active=1 AND b.active=1 AND a.begins_at<b.ends_at AND b.begins_at<a.ends_at
  WHERE EXISTS(SELECT 1 FROM exam_hall x JOIN exam_hall y ON x.room=y.room OR x.proctor=y.proctor
    WHERE x.exam_id=a.exam_id AND y.exam_id=b.exam_id)
  OR EXISTS(SELECT 1 FROM exam_seat x JOIN exam_seat y ON x.sid=y.sid WHERE x.exam_id=a.exam_id AND y.exam_id=b.exam_id
    AND x.attendance='ASSIGNED' AND y.attendance='ASSIGNED')
UNION ALL SELECT 'multiple_active_plans',count(*) FROM (
  SELECT gid FROM curriculum WHERE state='PUBLISHED' GROUP BY gid HAVING count(*)>1
) published_plan
UNION ALL SELECT 'invalid_archive',count(*) FROM degree_review d JOIN student s ON s.sid=d.sid
  WHERE d.state='ARCHIVED' AND (s.stustate<>3 OR d.eligible<>1 OR NOT json_valid(d.evidence));
