CREATE TABLE academic_reviewer (
  did INT NOT NULL,
  tid INT NOT NULL,
  responsibility VARCHAR(20) NOT NULL,
  PRIMARY KEY(did,tid,responsibility),
  FOREIGN KEY(did) REFERENCES department(did),
  FOREIGN KEY(tid) REFERENCES teacher(tid)
);
CREATE TABLE academic_case (
  case_id INT AUTO_INCREMENT PRIMARY KEY,
  sid INT NOT NULL,
  term_id INT NOT NULL,
  case_type VARCHAR(24) NOT NULL,
  target_id INT NOT NULL DEFAULT 0,
  target_name VARCHAR(200) NOT NULL,
  original_class INT NOT NULL,
  from_department INT NOT NULL,
  to_department INT NOT NULL,
  reason VARCHAR(500) NOT NULL,
  step_name VARCHAR(24) NOT NULL,
  state VARCHAR(18) NOT NULL DEFAULT 'PENDING',
  live INT DEFAULT 1,
  revision INT NOT NULL DEFAULT 1,
  submitted_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  UNIQUE(sid,case_type,target_id,live),
  FOREIGN KEY(sid) REFERENCES student(sid),
  FOREIGN KEY(term_id) REFERENCES academic_term(term_id)
);
CREATE INDEX idx_case_queue ON academic_case(state,step_name,case_id);
CREATE TABLE academic_case_event (
  event_id BIGINT AUTO_INCREMENT PRIMARY KEY,
  case_id INT NOT NULL,
  actor VARCHAR(100) NOT NULL,
  step_name VARCHAR(24) NOT NULL,
  decision VARCHAR(24) NOT NULL,
  note VARCHAR(500) NOT NULL,
  recorded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY(case_id) REFERENCES academic_case(case_id)
);
CREATE INDEX idx_case_actor ON academic_case_event(actor,case_id);

INSERT INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
VALUES ('ac-requests','学籍与审批','academic',2,'academic,ac-requests,',102,'/academy/requests','',1);
INSERT IGNORE INTO sys_role_menu(role_id,menu_id)
SELECT r.id,m.id FROM sys_role r JOIN sys_menu m ON m.id IN ('academic','ac-requests')
WHERE r.name IN ('学生','教师','管理员') AND r.del_flag=0 AND m.del_flag=0;
