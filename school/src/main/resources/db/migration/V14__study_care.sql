CREATE TABLE study_care (
  sid INT NOT NULL,term_id INT NOT NULL,revision INT NOT NULL,
  state VARCHAR(16) NOT NULL, due DATE, PRIMARY KEY(sid,term_id),
  FOREIGN KEY(sid) REFERENCES student(sid), FOREIGN KEY(term_id) REFERENCES academic_term(term_id)
);
CREATE TABLE care_event (
  event_id BIGINT AUTO_INCREMENT PRIMARY KEY,sid INT NOT NULL,term_id INT NOT NULL,
  revision INT NOT NULL,state VARCHAR(16) NOT NULL,message VARCHAR(500) NOT NULL,due DATE,
  actor VARCHAR(100) NOT NULL,created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  UNIQUE(sid,term_id,revision), FOREIGN KEY(sid,term_id) REFERENCES study_care(sid,term_id)
);
CREATE TABLE care_threshold (
  term_id INT NOT NULL,gid INT NOT NULL,credit_floor DECIMAL(7,2) NOT NULL,
  PRIMARY KEY(term_id,gid), FOREIGN KEY(gid) REFERENCES grade(gid), FOREIGN KEY(term_id) REFERENCES academic_term(term_id)
);
INSERT INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
VALUES ('ac-care','学业规划与帮扶','academic',2,'academic,ac-care,',96,'/academy/care','',1);
INSERT INTO sys_role_menu(role_id,menu_id)
SELECT id,'ac-care' FROM sys_role WHERE del_flag=0 AND name IN ('学生','教师','管理员');
