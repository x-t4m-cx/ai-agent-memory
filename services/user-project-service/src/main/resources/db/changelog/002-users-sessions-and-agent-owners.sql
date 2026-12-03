--liquibase formatted sql

--changeset ai-memory:002-users-sessions-and-agent-owners

-- Регистрация выполняется по уникальному логину; email и ФИО становятся необязательными.
ALTER TABLE users ADD COLUMN login VARCHAR(64) NOT NULL;
ALTER TABLE users ADD CONSTRAINT uq_users_login UNIQUE (login);
ALTER TABLE users ALTER COLUMN email DROP NOT NULL;
ALTER TABLE users ALTER COLUMN full_name DROP NOT NULL;

-- Серверные сессии с ограниченным временем жизни и завершением по неактивности.
CREATE TABLE user_sessions (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    token_prefix VARCHAR(12) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_used_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_user_sessions_user_id ON user_sessions(user_id);
CREATE INDEX idx_user_sessions_expires_at ON user_sessions(expires_at);
CREATE INDEX idx_user_sessions_last_used_at ON user_sessions(last_used_at);

-- Агент создаётся конкретным разработчиком; владелец может привязывать его к проектам.
ALTER TABLE agents ADD COLUMN created_by UUID REFERENCES users(id);
CREATE INDEX idx_agents_created_by ON agents(created_by);
CREATE INDEX idx_projects_created_by ON projects(created_by);

-- Согласование типов описаний с JPA-моделью (Hibernate ddl-auto=validate).
ALTER TABLE projects ALTER COLUMN description TYPE VARCHAR(2000);
ALTER TABLE agents ALTER COLUMN description TYPE VARCHAR(1000);

--rollback ALTER TABLE agents ALTER COLUMN description TYPE TEXT;
--rollback ALTER TABLE projects ALTER COLUMN description TYPE TEXT;
--rollback DROP INDEX idx_projects_created_by;
--rollback DROP INDEX idx_agents_created_by;
--rollback ALTER TABLE agents DROP COLUMN created_by;
--rollback DROP INDEX idx_user_sessions_last_used_at;
--rollback DROP INDEX idx_user_sessions_expires_at;
--rollback DROP INDEX idx_user_sessions_user_id;
--rollback DROP TABLE user_sessions;
--rollback ALTER TABLE users ALTER COLUMN full_name SET NOT NULL;
--rollback ALTER TABLE users ALTER COLUMN email SET NOT NULL;
--rollback ALTER TABLE users DROP CONSTRAINT uq_users_login;
--rollback ALTER TABLE users DROP COLUMN login;
