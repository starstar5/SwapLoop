-- Keep existing category IDs and all references. Resolve the hierarchy by unique category name.
/*! SET NAMES utf8mb4 */;
CREATE TABLE IF NOT EXISTS category_link (
    child_id BIGINT PRIMARY KEY,
    parent_id BIGINT NOT NULL,
    INDEX category_children(parent_id, child_id),
    FOREIGN KEY (child_id) REFERENCES item_category(id),
    FOREIGN KEY (parent_id) REFERENCES item_category(id),
    CHECK (parent_id <> child_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TEMPORARY TABLE category_seed (
    name VARCHAR(40) PRIMARY KEY, parent_name VARCHAR(40), position_no INT NOT NULL
) DEFAULT CHARSET=utf8mb4;
/*! START TRANSACTION */;
INSERT INTO category_seed(name,parent_name,position_no) VALUES
    ('数码电子',NULL,100),
    ('键盘','数码电子',101),
    ('鼠标','数码电子',102),
    ('耳机','数码电子',103),
    ('手机','数码电子',104),
    ('平板','数码电子',105),
    ('充电设备','数码电子',106),
    ('学习用品',NULL,200),
    ('教材','学习用品',201),
    ('考研资料','学习用品',202),
    ('课外书','学习用品',203),
    ('文具','学习用品',204),
    ('计算器','学习用品',205),
    ('宿舍生活',NULL,300),
    ('台灯','宿舍生活',301),
    ('收纳用品','宿舍生活',302),
    ('风扇','宿舍生活',303),
    ('床上用品','宿舍生活',304),
    ('生活电器','宿舍生活',305),
    ('运动户外',NULL,400),
    ('球拍','运动户外',401),
    ('篮球','运动户外',402),
    ('足球','运动户外',403),
    ('健身器材','运动户外',404),
    ('自行车','运动户外',405),
    ('服饰鞋包',NULL,500),
    ('上衣','服饰鞋包',501),
    ('裤子','服饰鞋包',502),
    ('鞋子','服饰鞋包',503),
    ('背包','服饰鞋包',504),
    ('配饰','服饰鞋包',505),
    ('美妆个护',NULL,600),
    ('护肤品','美妆个护',601),
    ('化妆品','美妆个护',602),
    ('洗护用品','美妆个护',603),
    ('美容工具','美妆个护',604),
    ('娱乐爱好',NULL,700),
    ('玩偶','娱乐爱好',701),
    ('手办','娱乐爱好',702),
    ('桌游','娱乐爱好',703),
    ('乐器','娱乐爱好',704),
    ('摄影器材','娱乐爱好',705),
    ('其他闲置',NULL,800),
    ('校园周边','其他闲置',801),
    ('手工制品','其他闲置',802),
    ('其他物品','其他闲置',803);

INSERT INTO item_category(name,sort_order)
SELECT s.name,s.position_no FROM category_seed s
WHERE NOT EXISTS (SELECT 1 FROM item_category c WHERE c.name=s.name)
ORDER BY s.position_no;

INSERT INTO category_link(child_id,parent_id)
SELECT c.id,p.id FROM category_seed s
JOIN item_category c ON c.name=s.name
JOIN item_category p ON p.name=s.parent_name
WHERE NOT EXISTS (SELECT 1 FROM category_link l WHERE l.child_id=c.id);
COMMIT;
DROP /*! TEMPORARY */ TABLE category_seed;
