-- Repair only the exact demo strings imported as MySQL latin1 instead of UTF-8.
SET NAMES utf8mb4;
CREATE TEMPORARY TABLE demo_utf8 (
    kind VARCHAR(12) NOT NULL,
    seed_id BIGINT NOT NULL,
    original VARCHAR(255) NOT NULL,
    damaged VARBINARY(1024),
    PRIMARY KEY (kind, seed_id)
) DEFAULT CHARSET=utf8mb4;

INSERT INTO demo_utf8(kind, seed_id, original) VALUES
    ('user',1,'小张'),('user',2,'小李'),('user',3,'小王'),('user',4,'小陈'),
    ('category',1,'键盘'),('category',2,'耳机'),('category',3,'球拍'),
    ('item',11,'机械键盘'),('item',12,'蓝牙耳机'),('item',13,'羽毛球拍'),
    ('log',101,'无双人互换，找到三人交换方案');
UPDATE demo_utf8 SET damaged = CONVERT(CONVERT(CAST(original AS BINARY) USING latin1) USING utf8mb4);

START TRANSACTION;
UPDATE sys_user u JOIN demo_utf8 d ON d.kind='user' AND d.seed_id=u.id
SET u.nickname=d.original WHERE CAST(u.nickname AS BINARY)=d.damaged;
UPDATE item_category c JOIN demo_utf8 d ON d.kind='category' AND d.seed_id=c.id
SET c.name=d.original WHERE CAST(c.name AS BINARY)=d.damaged;
UPDATE item i JOIN demo_utf8 d ON d.kind='item' AND d.seed_id=i.id
SET i.title=d.original WHERE CAST(i.title AS BINARY)=d.damaged;
UPDATE match_member m JOIN demo_utf8 d ON d.kind='item' AND d.seed_id=m.give_item_id
SET m.give_title=d.original WHERE CAST(m.give_title AS BINARY)=d.damaged;
UPDATE agent_log l JOIN demo_utf8 d ON d.kind='log' AND d.seed_id=l.plan_id
SET l.reason=d.original WHERE l.item_id=13 AND l.action='CREATE_PLAN' AND CAST(l.reason AS BINARY)=d.damaged;
COMMIT;
DROP TEMPORARY TABLE demo_utf8;
