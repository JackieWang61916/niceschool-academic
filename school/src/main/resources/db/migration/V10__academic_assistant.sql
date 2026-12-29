CREATE TABLE policy_article (
  article_id INT AUTO_INCREMENT PRIMARY KEY,
  title VARCHAR(100) NOT NULL,
  keywords VARCHAR(160) NOT NULL,
  body VARCHAR(2000) NOT NULL,
  origin_name VARCHAR(120) NOT NULL,
  audience VARCHAR(16) NOT NULL,
  created_by VARCHAR(100) NOT NULL,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  enabled INT NOT NULL DEFAULT 1
);
CREATE INDEX idx_policy_audience ON policy_article(enabled,audience,article_id);

INSERT INTO sys_menu(id,name,parent_id,`level`,parent_ids,sort,href,permission,is_show)
VALUES ('ac-assistant','教务助手','academic',2,'academic,ac-assistant,',115,'/academy/assistant','',1);
INSERT IGNORE INTO sys_role_menu(role_id,menu_id)
SELECT r.id,m.id FROM sys_role r JOIN sys_menu m ON m.id IN ('academic','ac-assistant')
WHERE r.name IN ('管理员','教师','学生') AND r.del_flag=0 AND m.del_flag=0;
