create table student (sid int primary key, stuid varchar(20), classid int, sname varchar(40), entertime date, is_del int);
create table course (cid int primary key, cname varchar(40), cselcount int, cmaxcount int, cstate int, is_del int,
                     ctid int, ccredit int, cperiod int, studytype varchar(20));
create table course_type (ctid int primary key, ctname varchar(40));
create table classinfo (classid int primary key, classname varchar(40), gid int default 1,
                        ccount int default 0, is_del int default 0);
create table grade (gid int primary key, gname varchar(40), mid int, gcount int default 0, is_del int default 0);
create table major (mid int primary key, did int, mcount int default 0, is_del int default 0);
create table department (did int primary key, dcount int default 0, is_del int default 0);
create table sys_role (id varchar(36) primary key, name varchar(40), del_flag boolean default false);
create table sys_user (
    id varchar(36) primary key, login_name varchar(40), nick_name varchar(40), tel varchar(40), email varchar(60),
    password varchar(80), salt varchar(40), locked boolean, is_admin boolean, del_flag boolean default false,
    create_date timestamp, update_date timestamp, create_by varchar(36), update_by varchar(36), remarks varchar(255), icon varchar(255)
);
create table sys_user_role (user_id varchar(36), role_id varchar(36), primary key(user_id, role_id));
create table school_account_sequence (
    role_name varchar(20) not null,
    sequence_year char(4) not null,
    next_value int not null,
    primary key(role_name, sequence_year)
);
create table teacher (tid int primary key, tchid varchar(20), tname varchar(40), is_del int);
create table tch_course (tcid int primary key, tid int, cid int, is_del int);
create table tch_class (tcid int, tid int, classid int, is_del int);
create table stu_course (scid int auto_increment primary key, sid int, cid int, is_del int);
create table stu_exam (seid int auto_increment primary key, sid int, scid int, normalexam decimal(9,2),
                       testexam decimal(9,2), sumexam decimal(9,2), stime int, studynature int, is_del int);
create table tch_exam (teid int primary key, tid int, exam decimal(9,2), pcount int, tetime date, semester int, is_del int);

insert into course_type values (1, 'Common');
insert into classinfo (classid, classname) values (1, 'A'), (2, 'B');
insert into student values (10, 'S001', 1, 'Student A', '2020-09-01', 0),
                           (11, 'S002', 2, 'Student B', '2020-09-01', 0);
insert into teacher values (20, 'T001', 'Teacher A', 0), (21, 'T002', 'Teacher B', 0);
insert into course values (30, 'English', 2, 10, 0, 0, 1, 2, 30, 'Elective'),
                          (31, 'History', 0, 1, 0, 0, 1, 2, 30, 'Elective'),
                          (32, 'Geography', 0, 1, 0, 0, 1, 2, 30, 'Elective');
