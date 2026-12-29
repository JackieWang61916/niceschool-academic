ALTER TABLE teaching_room ADD COLUMN capacity INT NOT NULL DEFAULT 120;
ALTER TABLE teaching_room ADD COLUMN room_type VARCHAR(30) NOT NULL DEFAULT '普通教室';
ALTER TABLE teaching_room ADD COLUMN campus VARCHAR(50) NOT NULL DEFAULT '主校区';

CREATE TABLE teaching_task (
  task_id INT AUTO_INCREMENT PRIMARY KEY,
  term_id INT NOT NULL,
  cid INT NOT NULL,
  tid INT NOT NULL,
  classid INT NOT NULL,
  capacity INT NOT NULL,
  open_to_all INT NOT NULL DEFAULT 0,
  first_week INT NOT NULL,
  last_week INT NOT NULL,
  parity INT NOT NULL DEFAULT 0,
  span_count INT NOT NULL,
  frequency INT NOT NULL,
  room_type VARCHAR(30) NOT NULL,
  preferred_day INT NULL,
  state VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
  revision INT NOT NULL DEFAULT 1,
  FOREIGN KEY (term_id) REFERENCES academic_term(term_id),
  FOREIGN KEY (cid) REFERENCES course(cid),
  FOREIGN KEY (tid) REFERENCES teacher(tid),
  FOREIGN KEY (classid) REFERENCES classinfo(classid)
);
CREATE INDEX idx_task_term ON teaching_task(term_id,state,task_id);

ALTER TABLE tch_course ADD COLUMN task_id INT NULL;
ALTER TABLE tch_course ADD CONSTRAINT uq_teaching_task UNIQUE(task_id);
ALTER TABLE tch_course ADD CONSTRAINT fk_teaching_task FOREIGN KEY(task_id) REFERENCES teaching_task(task_id);

CREATE TABLE lesson_slot (
  tcid INT NOT NULL,
  wid INT NOT NULL,
  schid INT NOT NULL,
  room VARCHAR(60) NOT NULL,
  PRIMARY KEY(tcid,wid,schid),
  FOREIGN KEY(tcid) REFERENCES tch_course(tcid)
);
CREATE INDEX idx_slot_room ON lesson_slot(room,wid,schid);

-- Legacy single-period assignments and multi-meeting sections share one read model.
CREATE VIEW academic_slot AS
SELECT t.tcid,t.tid,t.cid,t.term_id,t.is_del,t.task_id,t.open_to_all,
       COALESCE(s.wid,t.wid) AS wid,COALESCE(s.schid,t.schid) AS schid,COALESCE(s.room,t.room) AS room,
       COALESCE(q.first_week,1) AS first_week,COALESCE(q.last_week,32) AS last_week,COALESCE(q.parity,0) AS parity
FROM tch_course t LEFT JOIN lesson_slot s ON t.tcid=s.tcid LEFT JOIN teaching_task q ON q.task_id=t.task_id;

CREATE VIEW overlapping_sections AS
SELECT a.term_id,a.tcid AS left_section,b.tcid AS right_section,a.wid,a.schid
FROM academic_slot a JOIN academic_slot b ON b.term_id=a.term_id AND a.tcid<>b.tcid
 AND a.wid=b.wid AND a.schid=b.schid AND a.is_del=0 AND b.is_del=0
 AND a.first_week<=b.last_week AND b.first_week<=a.last_week
 AND (a.parity=0 OR b.parity=0 OR a.parity=b.parity)
 AND (GREATEST(a.first_week,b.first_week)<LEAST(a.last_week,b.last_week)
   OR (a.parity=0 AND b.parity=0)
   OR MOD(GREATEST(a.first_week,b.first_week),2)=MOD(GREATEST(a.parity,b.parity),2));

INSERT INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
VALUES ('ac-sections','教学计划','academic',2,'academic,ac-sections,',109,'/academy/sections','',1);
INSERT IGNORE INTO sys_role_menu(role_id,menu_id)
SELECT r.id,m.id FROM sys_role r JOIN sys_menu m ON m.id IN ('academic','ac-sections')
WHERE r.name IN ('管理员') AND r.del_flag=0 AND m.del_flag=0;
