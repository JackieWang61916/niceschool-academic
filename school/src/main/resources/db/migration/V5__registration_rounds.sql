CREATE TABLE enrollment_round (
  round_id INT AUTO_INCREMENT PRIMARY KEY,
  term_id INT NOT NULL,
  title VARCHAR(80) NOT NULL,
  begins_at DATETIME NOT NULL,
  ends_at DATETIME NOT NULL,
  gid INT NULL,
  mid INT NULL,
  enabled INT NOT NULL DEFAULT 1,
  FOREIGN KEY(term_id) REFERENCES academic_term(term_id),
  FOREIGN KEY(gid) REFERENCES grade(gid),
  FOREIGN KEY(mid) REFERENCES major(mid)
);

CREATE TABLE seat_wait (
  ticket BIGINT AUTO_INCREMENT PRIMARY KEY,
  term_id INT NOT NULL,
  sid INT NOT NULL,
  cid INT NOT NULL,
  tcid INT NOT NULL,
  pool_id INT NOT NULL,
  state VARCHAR(18) NOT NULL DEFAULT 'WAITING',
  live INT DEFAULT 1,
  note VARCHAR(240) NOT NULL DEFAULT '',
  queued_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  resolved_at TIMESTAMP NULL,
  UNIQUE(term_id,sid,cid,live),
  CHECK ((state='WAITING' AND live=1 AND live IS NOT NULL) OR (state<>'WAITING' AND live IS NULL)),
  FOREIGN KEY(sid) REFERENCES student(sid),
  FOREIGN KEY(tcid) REFERENCES tch_course(tcid),
  FOREIGN KEY(term_id) REFERENCES academic_term(term_id),
  FOREIGN KEY(cid) REFERENCES course(cid)
);
CREATE INDEX idx_fifo_seat ON seat_wait(term_id,cid,pool_id,live,ticket);

CREATE TABLE enrollment_receipt (
  sid INT NOT NULL,
  term_id INT NOT NULL,
  nonce VARCHAR(64) NOT NULL,
  fingerprint VARCHAR(120) NOT NULL,
  outcome VARCHAR(200) NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY(sid,term_id,nonce)
);

INSERT INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
VALUES ('ac-rounds','选课轮次与名额','academic',2,'academic,ac-rounds,',106,'/academy/rounds','',1);
INSERT IGNORE INTO sys_role_menu(role_id,menu_id)
SELECT r.id,m.id FROM sys_role r JOIN sys_menu m ON m.id IN ('academic','ac-rounds')
WHERE r.name IN ('管理员') AND r.del_flag=0 AND m.del_flag=0;

INSERT INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
VALUES ('ac-waitlist','我的候补','academic',2,'academic,ac-waitlist,',107,'/academy/waitlist','',1);
INSERT IGNORE INTO sys_role_menu(role_id,menu_id)
SELECT r.id,m.id FROM sys_role r JOIN sys_menu m ON m.id IN ('academic','ac-waitlist')
WHERE r.name IN ('学生') AND r.del_flag=0 AND m.del_flag=0;