insert into tch_course values (40, 20, 30, 0), (41, 21, 30, 0), (42, 20, 31, 0), (43, 21, 32, 0);
insert into tch_class values (40, 20, 1, 0), (41, 21, 2, 0), (42, 20, 2, 0), (43, 21, 1, 0);
insert into stu_course (scid, sid, cid, is_del) values (50, 10, 30, 0), (51, 11, 30, 0);
insert into stu_exam (seid, sid, scid, normalexam, testexam, sumexam, stime, studynature, is_del)
values (60, 10, 50, 80, 80, 80, 1, 0, 0), (61, 11, 51, 75, 75, 75, 1, 0, 0);
insert into tch_exam values (70, 20, 20, 1, '2020-09-01', 1, 0), (71, 21, 10, 1, '2020-09-01', 1, 0);
alter table student add sgender varchar(20);
alter table student add sbirthday date;
alter table student add pid int;
alter table student add snation varchar(20);
alter table student add scardid varchar(30);
alter table student add sphone varchar(20);
alter table student add saddress varchar(70);
alter table teacher add tgender varchar(20);
alter table teacher add tbirthday date;
alter table teacher add pid int;
alter table teacher add tnation varchar(20);
alter table teacher add tcardid varchar(30);
alter table teacher add tphone varchar(20);
alter table teacher add taddress varchar(70);
alter table teacher add entertime date;
alter table course add did int;
insert into grade (gid, gname, mid) values (1, '2026级', 1);
insert into major (mid, did) values (1, 1);
insert into department (did) values (1);
insert into sys_role (id, name) values ('students', '学生'), ('teachers', '教师');
insert into course (cid, cname, cselcount, cmaxcount, cstate, is_del, ctid, studytype, did)
values (33, 'Required', 0, 5, 0, 0, 1, '必修', 1);
alter table student add stustate int default 0;
alter table student add leavetime date;
alter table teacher add tchstate int default 0;
alter table teacher add leavetime date;
create table dropout (drid int auto_increment primary key, drreason varchar(80), sid int);
create table evaluate_record (stuid varchar(20), tchid varchar(20), is_del int);
alter table major add mname varchar(30);
alter table department add dname varchar(30);
update major set mname='Science' where mid=1;
insert into major (mid, did, mname) values (2, 1, 'Arts');
create table academic_term(term_id int primary key,name varchar(60),is_current int,starts_on date,ends_on date,
    enrollment_open int default 1,grading_open int default 1,survey_open int default 1);
insert into academic_term(term_id,name,is_current) values(1,'Test',1);
alter table stu_course add term_id int default 1;
alter table stu_course add tcid int;
alter table tch_course add term_id int default 1;
alter table tch_course add open_to_all int default 0;
alter table tch_course add room varchar(60);

alter table tch_course add wid int default 1;
alter table tch_course add schid int default 1;
update tch_course set open_to_all=1, wid=2 where cid=31;
update tch_course set wid=3 where cid=32;
update stu_course set tcid=40 where scid=50;
update stu_course set tcid=41 where scid=51;
CREATE TABLE grade_draft (
  term_id int NOT NULL, tcid int NOT NULL, scid int NOT NULL, stime int NOT NULL, tid int NOT NULL,
  normal_text varchar(32) NOT NULL, exam_text varchar(32) NOT NULL, weight int NULL,
  revision int NOT NULL, updated_at timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (term_id, tcid, scid, stime, tid)
);

CREATE TABLE grade_history (
  change_id bigint NOT NULL AUTO_INCREMENT, term_id int NOT NULL, scid int NOT NULL, seid int NOT NULL,
  actor varchar(100) NOT NULL, action_name varchar(40) NOT NULL, reason varchar(500),
  from_stime int, from_normal decimal(9,2), from_exam decimal(9,2), from_total decimal(9,2),
  to_stime int, to_normal decimal(9,2), to_exam decimal(9,2), to_total decimal(9,2),
  created_at timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (change_id)
);
CREATE TABLE activity_log (
  event_id bigint NOT NULL AUTO_INCREMENT, actor varchar(100) NOT NULL,
  action_name varchar(80) NOT NULL, resource_key varchar(100), outcome varchar(24) NOT NULL,
  occurred_at timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (event_id)
);

CREATE TABLE user_notice (
  notice_id bigint NOT NULL AUTO_INCREMENT, user_id varchar(36), role_name varchar(40),
  title varchar(200) NOT NULL, destination varchar(180), created_at timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (notice_id)
);

CREATE TABLE notice_read (
  user_id varchar(36) NOT NULL, notice_id bigint NOT NULL, read_at timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (user_id, notice_id),
  CONSTRAINT fk_notice_read FOREIGN KEY (notice_id) REFERENCES user_notice(notice_id) ON DELETE CASCADE
);
alter table stu_exam add publication varchar(16) not null default 'PUBLISHED';
alter table stu_exam add grade_version int not null default 1;
alter table stu_exam add review_note varchar(500);
alter table tch_exam add term_id int default 1;
alter table evaluate_record add term_id int default 1;
alter table academic_term add revision int default 1;
CREATE TABLE grade_correction (
  seid int NOT NULL PRIMARY KEY, requested_by varchar(100) NOT NULL, reason varchar(500) NOT NULL,
  new_stime int NOT NULL, new_normal decimal(9,2) NOT NULL, new_exam decimal(9,2) NOT NULL,
  new_total decimal(9,2) NOT NULL, requested_at timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_correction_grade FOREIGN KEY (seid) REFERENCES stu_exam(seid)
);
alter table course add edition int not null default 1;
alter table stu_course add edition int not null default 1;
create table course_version(cid int,edition int,title varchar(200),credit decimal(9,2),hours decimal(9,2),
    study_type varchar(20),primary key(cid,edition));
