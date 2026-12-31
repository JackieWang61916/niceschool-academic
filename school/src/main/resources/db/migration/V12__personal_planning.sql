CREATE TABLE study_cart (
  term_id INT NOT NULL, sid INT NOT NULL, tcid INT NOT NULL,
  PRIMARY KEY(term_id,sid,tcid),
  FOREIGN KEY(term_id) REFERENCES academic_term(term_id),
  FOREIGN KEY(sid) REFERENCES student(sid),
  FOREIGN KEY(tcid) REFERENCES tch_course(tcid)
);
CREATE TABLE study_submission (
  sid INT NOT NULL,term_id INT NOT NULL,request_id VARCHAR(64) NOT NULL,
  choices TEXT NOT NULL, result VARCHAR(1000) NOT NULL,
  PRIMARY KEY(sid,term_id,request_id),
  FOREIGN KEY(sid) REFERENCES student(sid), FOREIGN KEY(term_id) REFERENCES academic_term(term_id)
);
INSERT INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
VALUES ('ac-planner','选课规划','academic',2,'academic,ac-planner,',98,'/academy/planner','',1);
INSERT INTO sys_role_menu(role_id,menu_id)
SELECT id,'ac-planner' FROM sys_role WHERE del_flag=0 AND name IN ('学生');
