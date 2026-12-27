-- MySQL 8. Run in a connection to an existing school database.
-- Build each table's missing indexes in one ALTER. Only session-local planning
-- tables are dropped. Equivalent visible B-tree prefixes under other names work too.
CREATE TABLE IF NOT EXISTS school_account_sequence (
    role_name varchar(20) NOT NULL,
    sequence_year char(4) NOT NULL,
    next_value int NOT NULL,
    PRIMARY KEY (role_name, sequence_year)
) ENGINE=InnoDB;

SET @sequence_rename = IF(
    EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'school_account_sequence' AND column_name = 'year'
    ),
    'ALTER TABLE school_account_sequence CHANGE COLUMN year sequence_year CHAR(4) NOT NULL',
    'DO 0'
);
PREPARE rename_sequence_year FROM @sequence_rename;
EXECUTE rename_sequence_year;
DEALLOCATE PREPARE rename_sequence_year;

DROP TEMPORARY TABLE IF EXISTS school_access_index_plan;
CREATE TEMPORARY TABLE school_access_index_plan AS
WITH requested (table_name, index_name, columns_csv) AS (
    SELECT 'evaluate_record', 'idx_evaluation_student_teacher_active', 'stuid,tchid,is_del'
    UNION ALL SELECT 'stu_course', 'idx_enrollment_course_active', 'cid,is_del'
    UNION ALL SELECT 'stu_course', 'idx_enrollment_student_active_course', 'sid,is_del,cid'
    UNION ALL SELECT 'stu_exam', 'idx_exam_enrollment_term_active', 'scid,stime,is_del'
    UNION ALL SELECT 'student', 'idx_student_number_active', 'stuid,is_del'
    UNION ALL SELECT 'student', 'idx_student_number_active_state', 'stuid,is_del,stustate'
    UNION ALL SELECT 'student', 'idx_student_class_active', 'classid,is_del'
    UNION ALL SELECT 'sys_user', 'idx_user_login_name', 'login_name'
    UNION ALL SELECT 'sys_user', 'idx_user_tel', 'tel'
    UNION ALL SELECT 'sys_user', 'idx_user_email', 'email'
    UNION ALL SELECT 'sys_menu', 'idx_menu_visibility', 'del_flag,parent_id,is_show,sort'
    UNION ALL SELECT 'sys_role_menu', 'idx_role_menu_menu_role', 'menu_id,role_id'
    UNION ALL SELECT 'sys_user_role', 'idx_user_role_role_user', 'role_id,user_id'
    UNION ALL SELECT 'tch_class', 'idx_class_active_assignment_teacher', 'classid,is_del,tcid,tid'
    UNION ALL SELECT 'tch_class', 'idx_class_assignment_course_teacher', 'tcid,tid,classid,is_del'
    UNION ALL SELECT 'tch_course', 'idx_teaching_course_active_slot', 'cid,is_del,wid,schid'
    UNION ALL SELECT 'course', 'idx_course_active_state', 'is_del,cstate,cid'
    UNION ALL SELECT 'teacher', 'idx_teacher_number_active', 'tchid,is_del'
), available AS (
    SELECT table_name, index_name,
           GROUP_CONCAT(CASE WHEN sub_part IS NULL THEN COALESCE(column_name, '#') ELSE '#' END
                        ORDER BY seq_in_index SEPARATOR ',') AS columns_csv
    FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND index_type = 'BTREE' AND is_visible = 'YES'
    GROUP BY table_name, index_name
)
SELECT r.table_name,
       CONCAT('ALTER TABLE `', r.table_name, '` ',
              GROUP_CONCAT(CONCAT('ADD INDEX `', r.index_name, '` (', r.columns_csv, ')')
                           ORDER BY r.index_name SEPARATOR ', '),
              ', ALGORITHM=INPLACE, LOCK=NONE') AS ddl
