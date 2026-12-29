ALTER TABLE curriculum ADD COLUMN gpa_scale INT NOT NULL DEFAULT 4;
ALTER TABLE curriculum ADD COLUMN repeat_rule VARCHAR(16) NOT NULL DEFAULT 'BEST';

CREATE TABLE exam_session (
  exam_id INT AUTO_INCREMENT PRIMARY KEY,
  term_id INT NOT NULL,
  tcid INT NOT NULL,
  exam_kind VARCHAR(15) NOT NULL,
  begins_at DATETIME NOT NULL,
  ends_at DATETIME NOT NULL,
  active INT DEFAULT 1,
  created_by VARCHAR(100) NOT NULL,
  UNIQUE (tcid,exam_kind,active),
  FOREIGN KEY(tcid) REFERENCES tch_course(tcid),
  FOREIGN KEY(term_id) REFERENCES academic_term(term_id)
);
CREATE INDEX idx_exam_time ON exam_session(active,begins_at,ends_at);
CREATE TABLE exam_hall (
  exam_id INT NOT NULL,
  room VARCHAR(60) NOT NULL,
  proctor INT NOT NULL,
  PRIMARY KEY(exam_id,room),
  UNIQUE(exam_id,proctor),
  FOREIGN KEY(exam_id) REFERENCES exam_session(exam_id),
  FOREIGN KEY(proctor) REFERENCES teacher(tid)
);
CREATE TABLE exam_seat (
  exam_id INT NOT NULL,
  sid INT NOT NULL,
  scid INT NOT NULL,
  room VARCHAR(60) NOT NULL,
  seat_no INT NOT NULL,
  attendance VARCHAR(16) NOT NULL DEFAULT 'ASSIGNED',
  score DECIMAL(5,2) NULL,
  publication VARCHAR(16) NOT NULL DEFAULT 'EMPTY',
  revision INT NOT NULL DEFAULT 1,
  feedback VARCHAR(300) NULL,
  PRIMARY KEY(exam_id,sid),
  UNIQUE(exam_id,room,seat_no),
  FOREIGN KEY(exam_id,room) REFERENCES exam_hall(exam_id,room),
  FOREIGN KEY(sid) REFERENCES student(sid)
);
CREATE INDEX idx_exam_student ON exam_seat(sid,publication,exam_id);
CREATE INDEX idx_exam_enrollment ON exam_seat(scid,exam_id);
CREATE TABLE exam_change (
  change_id BIGINT AUTO_INCREMENT PRIMARY KEY,
  exam_id INT NOT NULL,
  sid INT NOT NULL,
  actor VARCHAR(100) NOT NULL,
  action_name VARCHAR(30) NOT NULL,
  score DECIMAL(5,2) NULL,
  reason VARCHAR(300) NULL,
  changed_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
VALUES ('ac-exam-office','考务管理','academic',2,'academic,ac-exam-office,',104,'/academy/exam-office','',1);
INSERT IGNORE INTO sys_role_menu(role_id,menu_id)
SELECT r.id,m.id FROM sys_role r JOIN sys_menu m ON m.id IN ('academic','ac-exam-office')
WHERE r.name IN ('管理员') AND r.del_flag=0 AND m.del_flag=0;

INSERT INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
VALUES ('ac-exam-desk','我的考试','academic',2,'academic,ac-exam-desk,',104,'/academy/exam-desk','',1);
INSERT IGNORE INTO sys_role_menu(role_id,menu_id)
SELECT r.id,m.id FROM sys_role r JOIN sys_menu m ON m.id IN ('academic','ac-exam-desk')
WHERE r.name IN ('学生','教师') AND r.del_flag=0 AND m.del_flag=0;
