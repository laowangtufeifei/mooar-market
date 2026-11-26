-- trade 记录成交时的 GMT 美元价与美元价值（仅用于统计与对账，不参与结算）
-- 价格口径：单个 GMT 值多少 USD ×1e6，0.0056 USD 存 5600
-- sys_kv 中 key 为 gmt_usd_price / gmt_usd_price_ts
-- 首次执行用下面这段，重复执行会因列已存在报错

ALTER TABLE trade
  ADD COLUMN usd_price BIGINT NOT NULL DEFAULT 0 COMMENT '成交时 GMT 美元价 ×1e6，5600=0.0056USD' AFTER buyer_id,
  ADD COLUMN usd_value BIGINT NOT NULL DEFAULT 0 COMMENT '成交总额折美元 ×1e6' AFTER usd_price,
  ADD COLUMN usd_price_ts BIGINT NOT NULL DEFAULT 0 COMMENT '价格快照时间(毫秒)' AFTER usd_value;

-- 若此前已按「1 USD 兑多少 GMT」的旧口径加过 usd_rate / usd_rate_ts 三列，
-- 不要再执行上面的 ALTER，改执行下面两条（历史数据全是旧口径的 0，直接改名即可）

-- ALTER TABLE trade CHANGE COLUMN usd_rate usd_price BIGINT NOT NULL DEFAULT 0 COMMENT '成交时 GMT 美元价 ×1e6，5600=0.0056USD';
-- ALTER TABLE trade CHANGE COLUMN usd_rate_ts usd_price_ts BIGINT NOT NULL DEFAULT 0 COMMENT '价格快照时间(毫秒)';
