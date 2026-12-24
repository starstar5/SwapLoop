-- Local demos only. Run once on empty tables with a UTC session.
/*! SET NAMES utf8mb4 */;
/*! START TRANSACTION */;
INSERT INTO sys_user(id, username, nickname, password_hash) VALUES
(1,'zhang01','小张','$2a$10$x4HmCfKa0TbFdY8uT5Lqg.UDpr6XZdrF9z4lsnXIn4dV5wP8qmaIm'),
(2,'li02','小李','$2a$10$MFF45J4sjdYqY/A3zLkboOeYTA/iG9bcMWwlwzeGs8bu.EFgEZR6m'),
(3,'wang03','小王','$2a$10$JsceeeZQ/o0fOhgF0pEvWeUZWFXxE9KrILsgi3DZK9/jVrk4nS3pu'),
(4,'chen04','小陈','$2a$10$7s770cEitQre1YrPRuQkheuI3n9GfovqwpQSCDP7qugY7zW3/b7DK');

INSERT INTO item_category(id, name, sort_order) VALUES (1,'键盘',1),(2,'耳机',2),(3,'球拍',3);
INSERT INTO match_plan(id, combination_key, member_count, expires_at)
VALUES (101,'11:1,12:1,13:1',3,TIMESTAMPADD(HOUR,24,CURRENT_TIMESTAMP(3)));

INSERT INTO item(id, owner_id, category_id, title, value_cents, status, locked_plan_id, row_version) VALUES
(11,1,1,'机械键盘',10000,'LOCKED',101,2),
(12,2,2,'蓝牙耳机',10500,'LOCKED',101,2),
(13,3,3,'羽毛球拍',10000,'LOCKED',101,2);
INSERT INTO wishlist(item_id, category_id) VALUES (11,2),(12,3),(13,1);
INSERT INTO match_member(plan_id,user_id,give_item_id,receive_item_id,give_title,give_value_cents,decision,decided_at) VALUES
(101,1,11,12,'机械键盘',10000,'WAITING',NULL),
(101,2,12,13,'蓝牙耳机',10500,'ACCEPTED',CURRENT_TIMESTAMP(3)),
(101,3,13,11,'羽毛球拍',10000,'WAITING',NULL);
INSERT INTO agent_log(item_id,plan_id,event_type,rule_code,action,reason,duration_ms)
VALUES (13,101,'PUBLISHED','R03','CREATE_PLAN','无双人互换，找到三人交换方案',0);
COMMIT;
