-- Apply to a backup copy of a 4b13f91 database before switching the application. MySQL 8.
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS academic_term (
  term_id int NOT NULL AUTO_INCREMENT PRIMARY KEY,
  name varchar(70) NOT NULL UNIQUE,
  starts_on date NULL, ends_on date NULL,
  is_current tinyint DEFAULT NULL UNIQUE,
  enrollment_open tinyint NOT NULL DEFAULT 1,
  grading_open tinyint NOT NULL DEFAULT 1,
  survey_open tinyint NOT NULL DEFAULT 1,
  CONSTRAINT only_one_active CHECK(is_current IS NULL OR is_current=1)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

INSERT IGNORE INTO academic_term(term_id,name,is_current) VALUES (1,'默认学期',1);

SET @sql = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='stu_course' AND column_name='term_id'), 'DO 0', 'ALTER TABLE stu_course ADD COLUMN term_id int NOT NULL DEFAULT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='stu_course' AND column_name='tcid'), 'DO 0', 'ALTER TABLE stu_course ADD COLUMN tcid int NULL');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='tch_course' AND column_name='term_id'), 'DO 0', 'ALTER TABLE tch_course ADD COLUMN term_id int NOT NULL DEFAULT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='tch_course' AND column_name='open_to_all'), 'DO 0', 'ALTER TABLE tch_course ADD COLUMN open_to_all tinyint NOT NULL DEFAULT 0');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='tch_course' AND column_name='room'), 'DO 0', 'ALTER TABLE tch_course ADD COLUMN room varchar(60) NULL');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='evaluate_record' AND column_name='term_id'), 'DO 0', 'ALTER TABLE evaluate_record ADD COLUMN term_id int NOT NULL DEFAULT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='tch_exam' AND column_name='term_id'), 'DO 0', 'ALTER TABLE tch_exam ADD COLUMN term_id int NOT NULL DEFAULT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='stu_course' AND index_name='idx_sc_section'), 'DO 0', 'CREATE INDEX idx_sc_section ON stu_course (term_id,tcid,is_del,sid)');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='stu_course' AND index_name='idx_sc_student_term'), 'DO 0', 'CREATE INDEX idx_sc_student_term ON stu_course (sid,term_id,is_del,cid)');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='tch_course' AND index_name='idx_tc_time'), 'DO 0', 'CREATE INDEX idx_tc_time ON tch_course (term_id,wid,schid,is_del)');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='tch_course' AND index_name='idx_tc_room'), 'DO 0', 'CREATE INDEX idx_tc_room ON tch_course (term_id,room,wid,schid,is_del)');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='evaluate_record' AND index_name='idx_ev_term'), 'DO 0', 'CREATE INDEX idx_ev_term ON evaluate_record (term_id,stuid,tchid,is_del)');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- Historical enrollments are linked only to an unambiguous class/teacher/course.
-- Rows without a unique match remain pending. No assignment or historical grade is guessed.
UPDATE stu_course sc
JOIN student s ON sc.sid=s.sid
JOIN (
  SELECT cl.classid,tc.term_id,tc.cid,MIN(tc.tcid) AS tcid
  FROM tch_course tc JOIN tch_class cl ON cl.tcid=tc.tcid AND cl.tid=tc.tid AND cl.is_del=0
  JOIN teacher t ON t.tid=tc.tid AND t.is_del=0 AND t.tchstate=0
  WHERE tc.is_del=0 AND tc.term_id=1
  GROUP BY cl.classid,tc.term_id,tc.cid HAVING COUNT(DISTINCT tc.tcid)=1
) only_match ON only_match.classid=s.classid AND only_match.cid=sc.cid AND only_match.term_id=sc.term_id
SET sc.tcid=only_match.tcid
WHERE sc.tcid IS NULL AND sc.is_del=0;

