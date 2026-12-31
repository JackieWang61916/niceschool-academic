CREATE TABLE attendance_session (
  id INT AUTO_INCREMENT PRIMARY KEY,term_id INT NOT NULL,tcid INT NOT NULL,tid INT NOT NULL,
  week_no INT NOT NULL,wid INT NOT NULL,schid INT NOT NULL,
  opened_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, ends_ms BIGINT NOT NULL,
  rotating_code VARCHAR(16), code_end_ms BIGINT NOT NULL DEFAULT 0,
  UNIQUE(term_id,tcid,week_no,wid,schid), INDEX ix_attendance_teacher(tid,term_id,id),
  FOREIGN KEY(tcid) REFERENCES tch_course(tcid),FOREIGN KEY(tid) REFERENCES teacher(tid),
  FOREIGN KEY(term_id) REFERENCES academic_term(term_id)
);
CREATE TABLE attendance_entry (
  session_id INT NOT NULL,sid INT NOT NULL,scid INT NOT NULL,status VARCHAR(16) NOT NULL DEFAULT 'ABSENT',
  checked_at DATETIME,note VARCHAR(300),revision INT NOT NULL DEFAULT 1, PRIMARY KEY(session_id,sid),
  INDEX ix_attendance_student(sid,session_id), INDEX ix_attendance_enroll(scid,session_id),
  FOREIGN KEY(session_id) REFERENCES attendance_session(id), FOREIGN KEY(sid) REFERENCES student(sid)
);
CREATE TABLE attendance_event (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,session_id INT NOT NULL,sid INT NOT NULL,actor VARCHAR(100) NOT NULL,
  before_status VARCHAR(16) NOT NULL,after_status VARCHAR(16) NOT NULL,
  note VARCHAR(300),created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY(session_id,sid) REFERENCES attendance_entry(session_id,sid)
);
INSERT INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
VALUES ('ac-attendance','课堂考勤','academic',2,'academic,ac-attendance,',94,'/academy/attendance','',1);
INSERT INTO sys_role_menu(role_id,menu_id)
SELECT id,'ac-attendance' FROM sys_role WHERE del_flag=0 AND name IN ('学生','教师');
