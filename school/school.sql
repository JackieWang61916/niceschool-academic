-- MySQL 8 · 仅在空库使用。保留业务表和索引，不导入旧数据库中的人员、成绩或账号。
SET NAMES utf8mb4;

CREATE TABLE `school_account_sequence` (
  `role_name` varchar(20) NOT NULL,
  `sequence_year` char(4) NOT NULL,
  `next_value` int NOT NULL,
  PRIMARY KEY (`role_name`, `sequence_year`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `department` (
  `did` int NOT NULL AUTO_INCREMENT,
  `dname` varchar(50) NOT NULL,
  `dcount` int NOT NULL DEFAULT 0,
  `is_del` int NOT NULL DEFAULT 0,
  PRIMARY KEY (`did`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `major` (
  `mid` int NOT NULL AUTO_INCREMENT,
  `mname` varchar(50) NOT NULL,
  `mcount` int NOT NULL DEFAULT 0,
  `did` int NOT NULL,
  `is_del` int NOT NULL DEFAULT 0,
  PRIMARY KEY (`mid`),
  INDEX `did`(`did`),
  CONSTRAINT `major_ibfk_1` FOREIGN KEY (`did`) REFERENCES `department` (`did`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `grade` (
  `gid` int NOT NULL AUTO_INCREMENT,
  `gname` varchar(20) NOT NULL,
  `gcount` int UNSIGNED ZEROFILL NOT NULL DEFAULT 00000,
  `mid` int NOT NULL,
  `is_del` int NOT NULL DEFAULT 0,
  PRIMARY KEY (`gid`),
  INDEX `mid`(`mid`),
  CONSTRAINT `grade_ibfk_1` FOREIGN KEY (`mid`) REFERENCES `major` (`mid`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `classinfo` (
  `classid` int NOT NULL AUTO_INCREMENT,
  `classname` varchar(50) NOT NULL,
  `begintime` date NULL DEFAULT NULL,
  `endtime` date NULL DEFAULT NULL,
  `ccount` int NOT NULL DEFAULT 0,
  `gid` int NOT NULL,
  `is_del` int NOT NULL DEFAULT 0,
  PRIMARY KEY (`classid`),
  INDEX `gid`(`gid`),
  CONSTRAINT `classinfo_ibfk_1` FOREIGN KEY (`gid`) REFERENCES `grade` (`gid`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `politics_type` (
  `pid` int NOT NULL AUTO_INCREMENT,
  `pname` varchar(50) NOT NULL,
  PRIMARY KEY (`pid`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `student` (
  `sid` int NOT NULL AUTO_INCREMENT,
  `stuid` varchar(20) NOT NULL,
  `sname` varchar(20) NOT NULL,
  `sgender` varchar(20) NOT NULL,
  `sbirthday` date NOT NULL,
  `pid` int NOT NULL,
  `snation` varchar(50) NOT NULL,
  `scardid` varchar(50) NOT NULL,
  `sphone` varchar(50) NOT NULL,
  `saddress` varchar(200) NOT NULL,
  `entertime` date NOT NULL,
  `leavetime` date NULL DEFAULT NULL,
  `stustate` int NOT NULL DEFAULT 0,
  `classid` int NOT NULL,
  `is_del` int NOT NULL DEFAULT 0,
  PRIMARY KEY (`sid`),
  INDEX `idx_student_number_active`(`stuid`, `is_del`),
  INDEX `idx_student_number_active_state`(`stuid`, `is_del`, `stustate`),
  INDEX `idx_student_class_active`(`classid`, `is_del`),
  INDEX `pid`(`pid`),
  INDEX `classid`(`classid`),
  CONSTRAINT `student_ibfk_1` FOREIGN KEY (`pid`) REFERENCES `politics_type` (`pid`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `student_ibfk_2` FOREIGN KEY (`classid`) REFERENCES `classinfo` (`classid`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `teacher` (
  `tid` int NOT NULL AUTO_INCREMENT,
  `tchid` varchar(20) NOT NULL,
  `tname` varchar(20) NOT NULL,
  `tgender` varchar(20) NOT NULL,
  `tbirthday` date NOT NULL,
  `pid` int NOT NULL,
  `tnation` varchar(50) NOT NULL,
  `tcardid` varchar(50) NOT NULL,
  `tphone` varchar(50) NOT NULL,
  `taddress` varchar(200) NOT NULL,
  `entertime` date NOT NULL,
  `leavetime` date NULL DEFAULT NULL,
  `tchstate` int NOT NULL DEFAULT 0,
  `is_del` int NOT NULL DEFAULT 0,
  PRIMARY KEY (`tid`),
  INDEX `idx_teacher_number_active`(`tchid`, `is_del`),
  INDEX `pid`(`pid`),
  CONSTRAINT `teacher_ibfk_1` FOREIGN KEY (`pid`) REFERENCES `politics_type` (`pid`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `course_type` (
  `ctid` int NOT NULL AUTO_INCREMENT,
  `ctname` varchar(100) NOT NULL,
  PRIMARY KEY (`ctid`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `course` (
  `cid` int NOT NULL AUTO_INCREMENT,
  `cname` varchar(200) NOT NULL,
  `ccredit` decimal(9, 2) NOT NULL,
  `cperiod` decimal(9, 2) NOT NULL,
  `cstate` int NOT NULL DEFAULT 0,
  `cselcount` int NOT NULL DEFAULT 0,
  `cmaxcount` int NOT NULL DEFAULT 0,
  `studytype` varchar(10) NOT NULL,
  `ctid` int NOT NULL,
  `did` int NOT NULL,
  `is_del` int NOT NULL DEFAULT 0,
  PRIMARY KEY (`cid`),
  INDEX `idx_course_active_state`(`is_del`, `cstate`, `cid`),
  INDEX `ctid`(`ctid`),
  INDEX `did`(`did`),
  CONSTRAINT `course_ibfk_1` FOREIGN KEY (`ctid`) REFERENCES `course_type` (`ctid`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `course_ibfk_2` FOREIGN KEY (`did`) REFERENCES `department` (`did`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `weeks` (
  `wid` int NOT NULL AUTO_INCREMENT,
  `wname` varchar(20) NOT NULL,
  `walias` varchar(20) NOT NULL,
  PRIMARY KEY (`wid`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `schedule` (
  `schid` int NOT NULL AUTO_INCREMENT,
  `timeinterval` varchar(100) NOT NULL,
  `schname` varchar(100) NOT NULL,
  `summer` varchar(100) NOT NULL,
  `winter` varchar(100) NOT NULL,
  PRIMARY KEY (`schid`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `stu_course` (
  tcid int NULL,
  term_id int NOT NULL DEFAULT 1,
  `scid` int NOT NULL AUTO_INCREMENT,
  `sid` int NOT NULL,
  `cid` int NOT NULL,
  `is_del` int NOT NULL DEFAULT 0,
  INDEX idx_sc_section (term_id,tcid,is_del,sid),
  INDEX idx_sc_student_term (sid,term_id,is_del,cid),
  PRIMARY KEY (`scid`),
  INDEX `idx_enrollment_course_active`(`cid`, `is_del`),
  INDEX `idx_enrollment_student_active_course`(`sid`, `is_del`, `cid`),
  INDEX `sid`(`sid`),
  INDEX `cid`(`cid`),
  CONSTRAINT `stu_course_ibfk_1` FOREIGN KEY (`sid`) REFERENCES `student` (`sid`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `stu_course_ibfk_2` FOREIGN KEY (`cid`) REFERENCES `course` (`cid`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `stu_exam` (
  review_note varchar(500) NULL,
  grade_version int NOT NULL DEFAULT 1,
  publication varchar(16) NOT NULL DEFAULT 'PUBLISHED',
  `seid` int NOT NULL AUTO_INCREMENT,
  `sid` int NOT NULL,
  `scid` int NOT NULL,
  `normalexam` decimal(9, 2) NULL DEFAULT NULL,
  `testexam` decimal(9, 2) NULL DEFAULT NULL,
  `sumexam` decimal(9, 2) NULL DEFAULT NULL,
  `stime` int NOT NULL,
  `studynature` int NOT NULL,
  `is_del` int NOT NULL DEFAULT 0,
  INDEX idx_publication (publication,is_del,seid),
  PRIMARY KEY (`seid`),
  INDEX `idx_exam_enrollment_term_active`(`scid`, `stime`, `is_del`),
  INDEX `sid`(`sid`),
  INDEX `scid`(`scid`),
  CONSTRAINT `stu_exam_ibfk_1` FOREIGN KEY (`sid`) REFERENCES `student` (`sid`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `stu_exam_ibfk_2` FOREIGN KEY (`scid`) REFERENCES `stu_course` (`scid`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `dropout` (
  `drid` int NOT NULL AUTO_INCREMENT,
  `drreason` longtext NOT NULL,
  `sid` int NULL DEFAULT NULL,
  PRIMARY KEY (`drid`),
  INDEX `sid`(`sid`),
  CONSTRAINT `dropout_ibfk_1` FOREIGN KEY (`sid`) REFERENCES `student` (`sid`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `tch_course` (
  room varchar(60) NULL,
  open_to_all tinyint NOT NULL DEFAULT 0,
  term_id int NOT NULL DEFAULT 1,
  `tcid` int NOT NULL AUTO_INCREMENT,
  `tid` int NOT NULL,
  `cid` int NOT NULL,
  `wid` int NOT NULL,
  `schid` int NOT NULL,
  `gid` int NOT NULL,
  `is_del` int NOT NULL DEFAULT 0,
  INDEX idx_tc_time (term_id,wid,schid,is_del),
  INDEX idx_tc_room (term_id,room,wid,schid,is_del),
  PRIMARY KEY (`tcid`),
  INDEX `idx_teaching_course_active_slot`(`cid`, `is_del`, `wid`, `schid`),
  INDEX `tid`(`tid`),
  INDEX `cid`(`cid`),
  INDEX `wid`(`wid`),
  INDEX `schid`(`schid`),
  INDEX `gid`(`gid`),
  CONSTRAINT `tch_course_ibfk_1` FOREIGN KEY (`tid`) REFERENCES `teacher` (`tid`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `tch_course_ibfk_2` FOREIGN KEY (`cid`) REFERENCES `course` (`cid`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `tch_course_ibfk_3` FOREIGN KEY (`wid`) REFERENCES `weeks` (`wid`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `tch_course_ibfk_4` FOREIGN KEY (`schid`) REFERENCES `schedule` (`schid`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `tch_course_ibfk_5` FOREIGN KEY (`gid`) REFERENCES `grade` (`gid`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `tch_class` (
  `tcsid` int NOT NULL AUTO_INCREMENT,
  `tid` int NOT NULL,
  `classid` int NOT NULL,
  `tcid` int NOT NULL,
  `is_del` int NOT NULL DEFAULT 0,
  PRIMARY KEY (`tcsid`),
  INDEX `idx_class_active_assignment_teacher`(`classid`, `is_del`, `tcid`, `tid`),
  INDEX `idx_class_assignment_course_teacher`(`tcid`, `tid`, `classid`, `is_del`),
  INDEX `tid`(`tid`),
  INDEX `classid`(`classid`),
  INDEX `tch_class_ibfk_3`(`tcid`),
  CONSTRAINT `tch_class_ibfk_1` FOREIGN KEY (`tid`) REFERENCES `teacher` (`tid`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `tch_class_ibfk_2` FOREIGN KEY (`classid`) REFERENCES `classinfo` (`classid`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `tch_class_ibfk_3` FOREIGN KEY (`tcid`) REFERENCES `tch_course` (`tcid`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `tch_exam` (
  term_id int NOT NULL DEFAULT 1,
  `teid` int NOT NULL AUTO_INCREMENT,
  `tid` int NOT NULL,
  `exam` decimal(9, 2) NULL DEFAULT NULL,
  `pcount` int NULL DEFAULT NULL,
  `tetime` date NOT NULL,
  `semester` int NOT NULL,
  `is_del` int NOT NULL DEFAULT 0,
  INDEX idx_survey_term (term_id,tid,is_del),
  PRIMARY KEY (`teid`),
  INDEX `tid`(`tid`),
  CONSTRAINT `tch_exam_ibfk_1` FOREIGN KEY (`tid`) REFERENCES `teacher` (`tid`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `evaluate_list` (
  `elid` int NOT NULL AUTO_INCREMENT,
  `elcontent` varchar(500) NOT NULL,
  PRIMARY KEY (`elid`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `evaluate_record` (
  term_id int NOT NULL DEFAULT 1,
  `erid` int NOT NULL AUTO_INCREMENT,
  `stuid` varchar(20) NOT NULL,
  `tchid` varchar(20) NOT NULL,
  `erexam` int NOT NULL,
  `is_del` int NOT NULL DEFAULT 0,
  INDEX idx_ev_term (term_id,stuid,tchid,is_del),
  PRIMARY KEY (`erid`),
  INDEX `idx_evaluation_student_teacher_active`(`stuid`, `tchid`, `is_del`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `evaluatelistinfo` (
  term_id int NOT NULL DEFAULT 1,
  `eid` int NOT NULL AUTO_INCREMENT,
  `etitle` text NOT NULL,
  `econtent` longtext NOT NULL,
  `eauthor` varchar(100) NOT NULL,
  `etime` datetime NULL DEFAULT CURRENT_TIMESTAMP,
  `eimg` varchar(500) NULL DEFAULT NULL,
  INDEX idx_feedback_term (term_id,eid),
  PRIMARY KEY (`eid`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `newsinfo` (
  `nid` int NOT NULL AUTO_INCREMENT,
  `ntitle` text NOT NULL,
  `ncontent` longtext NOT NULL,
  `nauthor` varchar(100) NOT NULL,
  `ntime` datetime NULL DEFAULT CURRENT_TIMESTAMP,
  `nimg` varchar(500) NULL DEFAULT NULL,
  PRIMARY KEY (`nid`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `sys_menu` (
  `id` varchar(36) NOT NULL,
  `name` varchar(40) NULL DEFAULT NULL COMMENT '菜单名称',
  `parent_id` varchar(36) NULL DEFAULT NULL COMMENT '父菜单',
  `level` bigint NULL DEFAULT NULL COMMENT '菜单层级',
  `parent_ids` varchar(2000) NULL DEFAULT NULL COMMENT '父菜单联集',
  `sort` smallint NULL DEFAULT NULL COMMENT '排序',
  `href` varchar(2000) NULL DEFAULT NULL COMMENT '链接地址',
  `target` varchar(20) NULL DEFAULT NULL COMMENT '打开方式',
  `icon` varchar(100) NULL DEFAULT NULL COMMENT '菜单图标',
  `bg_color` varchar(255) NULL DEFAULT NULL COMMENT '显示背景色',
  `is_show` tinyint NULL DEFAULT NULL COMMENT '是否显示',
  `permission` varchar(200) NULL DEFAULT NULL COMMENT '权限标识',
  `create_by` varchar(36) NULL DEFAULT NULL,
  `create_date` datetime NULL DEFAULT NULL,
  `update_by` varchar(36) NULL DEFAULT NULL,
  `update_date` datetime NULL DEFAULT NULL,
  `remarks` varchar(255) NULL DEFAULT NULL,
  `del_flag` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  INDEX `idx_menu_visibility`(`del_flag`, `parent_id`, `is_show`, `sort`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `sys_role` (
  `id` varchar(36) NOT NULL,
  `name` varchar(40) NULL DEFAULT NULL COMMENT '角色名称',
  `create_date` datetime NULL DEFAULT NULL,
  `create_by` varchar(36) NULL DEFAULT NULL,
  `update_date` datetime NULL DEFAULT NULL,
  `update_by` varchar(36) NULL DEFAULT NULL,
  `remarks` varchar(255) NULL DEFAULT NULL,
  `del_flag` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `sys_role_menu` (
  `role_id` varchar(36) NOT NULL,
  `menu_id` varchar(36) NOT NULL,
  PRIMARY KEY (`role_id`, `menu_id`),
  INDEX `idx_role_menu_menu_role`(`menu_id`, `role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `sys_user` (
  `id` varchar(36) NOT NULL COMMENT '用户ID',
  `login_name` varchar(36) NULL DEFAULT NULL COMMENT '登录名',
  `nick_name` varchar(40) NULL DEFAULT NULL COMMENT '昵称',
  `icon` varchar(2000) NULL DEFAULT NULL,
  `password` varchar(40) NULL DEFAULT NULL COMMENT '密码',
  `salt` varchar(40) NULL DEFAULT NULL COMMENT 'shiro加密盐',
  `tel` varchar(11) NULL DEFAULT NULL COMMENT '手机号码',
  `email` varchar(200) NULL DEFAULT NULL COMMENT '邮箱地址',
  `locked` tinyint NULL DEFAULT NULL COMMENT '是否锁定',
  `create_date` datetime NULL DEFAULT NULL,
  `create_by` varchar(36) NULL DEFAULT NULL,
  `update_date` datetime NULL DEFAULT NULL,
  `update_by` varchar(36) NULL DEFAULT NULL,
  `remarks` varchar(255) NULL DEFAULT NULL,
  `del_flag` tinyint NOT NULL DEFAULT 0,
  `is_admin` tinyint NULL DEFAULT NULL,
  PRIMARY KEY (`id`),
  INDEX `idx_user_login_name`(`login_name`),
  INDEX `idx_user_tel`(`tel`),
  INDEX `idx_user_email`(`email`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `sys_user_role` (
  `user_id` varchar(36) NOT NULL,
  `role_id` varchar(36) NOT NULL,
  PRIMARY KEY (`user_id`, `role_id`),
  INDEX `idx_user_role_role_user`(`role_id`, `user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

INSERT INTO `course_type` VALUES (1, '专业必修课');
INSERT INTO `course_type` VALUES (2, '通识教育核心课');
INSERT INTO `course_type` VALUES (3, '通识教育选修课');
INSERT INTO `course_type` VALUES (4, '专业选修课');

INSERT INTO `weeks` VALUES (1, '星期一', '周一');
INSERT INTO `weeks` VALUES (2, '星期二', '周二');
INSERT INTO `weeks` VALUES (3, '星期三', '周三');
INSERT INTO `weeks` VALUES (4, '星期四', '周四');
INSERT INTO `weeks` VALUES (5, '星期五', '周五');
INSERT INTO `weeks` VALUES (6, '星期六', '周六');
INSERT INTO `weeks` VALUES (7, '星期日', '周日');

INSERT INTO `schedule` VALUES (1, '上午', '第一节', '8:00-8:45', '8:00-8:45');
INSERT INTO `schedule` VALUES (2, '上午', '第二节', '8:50-9:35', '8:50-9:35');
INSERT INTO `schedule` VALUES (3, '上午', '第三节', '9:50-10:35', '9:50-10:35');
INSERT INTO `schedule` VALUES (4, '上午', '第四节', '10:40-11:25', '10:40-11:25');
INSERT INTO `schedule` VALUES (5, '上午', '第五节', '11:30-12:15', '11:30-12:15');
INSERT INTO `schedule` VALUES (6, '下午', '第六节', '14:00-14:45', '14:00-14:45');
INSERT INTO `schedule` VALUES (7, '下午', '第七节', '14:50-15:35', '14:50-15:35');
INSERT INTO `schedule` VALUES (8, '下午', '第八节', '15:50-16:35', '15:50-16:35');
INSERT INTO `schedule` VALUES (9, '下午', '第九节', '16:40-17:25', '16:40-17:25');
INSERT INTO `schedule` VALUES (10, '晚上', '第十节', '19:00-19:45', '19:00-19:45');
INSERT INTO `schedule` VALUES (11, '晚上', '第十一节', '19:50-20:35', '19:50-20:35');
INSERT INTO `schedule` VALUES (12, '晚上', '第十二节', '20:40-21:25', '20:40-21:25');

INSERT INTO `politics_type` VALUES (1, '中共党员');
INSERT INTO `politics_type` VALUES (2, '中共预备党员');
INSERT INTO `politics_type` VALUES (3, '共青团员');
INSERT INTO `politics_type` VALUES (4, '民革党员');
INSERT INTO `politics_type` VALUES (5, '民盟盟员');
INSERT INTO `politics_type` VALUES (6, '民建会员');
INSERT INTO `politics_type` VALUES (7, '民进会员');
INSERT INTO `politics_type` VALUES (8, '农工党党员');
INSERT INTO `politics_type` VALUES (9, '致公党会员');
INSERT INTO `politics_type` VALUES (10, '九三学社社员');
INSERT INTO `politics_type` VALUES (11, '台盟盟员');
INSERT INTO `politics_type` VALUES (12, '无党派人士');
INSERT INTO `politics_type` VALUES (13, '群众');

INSERT INTO sys_role (id, name) VALUES ('admin', '管理员'), ('teacher', '教师'), ('student', '学生');

INSERT INTO sys_menu (id, name, parent_id, `level`, parent_ids, sort, href, permission, is_show) VALUES
  ('org', '组织管理', NULL, 1, 'org,', 100, '', '', 1),
  ('departments', '学院管理', 'org', 2, 'org,departments,', 100, '/schoolmanage/dpmmanage', '', 1),
  ('majors', '专业管理', 'org', 2, 'org,majors,', 99, '/schoolmanage/majormanage', '', 1),
  ('grades', '年级管理', 'org', 2, 'org,grades,', 98, '/schoolmanage/grademanage', '', 1),
  ('classes', '班级管理', 'org', 2, 'org,classes,', 97, '/schoolmanage/classmanage', '', 1),
  ('student', '学生管理', NULL, 1, 'student,', 99, '', '', 1),
  ('students', '学生信息查询', 'student', 2, 'student,students,', 100, '/selectStudent', '', 1),
  ('student-new', '录入学生', 'student', 2, 'student,student-new,', 99, '/addStudentPage', '', 1),
  ('withdrawn', '退学信息', 'student', 2, 'student,withdrawn,', 98, '/dropoutPage', '', 1),
  ('staff', '教师管理', NULL, 1, 'staff,', 98, '', '', 1),
  ('teachers', '教师信息查询', 'staff', 2, 'staff,teachers,', 100, '/selectTeacher', '', 1),
  ('teacher-new', '录入教师', 'staff', 2, 'staff,teacher-new,', 99, '/addTeacherPage', '', 1),
  ('schedule', '排课管理', 'staff', 2, 'staff,schedule,', 98, '/tchcoursemanage/tchcoursemanage', '', 1),
  ('courses', '课程管理', NULL, 1, 'courses,', 97, '', '', 1),
  ('catalog', '开设课程管理', 'courses', 2, 'courses,catalog,', 100, '/selCou', '', 1),
  ('registrations', '学生选课管理', 'courses', 2, 'courses,registrations,', 99, '/selCourses', '', 1),
  ('elect', '网上选课', NULL, 1, 'elect,', 96, '', '', 1),
  ('enroll', '在线选课', 'elect', 2, 'elect,enroll,', 100, '/course/sel', '', 1),
  ('drop', '退课', 'elect', 2, 'elect,drop,', 99, '/seledCourse', '', 1),
  ('exams', '成绩管理', NULL, 1, 'exams,', 95, '', '', 1),
  ('summary', '学生成绩查询', 'exams', 2, 'exams,summary,', 100, '/selStuAllExam', '', 1),
  ('term', '成绩查询', 'exams', 2, 'exams,term,', 99, '/selectGrade', '', 1),
  ('entry', '成绩录入', 'exams', 2, 'exams,entry,', 98, '/selstudentExam', '', 1),
  ('revise', '学生成绩', 'exams', 2, 'exams,revise,', 97, '/tchSelExam', '', 1),
  ('rating', '教师教评成绩', 'exams', 2, 'exams,rating,', 96, '/tchExam', '', 1),
  ('evaluate', '教评管理', NULL, 1, 'evaluate,', 94, '', '', 1),
  ('questions', '教评题目', 'evaluate', 2, 'evaluate,questions,', 100, '/appraise/evlistcontrol', '', 1),
  ('reviews', '主观教评管理', 'evaluate', 2, 'evaluate,reviews,', 99, '/appraise/evlistscontrol', '', 1),
  ('feedback', '主观教评', 'evaluate', 2, 'evaluate,feedback,', 98, '/appraise/addevlist', '', 1),
  ('survey', '客观教评', 'evaluate', 2, 'evaluate,survey,', 97, '/appraise/seltch', '', 1),
  ('news', '校园新闻', NULL, 1, 'news,', 93, '', '', 1),
  ('news-list', '新闻管理', 'news', 2, 'news,news-list,', 100, '/news/newscontrol', '', 1),
  ('news-add', '发布新闻', 'news', 2, 'news,news-add,', 99, '/news/addnews', '', 1),
  ('system', '系统管理', NULL, 1, 'system,', 92, '', '', 1),
  ('user', '用户管理', 'system', 2, 'system,user,', 100, '/admin/system/user/list', 'sys:user:list', 1),
  ('user-add', '新增用户', 'user', 3, 'system,user,user-add,', 1, '', 'sys:user:add', 0),
  ('user-edit', '编辑用户', 'user', 3, 'system,user,user-edit,', 1, '', 'sys:user:edit', 0),
  ('user-delete', '删除用户', 'user', 3, 'system,user,user-delete,', 1, '', 'sys:user:delete', 0),
  ('user-lock', '锁定用户', 'user', 3, 'system,user,user-lock,', 1, '', 'sys:user:lock', 0),
  ('role', '角色管理', 'system', 2, 'system,role,', 99, '/admin/system/role/list', 'sys:role:list', 1),
  ('role-add', '新增角色', 'role', 3, 'system,role,role-add,', 1, '', 'sys:role:add', 0),
  ('role-edit', '编辑角色', 'role', 3, 'system,role,role-edit,', 1, '', 'sys:role:edit', 0),
  ('role-delete', '删除角色', 'role', 3, 'system,role,role-delete,', 1, '', 'sys:role:delete', 0),
  ('menu', '权限管理', 'system', 2, 'system,menu,', 98, '/admin/system/menu/list', 'sys:menu:list', 1),
  ('menu-add', '新增权限', 'menu', 3, 'system,menu,menu-add,', 1, '', 'sys:menu:add', 0),
  ('menu-edit', '编辑权限', 'menu', 3, 'system,menu,menu-edit,', 1, '', 'sys:menu:edit', 0),
  ('menu-delete', '删除权限', 'menu', 3, 'system,menu,menu-delete,', 1, '', 'sys:menu:delete', 0);

INSERT INTO sys_role_menu (role_id, menu_id) SELECT 'admin', id FROM sys_menu
WHERE id IN ('org', 'departments', 'majors', 'grades', 'classes', 'student', 'students', 'student-new', 'withdrawn', 'staff', 'teachers', 'teacher-new', 'schedule', 'courses', 'catalog', 'registrations', 'exams', 'summary', 'rating', 'evaluate', 'questions', 'reviews', 'news', 'news-list', 'news-add', 'system', 'user', 'user-add', 'user-edit', 'user-delete', 'user-lock', 'role', 'role-add', 'role-edit', 'role-delete', 'menu', 'menu-add', 'menu-edit', 'menu-delete');

INSERT INTO sys_role_menu (role_id, menu_id) SELECT 'teacher', id FROM sys_menu
WHERE id IN ('exams', 'entry', 'revise', 'rating');

INSERT INTO sys_role_menu (role_id, menu_id) SELECT 'student', id FROM sys_menu
WHERE id IN ('elect', 'enroll', 'drop', 'exams', 'term', 'evaluate', 'survey');

CREATE TABLE academic_term (
  revision int NOT NULL DEFAULT 1,
  term_id int NOT NULL AUTO_INCREMENT PRIMARY KEY,
  name varchar(70) NOT NULL UNIQUE,
  starts_on date NULL, ends_on date NULL,
  is_current tinyint DEFAULT NULL UNIQUE,
  enrollment_open tinyint NOT NULL DEFAULT 1,
  grading_open tinyint NOT NULL DEFAULT 1,
  survey_open tinyint NOT NULL DEFAULT 1,
  CONSTRAINT only_one_active CHECK(is_current IS NULL OR is_current=1)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

INSERT IGNORE INTO academic_term(term_id,name,is_current) VALUES (1,'默认学期',1);

CREATE TABLE teaching_room (
  name varchar(60) PRIMARY KEY,
  enabled tinyint NOT NULL DEFAULT 1
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE grade_draft (
  term_id int NOT NULL, tcid int NOT NULL, scid int NOT NULL, stime int NOT NULL, tid int NOT NULL,
  normal_text varchar(32) NOT NULL, exam_text varchar(32) NOT NULL, weight int NULL,
  revision int NOT NULL, updated_at timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (term_id, tcid, scid, stime, tid),
  INDEX idx_drafts_owner (tid, term_id, stime, updated_at),
  CONSTRAINT fk_grade_draft_enrollment FOREIGN KEY (scid) REFERENCES stu_course(scid) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE grade_history (
  change_id bigint NOT NULL AUTO_INCREMENT, term_id int NOT NULL, scid int NOT NULL, seid int NOT NULL,
  actor varchar(100) NOT NULL, action_name varchar(40) NOT NULL, reason varchar(500),
  from_stime int, from_normal decimal(9,2), from_exam decimal(9,2), from_total decimal(9,2),
  to_stime int, to_normal decimal(9,2), to_exam decimal(9,2), to_total decimal(9,2),
  created_at timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (change_id), INDEX idx_grade_history_exam (seid, change_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE activity_log (
  event_id bigint NOT NULL AUTO_INCREMENT, actor varchar(100) NOT NULL,
  action_name varchar(80) NOT NULL, resource_key varchar(100), outcome varchar(24) NOT NULL,
  occurred_at timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (event_id), INDEX idx_log_actor (actor, event_id), INDEX idx_log_time (occurred_at, event_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE user_notice (
  notice_id bigint NOT NULL AUTO_INCREMENT, user_id varchar(36), role_name varchar(40),
  title varchar(200) NOT NULL, destination varchar(180), created_at timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (notice_id), INDEX idx_notice_user (user_id, notice_id), INDEX idx_notice_role (role_name, notice_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE notice_read (
  user_id varchar(36) NOT NULL, notice_id bigint NOT NULL, read_at timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (user_id, notice_id),
  CONSTRAINT fk_notice_read FOREIGN KEY (notice_id) REFERENCES user_notice(notice_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

INSERT IGNORE INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
SELECT 'workflow-audit','操作记录',p.id,if(p.id is null,1,2),concat(coalesce(p.parent_ids,''),'workflow-audit,'),94,'/academicAudit','',1
FROM (select 1 as seed) seed LEFT JOIN sys_menu p ON p.id='system' and p.del_flag=0;
INSERT IGNORE INTO sys_role_menu(role_id,menu_id)
SELECT r.id,m.id FROM sys_role r JOIN sys_menu m ON m.id='workflow-audit' AND m.href='/academicAudit'
WHERE r.name='管理员' AND r.del_flag=0 AND m.del_flag=0;

CREATE TABLE grade_correction (
  seid int NOT NULL PRIMARY KEY, requested_by varchar(100) NOT NULL, reason varchar(500) NOT NULL,
  new_stime int NOT NULL, new_normal decimal(9,2) NOT NULL, new_exam decimal(9,2) NOT NULL,
  new_total decimal(9,2) NOT NULL, requested_at timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_correction_grade FOREIGN KEY (seid) REFERENCES stu_exam(seid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

INSERT IGNORE INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
SELECT 'workflow-terms','学期管理',p.id,if(p.id is null,1,2),concat(coalesce(p.parent_ids,''),'workflow-terms,'),102,'/academicCalendar','',1
FROM (select 1 as seed) seed LEFT JOIN sys_menu p ON p.id='org' and p.del_flag=0;
INSERT IGNORE INTO sys_role_menu(role_id,menu_id)
SELECT r.id,m.id FROM sys_role r JOIN sys_menu m ON m.id='workflow-terms' AND m.href='/academicCalendar'
WHERE r.name='管理员' AND r.del_flag=0 AND m.del_flag=0;

INSERT IGNORE INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
SELECT 'workflow-reviews','成绩复核',p.id,if(p.id is null,1,2),concat(coalesce(p.parent_ids,''),'workflow-reviews,'),103,'/academicReview','',1
FROM (select 1 as seed) seed LEFT JOIN sys_menu p ON p.id='exams' and p.del_flag=0;
INSERT IGNORE INTO sys_role_menu(role_id,menu_id)
SELECT r.id,m.id FROM sys_role r JOIN sys_menu m ON m.id='workflow-reviews' AND m.href='/academicReview'
WHERE r.name='管理员' AND r.del_flag=0 AND m.del_flag=0;