insert into course_version select cid,edition,cname,ccredit,cperiod,studytype from course;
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
create table teaching_room(name varchar(60) primary key,enabled int default 1);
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
ALTER TABLE curriculum ADD COLUMN gpa_scale INT NOT NULL DEFAULT 4;
ALTER TABLE curriculum ADD COLUMN repeat_rule VARCHAR(16) NOT NULL DEFAULT 'BEST';

CREATE TABLE exam_session (
  exam_id INT AUTO_INCREMENT PRIMARY KEY,
  term_id INT NOT NULL,
  tcid INT NOT NULL,
  exam_kind VARCHAR(15) NOT NULL,
  begins_at DATETIME NOT NULL,
  ends_at DATETIME NOT NULL,
  active INT DEFAULT 1,
  created_by VARCHAR(100) NOT NULL,
  UNIQUE (tcid,exam_kind,active),
  FOREIGN KEY(tcid) REFERENCES tch_course(tcid),
  FOREIGN KEY(term_id) REFERENCES academic_term(term_id)
);
CREATE INDEX idx_exam_time ON exam_session(active,begins_at,ends_at);
CREATE TABLE exam_hall (
  exam_id INT NOT NULL,
  room VARCHAR(60) NOT NULL,
  proctor INT NOT NULL,
  PRIMARY KEY(exam_id,room),
  UNIQUE(exam_id,proctor),
  FOREIGN KEY(exam_id) REFERENCES exam_session(exam_id),
  FOREIGN KEY(proctor) REFERENCES teacher(tid)
);
CREATE TABLE exam_seat (
  exam_id INT NOT NULL,
  sid INT NOT NULL,
  scid INT NOT NULL,
  room VARCHAR(60) NOT NULL,
  seat_no INT NOT NULL,
  attendance VARCHAR(16) NOT NULL DEFAULT 'ASSIGNED',
  score DECIMAL(5,2) NULL,
  publication VARCHAR(16) NOT NULL DEFAULT 'EMPTY',
  revision INT NOT NULL DEFAULT 1,
  feedback VARCHAR(300) NULL,
  PRIMARY KEY(exam_id,sid),
  UNIQUE(exam_id,room,seat_no),
  FOREIGN KEY(exam_id,room) REFERENCES exam_hall(exam_id,room),
  FOREIGN KEY(sid) REFERENCES student(sid)
);
CREATE INDEX idx_exam_student ON exam_seat(sid,publication,exam_id);
CREATE INDEX idx_exam_enrollment ON exam_seat(scid,exam_id);
CREATE TABLE exam_change (
  change_id BIGINT AUTO_INCREMENT PRIMARY KEY,
  exam_id INT NOT NULL,
  sid INT NOT NULL,
  actor VARCHAR(100) NOT NULL,
  action_name VARCHAR(30) NOT NULL,
  score DECIMAL(5,2) NULL,
  reason VARCHAR(300) NULL,
  changed_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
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
create table choice_reservation(term_id int,cid int,pool_id int,round_id int,primary key(term_id,cid,pool_id));
create table study_permit(sid int, term_id int, tcid int, kind varchar(24), extra decimal(5,2), case_id int);
create table room_booking(id int,case_id int,term_id int,tid int,room varchar(60),week_no int,wid int,schid int);
create table lesson_adjustment(id int,tcid int);
