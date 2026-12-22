-- Q-12：存量用户口令自动升级 BCrypt（60 字符）需要扩大 password 列长度
-- Q-18：新库可能没有历史遗留 sa_user 表（仅存量系统存在），存在时才调整，避免全新部署迁移失败。
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.tables
        WHERE table_schema = current_schema() AND table_name = 'sa_user'
    ) THEN
        ALTER TABLE sa_user ALTER COLUMN password TYPE VARCHAR(100);
    END IF;
END $$;