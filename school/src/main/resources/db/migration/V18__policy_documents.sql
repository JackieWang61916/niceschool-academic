CREATE TABLE policy_document (
  id INT AUTO_INCREMENT PRIMARY KEY,title VARCHAR(100) NOT NULL,
  current_version INT NOT NULL DEFAULT 0,enabled TINYINT NOT NULL DEFAULT 1,revision INT NOT NULL DEFAULT 1
);
CREATE TABLE policy_version (
  document_id INT NOT NULL,version INT NOT NULL,origin_name VARCHAR(120) NOT NULL,
  audience VARCHAR(16) NOT NULL,keywords VARCHAR(160) NOT NULL,created_by VARCHAR(100) NOT NULL,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,PRIMARY KEY(document_id,version),
  FOREIGN KEY(document_id) REFERENCES policy_document(id)
);
CREATE TABLE policy_piece (
  document_id INT NOT NULL,version INT NOT NULL,sequence_no INT NOT NULL,locator VARCHAR(70) NOT NULL,
  content VARCHAR(900) NOT NULL,PRIMARY KEY(document_id,version,sequence_no),
  FOREIGN KEY(document_id,version) REFERENCES policy_version(document_id,version)
);
CREATE TABLE policy_generation (id INT PRIMARY KEY, stamp VARCHAR(36) NOT NULL);
INSERT INTO policy_generation(id,stamp) VALUES (1,'initial');
