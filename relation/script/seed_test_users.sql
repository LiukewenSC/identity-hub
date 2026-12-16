-- 内置 RBAC 验收测试用户（仅供全新验证库使用，勿在生产库执行）。
-- 测试用户口令均为 admin123（独立 bcrypt 哈希；与基础种子管理员的一次性随机口令无关）。
-- 用户 id 使用 200001 段，不与基础种子（10001 段）/样例种子（100001 段）冲突。
INSERT IGNORE INTO ud_user (id, employee_no, username, name, nick_name, email, phone, gender, enabled, locked, archived, create_time, update_time) VALUES
(200001, 'E1001', 'hruser', '人力测试用户', 'HR', 'hr@example.com', '13800001001', 1, 1, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000),
(200002, 'E1002', 'audituser', '审计测试用户', 'AU', 'audit@example.com', '13800001002', 1, 1, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000),
(200003, 'E1003', 'pluginuser', '插件测试用户', 'PL', 'plugin@example.com', '13800001003', 1, 1, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000),
(200004, 'E1004', 'permuser', '权限测试用户', 'PM', 'perm@example.com', '13800001004', 1, 1, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000),
(200005, 'E1005', 'plainuser', '普通测试用户', 'PL2', 'plain@example.com', '13800001005', 1, 1, 0, 0, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000);
INSERT IGNORE INTO ud_user_credential (id, user_id, password, enabled, create_time, update_time) VALUES
(200001, 200001, '{bcrypt}$2a$10$rovnGd.duPfoJMJlDETxleyCudoHbHzezyXVUMxTxE1smcrggS7ju', 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000),
(200002, 200002, '{bcrypt}$2a$10$rovnGd.duPfoJMJlDETxleyCudoHbHzezyXVUMxTxE1smcrggS7ju', 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000),
(200003, 200003, '{bcrypt}$2a$10$rovnGd.duPfoJMJlDETxleyCudoHbHzezyXVUMxTxE1smcrggS7ju', 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000),
(200004, 200004, '{bcrypt}$2a$10$rovnGd.duPfoJMJlDETxleyCudoHbHzezyXVUMxTxE1smcrggS7ju', 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000),
(200005, 200005, '{bcrypt}$2a$10$rovnGd.duPfoJMJlDETxleyCudoHbHzezyXVUMxTxE1smcrggS7ju', 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000);
INSERT IGNORE INTO ud_user_dept (id, user_id, dept_id, is_primary, create_time, update_time) VALUES
(200001, 200001, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000),
(200002, 200002, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000),
(200003, 200003, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000),
(200004, 200004, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000),
(200005, 200005, 0, 1, UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000);
