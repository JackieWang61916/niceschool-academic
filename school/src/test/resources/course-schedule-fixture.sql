create table department (did int primary key, dname varchar(40), is_del int default 0);
create table grade (gid int primary key, gname varchar(40), is_del int default 0);
create table classinfo (classid int primary key, classname varchar(40), gid int references grade(gid), is_del int default 0);
create table teacher (tid int primary key, tchid varchar(20), tname varchar(40), tchstate int default 0, is_del int default 0);
create table weeks (wid int primary key, wname varchar(20));
create table schedule (schid int primary key, timeinterval varchar(20), schname varchar(20));
create table course_type (ctid int primary key, ctname varchar(20));
create table course (cid int auto_increment primary key, cname varchar(80), ccredit decimal(9,2), cperiod decimal(9,2),
                     cstate int, cselcount int, cmaxcount int, studytype varchar(10),
                     ctid int references course_type(ctid), did int references department(did), is_del int default 0);
create table tch_course (tcid int auto_increment primary key, tid int not null references teacher(tid),
                         cid int not null references course(cid), wid int not null references weeks(wid),
                         schid int not null references schedule(schid), gid int not null references grade(gid),
                         is_del int default 0);
create table tch_class (tcsid int auto_increment primary key, tid int not null references teacher(tid),
                        classid int not null references classinfo(classid), tcid int not null references tch_course(tcid),
                        is_del int default 0);
create table stu_course (scid int primary key, cid int, is_del int);

insert into department (did, dname) values (1, 'Sciences');
insert into grade (gid, gname) values (1, 'Grade 1'), (2, 'Grade 2');
insert into classinfo (classid, classname, gid) values (1, 'A', 1), (2, 'B', 1), (9, 'C', 1);
insert into teacher (tid, tchid, tname) values (10, 'T-001', 'Chen'), (20, 'T-002', 'Chen');
insert into weeks values (1, 'Monday'), (2, 'Tuesday');
insert into schedule values (1, 'Morning', 'First'), (2, 'Afternoon', 'Second');
insert into course_type values (1, 'Core');
insert into course (cid, cname, ccredit, cperiod, cstate, cselcount, cmaxcount, studytype, ctid, did)
values (30, 'Mathematics', 2, 30, 0, 99, 10, '选修', 1, 1), (31, 'Biology', 2, 30, 0, 0, 10, '选修', 1, 1);
insert into stu_course values (1, 30, 0), (2, 30, 1);
create table academic_term(term_id int primary key,name varchar(60),is_current int,starts_on date,ends_on date,
    enrollment_open int default 1,grading_open int default 1,survey_open int default 1);
insert into academic_term(term_id,name,is_current) values(1,'Test',1);
alter table stu_course add term_id int default 1;
alter table stu_course add tcid int;
alter table tch_course add term_id int default 1;
alter table tch_course add open_to_all int default 0;
alter table tch_course add room varchar(60);

alter table stu_course add sid int;
create table student(sid int primary key,classid int,stustate int,is_del int);
alter table course add edition int not null default 1;
alter table stu_course add edition int not null default 1;
create table course_version(cid int,edition int,title varchar(200),credit decimal(9,2),hours decimal(9,2),
    study_type varchar(20),primary key(cid,edition));
insert into course_version select cid,edition,cname,ccredit,cperiod,studytype from course;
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
create table seat_wait(tcid int, live int);
create table exam_session(tcid int, active int, exam_kind varchar(15));
create table choice_reservation(term_id int,cid int,pool_id int,round_id int,primary key(term_id,cid,pool_id));
create table study_permit(sid int, term_id int, tcid int, kind varchar(24), extra decimal(5,2), case_id int);
create table room_booking(id int,case_id int,term_id int,tid int,room varchar(60),week_no int,wid int,schid int);
create table lesson_adjustment(id int,tcid int);
