-- ========================================================
-- CodeSync Database Schema: Initial Migration (V1)
-- Supports MySQL 8.0+ and H2 Database
-- ========================================================

-- 1. Roles
CREATE TABLE IF NOT EXISTS roles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(50) NOT NULL UNIQUE,
    description VARCHAR(255)
);

-- Seed basic roles
INSERT INTO roles (name, description) VALUES ('ADMIN', 'Platform Administrator');
INSERT INTO roles (name, description) VALUES ('OWNER', 'Project / Workspace Creator');
INSERT INTO roles (name, description) VALUES ('EDITOR', 'Can edit code and manage sessions');
INSERT INTO roles (name, description) VALUES ('VIEWER', 'Read-only access');

-- 2. Users
CREATE TABLE IF NOT EXISTS users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    email VARCHAR(100) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(100) NOT NULL,
    avatar_url VARCHAR(500),
    bio VARCHAR(255),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

-- 3. User Roles
CREATE TABLE IF NOT EXISTS user_roles (
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_ur_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_ur_role FOREIGN KEY (role_id) REFERENCES roles(id) ON DELETE CASCADE
);

-- 4. Projects
CREATE TABLE IF NOT EXISTS projects (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    description TEXT,
    owner_id BIGINT NOT NULL,
    visibility VARCHAR(20) NOT NULL DEFAULT 'PRIVATE', -- PRIVATE, SHARED, PUBLIC
    is_archived BOOLEAN NOT NULL DEFAULT FALSE,
    default_branch VARCHAR(50) NOT NULL DEFAULT 'main',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_proj_owner FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE RESTRICT
);
CREATE INDEX idx_projects_owner ON projects(owner_id);

-- 5. Project Members
CREATE TABLE IF NOT EXISTS project_members (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    role VARCHAR(20) NOT NULL DEFAULT 'EDITOR', -- OWNER, EDITOR, VIEWER
    joined_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_proj_user UNIQUE (project_id, user_id),
    CONSTRAINT fk_pm_proj FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE,
    CONSTRAINT fk_pm_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

-- 6. Coding Rooms
CREATE TABLE IF NOT EXISTS coding_rooms (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    room_code VARCHAR(32) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    description VARCHAR(255),
    project_id BIGINT NOT NULL,
    host_user_id BIGINT NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    max_members INT NOT NULL DEFAULT 10,
    invite_token VARCHAR(64) UNIQUE,
    active_file VARCHAR(255) DEFAULT 'src/main/java/Main.java',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_room_proj FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE,
    CONSTRAINT fk_room_host FOREIGN KEY (host_user_id) REFERENCES users(id) ON DELETE RESTRICT
);
CREATE INDEX idx_room_code ON coding_rooms(room_code);

-- 7. Room Members
CREATE TABLE IF NOT EXISTS room_members (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    room_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    role VARCHAR(20) NOT NULL DEFAULT 'EDITOR',
    is_online BOOLEAN NOT NULL DEFAULT TRUE,
    current_cursor_line INT DEFAULT 1,
    current_cursor_col INT DEFAULT 1,
    cursor_color VARCHAR(20) DEFAULT '#7138F5',
    last_seen_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_room_user UNIQUE (room_id, user_id),
    CONSTRAINT fk_rm_room FOREIGN KEY (room_id) REFERENCES coding_rooms(id) ON DELETE CASCADE,
    CONSTRAINT fk_rm_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

-- 8. Project Files
CREATE TABLE IF NOT EXISTS project_files (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL,
    parent_id BIGINT,
    name VARCHAR(100) NOT NULL,
    path VARCHAR(500) NOT NULL,
    is_directory BOOLEAN NOT NULL DEFAULT FALSE,
    content MEDIUMTEXT,
    language VARCHAR(30) DEFAULT 'java',
    size_bytes BIGINT DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uq_proj_path UNIQUE (project_id, path),
    CONSTRAINT fk_pf_proj FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE,
    CONSTRAINT fk_pf_parent FOREIGN KEY (parent_id) REFERENCES project_files(id) ON DELETE CASCADE
);
CREATE INDEX idx_file_path ON project_files(project_id, path);

-- 9. File Versions
CREATE TABLE IF NOT EXISTS file_versions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    file_id BIGINT NOT NULL,
    version_number INT NOT NULL,
    commit_message VARCHAR(255) NOT NULL,
    content_snapshot MEDIUMTEXT NOT NULL,
    author_id BIGINT NOT NULL,
    lines_added INT DEFAULT 0,
    lines_deleted INT DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_fv_file FOREIGN KEY (file_id) REFERENCES project_files(id) ON DELETE CASCADE,
    CONSTRAINT fk_fv_author FOREIGN KEY (author_id) REFERENCES users(id) ON DELETE RESTRICT
);
CREATE INDEX idx_fv_file ON file_versions(file_id, version_number);

-- 10. Document Snapshots (Periodic CRDT State Vector Snapshots)
CREATE TABLE IF NOT EXISTS document_snapshots (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    file_id BIGINT NOT NULL,
    snapshot_data MEDIUMBLOB NOT NULL,
    snapshot_type VARCHAR(20) DEFAULT 'YJS_UPDATE',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_ds_file FOREIGN KEY (file_id) REFERENCES project_files(id) ON DELETE CASCADE
);

-- 11. Collaboration Updates (Incremental CRDT Batches)
CREATE TABLE IF NOT EXISTS collaboration_updates (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    file_id BIGINT NOT NULL,
    author_id BIGINT,
    sequence_number BIGINT NOT NULL,
    update_payload MEDIUMBLOB NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_cu_file FOREIGN KEY (file_id) REFERENCES project_files(id) ON DELETE CASCADE
);
CREATE INDEX idx_cu_file_seq ON collaboration_updates(file_id, sequence_number);

-- 12. Chat Messages
CREATE TABLE IF NOT EXISTS chat_messages (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    room_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    message TEXT NOT NULL,
    message_type VARCHAR(20) NOT NULL DEFAULT 'TEXT', -- TEXT, CODE, SYSTEM
    code_snippet TEXT,
    code_language VARCHAR(30) DEFAULT 'java',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_chat_room FOREIGN KEY (room_id) REFERENCES coding_rooms(id) ON DELETE CASCADE,
    CONSTRAINT fk_chat_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE RESTRICT
);
CREATE INDEX idx_chat_room_time ON chat_messages(room_id, created_at);

-- 13. Execution Jobs
CREATE TABLE IF NOT EXISTS execution_jobs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    entry_file VARCHAR(255) NOT NULL DEFAULT 'src/main/java/Main.java',
    status VARCHAR(20) NOT NULL DEFAULT 'QUEUED', -- QUEUED, RUNNING, COMPLETED, FAILED, TIMED_OUT, CANCELLED
    exit_code INT,
    stdout MEDIUMTEXT,
    stderr MEDIUMTEXT,
    execution_duration_ms BIGINT,
    runner_type VARCHAR(30) DEFAULT 'LOCAL_SANDBOX', -- DOCKER, LOCAL_SANDBOX
    started_at TIMESTAMP NULL,
    completed_at TIMESTAMP NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_exec_proj FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE,
    CONSTRAINT fk_exec_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE RESTRICT
);
CREATE INDEX idx_exec_proj ON execution_jobs(project_id, created_at);

