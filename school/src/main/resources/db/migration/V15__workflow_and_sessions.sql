-- Template data is pinned when an application is submitted.
ALTER TABLE academic_case ADD COLUMN path_snapshot VARCHAR(180) NULL;
CREATE TABLE wf_template (
  kind VARCHAR(32) NOT NULL,version INT NOT NULL,steps_json TEXT NOT NULL,author VARCHAR(100) NOT NULL,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, PRIMARY KEY(kind,version)
);
CREATE TABLE wf_case (
  id INT AUTO_INCREMENT PRIMARY KEY,kind VARCHAR(32) NOT NULL,term_id INT NOT NULL,
  initiator VARCHAR(100) NOT NULL, sid INT, tid INT, did INT, target_id INT NOT NULL,
  target_name VARCHAR(220) NOT NULL, request_json TEXT NOT NULL, revision INT NOT NULL DEFAULT 1,
  template_version INT NOT NULL, stage_no INT NOT NULL DEFAULT 0, steps_json TEXT NOT NULL, grade_json TEXT,
  state VARCHAR(16) NOT NULL DEFAULT 'PENDING', live TINYINT DEFAULT 1,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, due_at DATETIME, last_reminder DATETIME,
  UNIQUE(initiator,kind,term_id,target_id,live),INDEX idx_wf_due(live,due_at,last_reminder),
  INDEX idx_wf_student(sid,term_id,live),FOREIGN KEY(term_id) REFERENCES academic_term(term_id)
);
CREATE TABLE wf_assignment (
  case_id INT NOT NULL,stage_no INT NOT NULL,login VARCHAR(100) NOT NULL,
  state VARCHAR(16) NOT NULL,required_vote TINYINT NOT NULL DEFAULT 0,
  PRIMARY KEY(case_id,stage_no,login),INDEX idx_wf_assignee(login,state,case_id),
  FOREIGN KEY(case_id) REFERENCES wf_case(id)
);
CREATE TABLE wf_event (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,case_id INT NOT NULL,stage_no INT NOT NULL,actor VARCHAR(100) NOT NULL,
  action_name VARCHAR(24) NOT NULL,note VARCHAR(600) NOT NULL,recorded_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY(case_id) REFERENCES wf_case(id)
);
CREATE TABLE study_permit (
  sid INT NOT NULL,term_id INT NOT NULL,tcid INT NOT NULL,kind VARCHAR(24) NOT NULL,
  extra DECIMAL(5,2) NOT NULL,case_id INT NOT NULL,
  PRIMARY KEY(sid,term_id,tcid,kind), FOREIGN KEY(case_id) REFERENCES wf_case(id)
);
CREATE TABLE graduation_delay (
  sid INT NOT NULL,term_id INT NOT NULL,case_id INT NOT NULL,PRIMARY KEY(sid,term_id),
  FOREIGN KEY(case_id) REFERENCES wf_case(id)
);
CREATE TABLE room_booking (
  id INT AUTO_INCREMENT PRIMARY KEY,case_id INT NOT NULL,term_id INT NOT NULL,tid INT NOT NULL,
  room VARCHAR(60) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL,
  week_no INT NOT NULL,wid INT NOT NULL,schid INT NOT NULL,
  UNIQUE(term_id,room,week_no,wid,schid),UNIQUE(term_id,tid,week_no,wid,schid),
  FOREIGN KEY(case_id) REFERENCES wf_case(id)
);
-- Split a single weekly meeting into effective ranges only when it changes.
CREATE TABLE lesson_adjustment (
  id INT AUTO_INCREMENT PRIMARY KEY,case_id INT NOT NULL,tcid INT NOT NULL,base_day INT NOT NULL,base_period INT NOT NULL,
  wid INT NOT NULL,schid INT NOT NULL,room VARCHAR(60) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL,
  first_week INT NOT NULL,last_week INT NOT NULL,parity INT NOT NULL,hidden TINYINT NOT NULL DEFAULT 0,
  INDEX idx_change_anchor(tcid,base_day,base_period),FOREIGN KEY(case_id) REFERENCES wf_case(id),
  FOREIGN KEY(tcid,base_day,base_period) REFERENCES lesson_slot(tcid,wid,schid) ON DELETE CASCADE
);
CREATE OR REPLACE VIEW academic_slot AS
SELECT t.tcid,t.tid,t.cid,t.term_id,t.is_del,t.task_id,t.open_to_all,
  COALESCE(a.wid,s.wid,t.wid) wid, COALESCE(a.schid,s.schid,t.schid) schid,COALESCE(a.room,s.room,t.room) room,
  COALESCE(a.first_week,q.first_week,1) first_week, COALESCE(a.last_week,q.last_week,32) last_week,
  COALESCE(a.parity,q.parity,0) parity
FROM tch_course t LEFT JOIN lesson_slot s ON t.tcid=s.tcid LEFT JOIN teaching_task q ON q.task_id=t.task_id
LEFT JOIN lesson_adjustment a ON a.tcid=s.tcid AND a.base_day=s.wid AND a.base_period=s.schid
WHERE a.id IS NULL OR a.hidden=0;

INSERT INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
VALUES ('ac-workflows','教务办事大厅','academic',2,'academic,ac-workflows,',95,'/academy/workflows','',1);
INSERT INTO sys_role_menu(role_id,menu_id)
SELECT id,'ac-workflows' FROM sys_role WHERE del_flag=0 AND name IN ('管理员','教师','学生');