FROM requested r
WHERE NOT EXISTS (
    SELECT 1 FROM available a
    WHERE a.table_name = r.table_name
      AND LEFT(CONCAT(a.columns_csv, ','), CHAR_LENGTH(r.columns_csv) + 1) = CONCAT(r.columns_csv, ',')
)
GROUP BY r.table_name;

SELECT table_name, ddl FROM school_access_index_plan ORDER BY table_name;

SET @school_ddl = COALESCE((SELECT ddl FROM school_access_index_plan WHERE table_name = 'evaluate_record'), 'DO 0');
PREPARE add_school_indexes FROM @school_ddl;
EXECUTE add_school_indexes;
DEALLOCATE PREPARE add_school_indexes;

SET @school_ddl = COALESCE((SELECT ddl FROM school_access_index_plan WHERE table_name = 'stu_course'), 'DO 0');
PREPARE add_school_indexes FROM @school_ddl;
EXECUTE add_school_indexes;
DEALLOCATE PREPARE add_school_indexes;

SET @school_ddl = COALESCE((SELECT ddl FROM school_access_index_plan WHERE table_name = 'stu_exam'), 'DO 0');
PREPARE add_school_indexes FROM @school_ddl;
EXECUTE add_school_indexes;
DEALLOCATE PREPARE add_school_indexes;

SET @school_ddl = COALESCE((SELECT ddl FROM school_access_index_plan WHERE table_name = 'student'), 'DO 0');
PREPARE add_school_indexes FROM @school_ddl;
EXECUTE add_school_indexes;
DEALLOCATE PREPARE add_school_indexes;

SET @school_ddl = COALESCE((SELECT ddl FROM school_access_index_plan WHERE table_name = 'course'), 'DO 0');
PREPARE add_school_indexes FROM @school_ddl;
EXECUTE add_school_indexes;
DEALLOCATE PREPARE add_school_indexes;

SET @school_ddl = COALESCE((SELECT ddl FROM school_access_index_plan WHERE table_name = 'sys_user'), 'DO 0');
PREPARE add_school_indexes FROM @school_ddl;
EXECUTE add_school_indexes;
DEALLOCATE PREPARE add_school_indexes;

SET @school_ddl = COALESCE((SELECT ddl FROM school_access_index_plan WHERE table_name = 'sys_menu'), 'DO 0');
PREPARE add_school_indexes FROM @school_ddl;
EXECUTE add_school_indexes;
DEALLOCATE PREPARE add_school_indexes;

SET @school_ddl = COALESCE((SELECT ddl FROM school_access_index_plan WHERE table_name = 'sys_role_menu'), 'DO 0');
PREPARE add_school_indexes FROM @school_ddl;
EXECUTE add_school_indexes;
DEALLOCATE PREPARE add_school_indexes;

SET @school_ddl = COALESCE((SELECT ddl FROM school_access_index_plan WHERE table_name = 'sys_user_role'), 'DO 0');
PREPARE add_school_indexes FROM @school_ddl;
EXECUTE add_school_indexes;
DEALLOCATE PREPARE add_school_indexes;

SET @school_ddl = COALESCE((SELECT ddl FROM school_access_index_plan WHERE table_name = 'tch_class'), 'DO 0');
PREPARE add_school_indexes FROM @school_ddl;
EXECUTE add_school_indexes;
DEALLOCATE PREPARE add_school_indexes;

SET @school_ddl = COALESCE((SELECT ddl FROM school_access_index_plan WHERE table_name = 'tch_course'), 'DO 0');
PREPARE add_school_indexes FROM @school_ddl;
EXECUTE add_school_indexes;
DEALLOCATE PREPARE add_school_indexes;

SET @school_ddl = COALESCE((SELECT ddl FROM school_access_index_plan WHERE table_name = 'teacher'), 'DO 0');
PREPARE add_school_indexes FROM @school_ddl;
EXECUTE add_school_indexes;
DEALLOCATE PREPARE add_school_indexes;

DROP TEMPORARY TABLE school_access_index_plan;
SET @school_ddl = NULL;