-- 14. Notifications
CREATE TABLE IF NOT EXISTS notifications (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    title VARCHAR(150) NOT NULL,
    message TEXT NOT NULL,
    type VARCHAR(30) NOT NULL DEFAULT 'SYSTEM', -- INVITATION, MENTION, SYSTEM, EXECUTION
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    link_url VARCHAR(255),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_notif_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);
CREATE INDEX idx_notif_user ON notifications(user_id, is_read);

-- 15. Invitations
CREATE TABLE IF NOT EXISTS invitations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    token VARCHAR(64) NOT NULL UNIQUE,
    project_id BIGINT,
    room_id BIGINT,
    inviter_id BIGINT NOT NULL,
    invitee_email VARCHAR(100) NOT NULL,
    role VARCHAR(20) NOT NULL DEFAULT 'EDITOR',
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING', -- PENDING, ACCEPTED, EXPIRED, REVOKED
    expires_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_inv_proj FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE,
    CONSTRAINT fk_inv_room FOREIGN KEY (room_id) REFERENCES coding_rooms(id) ON DELETE CASCADE,
    CONSTRAINT fk_inv_user FOREIGN KEY (inviter_id) REFERENCES users(id) ON DELETE RESTRICT
);
CREATE INDEX idx_inv_token ON invitations(token);

-- 16. Activity Logs
CREATE TABLE IF NOT EXISTS activity_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT,
    user_id BIGINT NOT NULL,
    action VARCHAR(50) NOT NULL, -- PROJECT_CREATED, FILE_EDITED, ROOM_JOINED, CODE_EXECUTED, VERSION_RESTORED
    details TEXT,
    ip_address VARCHAR(45),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_act_proj FOREIGN KEY (project_id) REFERENCES projects(id) ON DELETE CASCADE,
    CONSTRAINT fk_act_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE RESTRICT
);
CREATE INDEX idx_act_proj_time ON activity_logs(project_id, created_at);
