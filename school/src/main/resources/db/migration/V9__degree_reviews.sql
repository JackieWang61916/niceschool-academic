-- The v1 catalog uses utf8mb4_general_ci, whereas new MySQL 8 servers may default to 0900.
ALTER TABLE course_version CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE curriculum ADD COLUMN min_gpa DECIMAL(4,2) NOT NULL DEFAULT 0;

CREATE TABLE degree_review (
  review_id INT AUTO_INCREMENT PRIMARY KEY,
  sid INT NOT NULL,
  plan_id INT NULL,
  term_id INT NOT NULL,
  eligible INT NOT NULL,
  risk_count INT NOT NULL,
  earned DECIMAL(9,2) NOT NULL,
  average_point DECIMAL(4,2) NULL,
  evidence LONGTEXT NOT NULL,
  state VARCHAR(16) NOT NULL,
  created_by VARCHAR(100) NOT NULL,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  decided_by VARCHAR(100) NULL,
  decision_note VARCHAR(300) NULL,
  decided_at TIMESTAMP NULL,
  archived_at TIMESTAMP NULL,
  archived_by VARCHAR(100) NULL,
  archive_note VARCHAR(300) NULL,
  revision INT NOT NULL DEFAULT 1,
  FOREIGN KEY(sid) REFERENCES student(sid),
  FOREIGN KEY(plan_id) REFERENCES curriculum(plan_id),
  FOREIGN KEY(term_id) REFERENCES academic_term(term_id)
);
CREATE INDEX idx_degree_subject ON degree_review(sid,review_id);
CREATE INDEX idx_degree_state ON degree_review(state,review_id);

CREATE VIEW published_attempt AS
SELECT sc.sid,sc.scid,sc.term_id,sc.cid,sc.tcid,marks.score,marks.revision,marks.record_id,marks.source_type,
       coalesce(v.credit,c.ccredit) AS credit,coalesce(v.title,c.cname) AS title
FROM (
    SELECT e.sid,e.scid,e.sumexam AS score,e.grade_version AS revision,
           e.seid AS record_id,'COURSE' AS source_type
    FROM stu_exam e WHERE e.is_del=0 AND e.publication='PUBLISHED' AND e.sumexam IS NOT NULL
    UNION ALL
    SELECT x.sid,x.scid,x.score,x.revision,x.exam_id,e.exam_kind
    FROM exam_seat x JOIN exam_session e ON e.exam_id=x.exam_id AND e.active=1
    WHERE x.publication='PUBLISHED' AND x.score IS NOT NULL
) marks JOIN stu_course sc ON sc.scid=marks.scid AND sc.sid=marks.sid
JOIN course c ON c.cid=sc.cid LEFT JOIN course_version v ON v.cid=sc.cid AND v.edition=sc.edition
WHERE sc.is_del=0;

INSERT INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
VALUES ('ac-graduation','毕业审核','academic',2,'academic,ac-graduation,',101,'/academy/graduation','',1);
INSERT IGNORE INTO sys_role_menu(role_id,menu_id)
SELECT r.id,m.id FROM sys_role r JOIN sys_menu m ON m.id IN ('academic','ac-graduation')
WHERE r.name IN ('管理员') AND r.del_flag=0 AND m.del_flag=0;

INSERT INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
VALUES ('ac-insights','教学分析','academic',2,'academic,ac-insights,',100,'/academy/insights','',1);
INSERT IGNORE INTO sys_role_menu(role_id,menu_id)
SELECT r.id,m.id FROM sys_role r JOIN sys_menu m ON m.id IN ('academic','ac-insights')
WHERE r.name IN ('管理员','教师','学生') AND r.del_flag=0 AND m.del_flag=0;
