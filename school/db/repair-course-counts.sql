-- In a maintenance window, pause enrollment writes and review check-integrity.sql first.
START TRANSACTION;

UPDATE course c
LEFT JOIN (
    SELECT cid, COUNT(*) AS active_count
    FROM stu_course WHERE is_del = 0 AND term_id=(SELECT term_id FROM academic_term WHERE is_current=1)
    GROUP BY cid
) sc ON sc.cid = c.cid
SET c.cselcount = COALESCE(sc.active_count, 0)
WHERE c.is_del = 0 AND c.cselcount <> COALESCE(sc.active_count, 0);

SELECT ROW_COUNT() AS updated_courses;
COMMIT;
