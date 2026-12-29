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
