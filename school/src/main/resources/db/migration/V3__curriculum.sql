CREATE TABLE curriculum (
  plan_id INT AUTO_INCREMENT PRIMARY KEY,
  gid INT NOT NULL,
  edition INT NOT NULL,
  title VARCHAR(100) NOT NULL,
  min_credits DECIMAL(7,2) NOT NULL,
  term_limit DECIMAL(7,2) NOT NULL,
  pass_mark DECIMAL(5,2) NOT NULL,
  state VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
  created_by VARCHAR(100) NOT NULL,
  approved_by VARCHAR(100) NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE (gid,edition),
  FOREIGN KEY(gid) REFERENCES grade(gid)
);

CREATE TABLE curriculum_module (
  plan_id INT NOT NULL,
  module_name VARCHAR(50) NOT NULL,
  minimum DECIMAL(7,2) NOT NULL,
  PRIMARY KEY(plan_id,module_name),
  FOREIGN KEY(plan_id) REFERENCES curriculum(plan_id)
);

CREATE TABLE curriculum_course (
  plan_id INT NOT NULL,
  cid INT NOT NULL,
  module_name VARCHAR(50) NOT NULL,
  semester INT NOT NULL,
  required_course INT NOT NULL,
  planned_credit DECIMAL(9,2) NOT NULL,
  prerequisite INT NULL,
  substitute INT NULL,
  PRIMARY KEY(plan_id,cid),
  FOREIGN KEY(plan_id,module_name) REFERENCES curriculum_module(plan_id,module_name),
  FOREIGN KEY(cid) REFERENCES course(cid),
  FOREIGN KEY(prerequisite) REFERENCES course(cid),
  FOREIGN KEY(substitute) REFERENCES course(cid)
);

CREATE TABLE student_curriculum (
  sid INT PRIMARY KEY,
  plan_id INT NOT NULL,
  assigned_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY(sid) REFERENCES student(sid),
  FOREIGN KEY(plan_id) REFERENCES curriculum(plan_id)
);

CREATE TABLE curriculum_assignment (
  record_id BIGINT AUTO_INCREMENT PRIMARY KEY,
  sid INT NOT NULL,
  old_plan INT NULL,
  new_plan INT NOT NULL,
  actor VARCHAR(100) NOT NULL,
  reason VARCHAR(250) NOT NULL,
  assigned_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE credit_recognition (
  sid INT NOT NULL,
  cid INT NOT NULL,
  credits DECIMAL(7,2) NOT NULL,
  reason VARCHAR(500) NOT NULL,
  reviewer VARCHAR(100) NOT NULL,
  recognized_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY(sid,cid),
  FOREIGN KEY(sid) REFERENCES student(sid),
  FOREIGN KEY(cid) REFERENCES course(cid)
);

INSERT INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
VALUES ('academic','教学运行',NULL,1,'academic,',101,'','',1);

INSERT INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
VALUES ('ac-programs','培养方案','academic',2,'academic,ac-programs,',110,'/academy/programs','',1);
INSERT IGNORE INTO sys_role_menu(role_id,menu_id)
SELECT r.id,m.id FROM sys_role r JOIN sys_menu m ON m.id IN ('academic','ac-programs')
WHERE r.name IN ('管理员') AND r.del_flag=0 AND m.del_flag=0;

INSERT INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
VALUES ('ac-progress','我的学业','academic',2,'academic,ac-progress,',110,'/academy/progress','',1);
INSERT IGNORE INTO sys_role_menu(role_id,menu_id)
SELECT r.id,m.id FROM sys_role r JOIN sys_menu m ON m.id IN ('academic','ac-progress')
WHERE r.name IN ('学生') AND r.del_flag=0 AND m.del_flag=0;
