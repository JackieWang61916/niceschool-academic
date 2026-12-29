INSERT INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
VALUES ('ac-solver','智能排课','academic',2,'academic,ac-solver,',108,'/academy/solver','',1);
INSERT IGNORE INTO sys_role_menu(role_id,menu_id)
SELECT r.id,m.id FROM sys_role r JOIN sys_menu m ON m.id IN ('academic','ac-solver')
WHERE r.name IN ('管理员') AND r.del_flag=0 AND m.del_flag=0;
