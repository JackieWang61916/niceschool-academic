CREATE TABLE choice_round (
  round_id INT AUTO_INCREMENT PRIMARY KEY, term_id INT NOT NULL, title VARCHAR(80) NOT NULL,
  strategy VARCHAR(16) NOT NULL, deadline DATETIME NOT NULL, max_wins INT NOT NULL,
  priority_grade INT, retake_first TINYINT NOT NULL, seed BIGINT NOT NULL,
  state VARCHAR(16) NOT NULL DEFAULT 'OPEN', revision INT NOT NULL DEFAULT 1,
  created_by VARCHAR(100) NOT NULL, created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY(term_id) REFERENCES academic_term(term_id), FOREIGN KEY(priority_grade) REFERENCES grade(gid),
  CHECK(max_wins BETWEEN 1 AND 5)
);
CREATE TABLE choice_offering (
  round_id INT NOT NULL, tcid INT NOT NULL, cid INT NOT NULL, pool_id INT NOT NULL,
  PRIMARY KEY(round_id,tcid), FOREIGN KEY(round_id) REFERENCES choice_round(round_id),
  FOREIGN KEY(tcid) REFERENCES tch_course(tcid), FOREIGN KEY(cid) REFERENCES course(cid)
);
CREATE TABLE choice_reservation (
  term_id INT NOT NULL, cid INT NOT NULL, pool_id INT NOT NULL, round_id INT NOT NULL,
  PRIMARY KEY(term_id,cid,pool_id), FOREIGN KEY(round_id) REFERENCES choice_round(round_id)
);
CREATE TABLE choice_vote (
  round_id INT NOT NULL, sid INT NOT NULL, tcid INT NOT NULL, rank_no INT NOT NULL,
  points INT NOT NULL, accept_wait TINYINT NOT NULL, outcome VARCHAR(20), reason VARCHAR(255),
  PRIMARY KEY(round_id,sid,tcid), UNIQUE(round_id,sid,rank_no), FOREIGN KEY(sid) REFERENCES student(sid),
  FOREIGN KEY(round_id,tcid) REFERENCES choice_offering(round_id,tcid),
  CHECK(points BETWEEN 0 AND 100 AND rank_no BETWEEN 1 AND 5)
);
CREATE TABLE choice_history (
  round_id INT NOT NULL,revision INT NOT NULL,actor VARCHAR(100) NOT NULL,
  action_name VARCHAR(20) NOT NULL, result LONGTEXT NOT NULL, recorded_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY(round_id,revision), FOREIGN KEY(round_id) REFERENCES choice_round(round_id)
);
INSERT INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
VALUES ('ac-allocation','志愿选课','academic',2,'academic,ac-allocation,',97,'/academy/allocation','',1);
INSERT INTO sys_role_menu(role_id,menu_id)
SELECT id,'ac-allocation' FROM sys_role WHERE del_flag=0 AND name IN ('管理员','学生');
