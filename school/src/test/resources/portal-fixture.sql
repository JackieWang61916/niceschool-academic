create table sys_menu (id varchar(36) primary key, name varchar(40), parent_id varchar(36), level int,
    parent_ids varchar(2000), sort int, href varchar(250), target varchar(20), icon varchar(100), bg_color varchar(40),
    is_show boolean, permission varchar(200), create_by varchar(36), create_date timestamp,
    update_by varchar(36), update_date timestamp, remarks varchar(255), del_flag boolean default false);
create table sys_role_menu (role_id varchar(36), menu_id varchar(36), primary key(role_id,menu_id));
alter table sys_role add remarks varchar(255);
alter table sys_role add create_by varchar(36);
alter table sys_role add create_date timestamp;
alter table sys_role add update_by varchar(36);
alter table sys_role add update_date timestamp;
alter table tch_course add gid int default 1;
create table politics_type(pid int primary key, pname varchar(50));
insert into politics_type values (1, '群众');
insert into sys_role(id,name) values ('admins','管理员');
insert into sys_menu(id,name,sort,href,is_show,permission) values
 ('courses','课程管理',4,'/selCou',true,''),
 ('results','我的成绩',5,'/selectGrade',true,''),
 ('manager','账号管理',3,'/admin/system/user/list',true,'sys:user:list'),
 ('edit','账号编辑',1,'',false,'sys:user:edit'),
 ('role-edit','角色编辑',2,'',false,'sys:role:edit');
insert into sys_role_menu values ('admins','courses'), ('admins','manager'), ('admins','edit'),
 ('admins','role-edit'), ('students','results');
