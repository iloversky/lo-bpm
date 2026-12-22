-- Q-12：存量用户口令自动升级 BCrypt（60 字符）需要扩大 password 列长度
-- Q-18：新库可能没有历史遗留 sa_user 表（仅存量系统存在），存在时才调整，避免全新部署迁移失败。
SET @sa_user_exists = (
    SELECT COUNT(*) FROM information_schema.tables
    WHERE table_schema = DATABASE() AND table_name = 'sa_user'
);
SET @q12_alter = IF(
    @sa_user_exists > 0,
    'ALTER TABLE sa_user MODIFY COLUMN password VARCHAR(100) NOT NULL DEFAULT ''''',
    'SELECT 1'
);
PREPARE q12_stmt FROM @q12_alter;
EXECUTE q12_stmt;
DEALLOCATE PREPARE q12_stmt;