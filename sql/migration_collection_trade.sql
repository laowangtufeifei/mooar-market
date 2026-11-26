-- trade 冗余 collection_id，支持按 collection 汇总与筛选（财务统计用）
-- collection 来自 item.collection_id，成交时由 itemCache 写入
-- 只需执行一次

ALTER TABLE trade
  ADD COLUMN collection_id BIGINT NOT NULL DEFAULT 0 COMMENT '所属 collection，冗余自 item' AFTER item_id,
  ADD KEY idx_collection_created (collection_id, created_at);

UPDATE trade t JOIN item i ON i.id = t.item_id
SET t.collection_id = i.collection_id
WHERE t.collection_id = 0;
