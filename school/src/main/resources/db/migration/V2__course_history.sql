-- A version belongs to the catalog, an enrollment keeps its original version.
ALTER TABLE course ADD COLUMN edition INT NOT NULL DEFAULT 1;
ALTER TABLE stu_course ADD COLUMN edition INT NOT NULL DEFAULT 1,
  ADD COLUMN active_cid INT GENERATED ALWAYS AS (IF(is_del=0,cid,NULL)) STORED,
  ADD UNIQUE KEY uq_active_course(term_id,sid,active_cid);

CREATE TABLE course_version (
  cid INT NOT NULL,
  edition INT NOT NULL,
  title VARCHAR(200) NOT NULL,
  credit DECIMAL(9,2) NOT NULL,
  hours DECIMAL(9,2) NOT NULL,
  study_type VARCHAR(10) NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY(cid,edition),
  FOREIGN KEY(cid) REFERENCES course(cid) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO course_version(cid,edition,title,credit,hours,study_type)
SELECT cid,edition,cname,ccredit,cperiod,studytype FROM course;

CREATE INDEX idx_term_course_active ON stu_course(term_id,cid,is_del,sid);
