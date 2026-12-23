CREATE TABLE sys_user (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    username VARCHAR(32) NOT NULL UNIQUE,
    nickname VARCHAR(32) NOT NULL,
    password_hash VARCHAR(100) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE item_category (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    name VARCHAR(40) NOT NULL UNIQUE,
    sort_order INT NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE match_plan (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    combination_key VARCHAR(128) NOT NULL UNIQUE,
    member_count TINYINT NOT NULL CHECK (member_count IN (2,3)),
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','ACCEPTED','REJECTED','EXPIRED')),
    expires_at DATETIME(3) NOT NULL,
    resolved_at DATETIME(3),
    INDEX plan_expiry(status, expires_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE item (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    owner_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    title VARCHAR(80) NOT NULL,
    description VARCHAR(1000) NOT NULL DEFAULT '',
    value_cents INT NOT NULL CHECK (value_cents BETWEEN 1 AND 100000000),
    status VARCHAR(16) NOT NULL DEFAULT 'AVAILABLE' CHECK (status IN ('AVAILABLE','OFF_SHELF','LOCKED','EXCHANGED')),
    content_version INT NOT NULL DEFAULT 1,
    row_version BIGINT NOT NULL DEFAULT 1,
    listed_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    locked_plan_id BIGINT,
    CHECK ((status = 'LOCKED') = (locked_plan_id IS NOT NULL)),
    FOREIGN KEY (owner_id) REFERENCES sys_user(id),
    FOREIGN KEY (category_id) REFERENCES item_category(id),
    FOREIGN KEY (locked_plan_id) REFERENCES match_plan(id),
    INDEX item_candidates(status, category_id, listed_at, id),
    INDEX item_owner(owner_id, status, id),
    INDEX item_lock(locked_plan_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE item_image (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    item_id BIGINT NOT NULL,
    storage_path VARCHAR(255) NOT NULL UNIQUE,
    sort_order TINYINT NOT NULL CHECK (sort_order BETWEEN 1 AND 5),
    UNIQUE (item_id, sort_order),
    FOREIGN KEY (item_id) REFERENCES item(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE wishlist (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    item_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    UNIQUE (item_id, category_id),
    INDEX wish_category(category_id, item_id),
    FOREIGN KEY (item_id) REFERENCES item(id),
    FOREIGN KEY (category_id) REFERENCES item_category(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE match_member (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    plan_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    give_item_id BIGINT NOT NULL,
    receive_item_id BIGINT NOT NULL,
    give_title VARCHAR(80) NOT NULL,
    give_value_cents INT NOT NULL CHECK (give_value_cents BETWEEN 1 AND 100000000),
    decision VARCHAR(12) NOT NULL DEFAULT 'WAITING' CHECK (decision IN ('WAITING','ACCEPTED','REJECTED')),
    decided_at DATETIME(3),
    received_at DATETIME(3),
    CHECK (give_item_id <> receive_item_id),
    UNIQUE (plan_id, user_id),
    UNIQUE (plan_id, give_item_id),
    UNIQUE (plan_id, receive_item_id),
    INDEX member_user(user_id, plan_id),
    FOREIGN KEY (plan_id) REFERENCES match_plan(id),
    FOREIGN KEY (user_id) REFERENCES sys_user(id),
    FOREIGN KEY (give_item_id) REFERENCES item(id),
    FOREIGN KEY (receive_item_id) REFERENCES item(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE exchange_order (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    plan_id BIGINT NOT NULL UNIQUE,
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING_HANDOVER' CHECK (status IN ('PENDING_HANDOVER','COMPLETED')),
    completed_at DATETIME(3),
    FOREIGN KEY (plan_id) REFERENCES match_plan(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE agent_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    item_id BIGINT,
    plan_id BIGINT,
    event_type VARCHAR(32) NOT NULL CHECK (event_type IN ('PUBLISHED','UPDATED','RELISTED','REPLIED','TIMEOUT','RESCAN','RECEIVED')),
    rule_code CHAR(3) NOT NULL CHECK (rule_code IN ('R01','R02','R03','R04','R05','R06','R07','R08','R09')),
    action VARCHAR(32) NOT NULL CHECK (action IN ('SKIP','SELECT','CREATE_PLAN','WAIT','SAVE_REPLY','CREATE_ORDER','RELEASE','RECEIVE','COMPLETE')),
    reason VARCHAR(255) NOT NULL,
    duration_ms INT NOT NULL CHECK (duration_ms >= 0),
    CHECK (item_id IS NOT NULL OR plan_id IS NOT NULL),
    INDEX log_item(item_id, id),
    INDEX log_plan(plan_id, id),
    FOREIGN KEY (item_id) REFERENCES item(id),
    FOREIGN KEY (plan_id) REFERENCES match_plan(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
