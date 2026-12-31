INSERT INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
VALUES ('ac-operations','教学运行看板','academic',2,'academic,ac-operations,',93,'/academy/operations','',1);
INSERT INTO sys_role_menu(role_id,menu_id)
SELECT id,'ac-operations' FROM sys_role WHERE del_flag=0 AND name IN ('管理员');