CREATE TABLE IF NOT EXISTS teaching_room (
  name varchar(60) PRIMARY KEY,
  enabled tinyint NOT NULL DEFAULT 1
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

INSERT IGNORE INTO teaching_room(name) SELECT DISTINCT room FROM tch_course WHERE room IS NOT NULL AND room<>'';

CREATE TABLE IF NOT EXISTS grade_draft (
  term_id int NOT NULL, tcid int NOT NULL, scid int NOT NULL, stime int NOT NULL, tid int NOT NULL,
  normal_text varchar(32) NOT NULL, exam_text varchar(32) NOT NULL, weight int NULL,
  revision int NOT NULL, updated_at timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (term_id, tcid, scid, stime, tid),
  INDEX idx_drafts_owner (tid, term_id, stime, updated_at),
  CONSTRAINT fk_grade_draft_enrollment FOREIGN KEY (scid) REFERENCES stu_course(scid) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS grade_history (
  change_id bigint NOT NULL AUTO_INCREMENT, term_id int NOT NULL, scid int NOT NULL, seid int NOT NULL,
  actor varchar(100) NOT NULL, action_name varchar(40) NOT NULL, reason varchar(500),
  from_stime int, from_normal decimal(9,2), from_exam decimal(9,2), from_total decimal(9,2),
  to_stime int, to_normal decimal(9,2), to_exam decimal(9,2), to_total decimal(9,2),
  created_at timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (change_id), INDEX idx_grade_history_exam (seid, change_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS activity_log (
  event_id bigint NOT NULL AUTO_INCREMENT, actor varchar(100) NOT NULL,
  action_name varchar(80) NOT NULL, resource_key varchar(100), outcome varchar(24) NOT NULL,
  occurred_at timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (event_id), INDEX idx_log_actor (actor, event_id), INDEX idx_log_time (occurred_at, event_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS user_notice (
  notice_id bigint NOT NULL AUTO_INCREMENT, user_id varchar(36), role_name varchar(40),
  title varchar(200) NOT NULL, destination varchar(180), created_at timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (notice_id), INDEX idx_notice_user (user_id, notice_id), INDEX idx_notice_role (role_name, notice_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS notice_read (
  user_id varchar(36) NOT NULL, notice_id bigint NOT NULL, read_at timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (user_id, notice_id),
  CONSTRAINT fk_notice_read FOREIGN KEY (notice_id) REFERENCES user_notice(notice_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

INSERT IGNORE INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
SELECT 'workflow-audit','操作记录',p.id,if(p.id is null,1,2),concat(coalesce(p.parent_ids,''),'workflow-audit,'),94,'/academicAudit','',1
FROM (select 1 as seed) seed LEFT JOIN sys_menu p ON p.id='system' and p.del_flag=0;
SET @new_workflow_menu = ROW_COUNT();
INSERT IGNORE INTO sys_role_menu(role_id,menu_id)
SELECT r.id,m.id FROM sys_role r JOIN sys_menu m ON m.id='workflow-audit' AND m.href='/academicAudit'
WHERE r.name='管理员' AND r.del_flag=0 AND m.del_flag=0 AND @new_workflow_menu=1;

CREATE TABLE IF NOT EXISTS grade_correction (
  seid int NOT NULL PRIMARY KEY, requested_by varchar(100) NOT NULL, reason varchar(500) NOT NULL,
  new_stime int NOT NULL, new_normal decimal(9,2) NOT NULL, new_exam decimal(9,2) NOT NULL,
  new_total decimal(9,2) NOT NULL, requested_at timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_correction_grade FOREIGN KEY (seid) REFERENCES stu_exam(seid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

SET @sql = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='stu_exam' AND column_name='publication'), 'DO 0', 'ALTER TABLE stu_exam ADD COLUMN publication varchar(16) NOT NULL DEFAULT ''PUBLISHED''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='stu_exam' AND column_name='grade_version'), 'DO 0', 'ALTER TABLE stu_exam ADD COLUMN grade_version int NOT NULL DEFAULT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='stu_exam' AND column_name='review_note'), 'DO 0', 'ALTER TABLE stu_exam ADD COLUMN review_note varchar(500) NULL');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='evaluatelistinfo' AND column_name='term_id'), 'DO 0', 'ALTER TABLE evaluatelistinfo ADD COLUMN term_id int NOT NULL DEFAULT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='stu_exam' AND index_name='idx_publication'), 'DO 0', 'CREATE INDEX idx_publication ON stu_exam (publication,is_del,seid)');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='tch_exam' AND index_name='idx_survey_term'), 'DO 0', 'CREATE INDEX idx_survey_term ON tch_exam (term_id,tid,is_del)');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='evaluatelistinfo' AND index_name='idx_feedback_term'), 'DO 0', 'CREATE INDEX idx_feedback_term ON evaluatelistinfo (term_id,eid)');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='academic_term' AND column_name='revision'), 'DO 0', 'ALTER TABLE academic_term ADD COLUMN revision int NOT NULL DEFAULT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

INSERT IGNORE INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
SELECT 'workflow-terms','学期管理',p.id,if(p.id is null,1,2),concat(coalesce(p.parent_ids,''),'workflow-terms,'),102,'/academicCalendar','',1
FROM (select 1 as seed) seed LEFT JOIN sys_menu p ON p.id='org' and p.del_flag=0;
SET @new_workflow_menu = ROW_COUNT();
INSERT IGNORE INTO sys_role_menu(role_id,menu_id)
SELECT r.id,m.id FROM sys_role r JOIN sys_menu m ON m.id='workflow-terms' AND m.href='/academicCalendar'
WHERE r.name='管理员' AND r.del_flag=0 AND m.del_flag=0 AND @new_workflow_menu=1;

INSERT IGNORE INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
SELECT 'workflow-reviews','成绩复核',p.id,if(p.id is null,1,2),concat(coalesce(p.parent_ids,''),'workflow-reviews,'),103,'/academicReview','',1
FROM (select 1 as seed) seed LEFT JOIN sys_menu p ON p.id='exams' and p.del_flag=0;
SET @new_workflow_menu = ROW_COUNT();
INSERT IGNORE INTO sys_role_menu(role_id,menu_id)
SELECT r.id,m.id FROM sys_role r JOIN sys_menu m ON m.id='workflow-reviews' AND m.href='/academicReview'
WHERE r.name='管理员' AND r.del_flag=0 AND m.del_flag=0 AND @new_workflow_menu=1;
