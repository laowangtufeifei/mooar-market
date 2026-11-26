-- ============================================================================
-- mooar-market 生产建表脚本
-- 仅表结构，不含任何业务数据
--
-- 生成时间: 2026-11-24
-- 结构来源: 开发库 mooar_market (MySQL 8.0.33) 实际结构，
--           并合并了开发库尚未执行的迁移 trade.collection_id / usd_price / usd_price_ts
--
-- 说明:
--   1. 全部使用 CREATE TABLE IF NOT EXISTS，可重复执行，不会删除或覆盖已有表
--   2. 未指定 COLLATE，跟随生产实例 utf8mb4 的默认排序规则（8.0 为 0900_ai_ci）
--   3. listing 表是历史遗留，代码已不再引用，不再创建
--   4. item / collection 是配置元数据（不是业务数据），不在本脚本内，
--      需要的话单独执行 seed_prod.sql
--   5. item.state 默认 0（不扫块），上线后按需要逐条置 1 才会被扫块任务采集
--
-- 执行: mysql -h HOST -P 3306 -u USER -p < schema_prod.sql
-- ============================================================================

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

CREATE DATABASE IF NOT EXISTS `mooar_market` DEFAULT CHARACTER SET utf8mb4;
USE `mooar_market`;

-- 用户：扫块先建空 fid，登录后回填
CREATE TABLE IF NOT EXISTS `user` (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  fid VARCHAR(64) NOT NULL DEFAULT '' COMMENT 'FSL 用户 id，扫块先建空 fid，登录回填',
  name VARCHAR(64) NOT NULL DEFAULT '' COMMENT '昵称',
  avatar VARCHAR(255) NOT NULL DEFAULT '' COMMENT '头像',
  email VARCHAR(128) NOT NULL DEFAULT '' COMMENT '邮箱',
  stepn_email VARCHAR(128) NOT NULL DEFAULT '' COMMENT 'STEPN 邮箱',
  address VARCHAR(64) NULL DEFAULT NULL COMMENT '钱包地址(小写)，登录时可能还没有',
  state INT NOT NULL DEFAULT 0,
  created_at BIGINT NOT NULL DEFAULT 0,
  updated_at BIGINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_address (address),
  KEY idx_fid (fid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- collection：一个合约一个系列，1155 多 tokenId 也归到同一 series
CREATE TABLE IF NOT EXISTS collection (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  contract VARCHAR(64) NOT NULL COMMENT '链上合约地址，唯一',
  name VARCHAR(64) NOT NULL DEFAULT '' COMMENT '系列名',
  cover VARCHAR(256) NOT NULL DEFAULT '' COMMENT '系列封面，和 tokenId 级图片无关',
  description TEXT COMMENT '系列描述',
  sort INT NOT NULL DEFAULT 0 COMMENT '列表排序，小的在前',
  state INT NOT NULL DEFAULT 0 COMMENT '0=正常 1=隐藏',
  created_at BIGINT NOT NULL DEFAULT 0,
  updated_at BIGINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_contract (contract)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- item：可交易标的，ERC20/1155 按 tokenId 一条，721 按合约一条
CREATE TABLE IF NOT EXISTS item (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  name VARCHAR(64) NOT NULL,
  type INT NOT NULL COMMENT '1=ERC20(GMT) 2=ERC1155(box) 3=ERC721(badge)',
  contract VARCHAR(64) NOT NULL DEFAULT '',
  token_id BIGINT NOT NULL DEFAULT 0 COMMENT '1155 的 tokenId，721/20 为 0',
  chain_scale BIGINT NOT NULL DEFAULT 1 COMMENT '1 个系统单位对应的链上最小单位数，GMT(8位小数)=1000000',
  image_prefix VARCHAR(128) NOT NULL DEFAULT '',
  traits_json TEXT COMMENT 'trait 槽位定义 JSON（槽位↔属性名映射 + 值编码表，per-collection）',
  collection_id BIGINT NOT NULL DEFAULT 0 COMMENT '所属 collection.id，0=未归属',
  state INT NOT NULL DEFAULT 0 COMMENT '0=不扫块 1=扫块',
  created_at BIGINT NOT NULL DEFAULT 0,
  updated_at BIGINT NOT NULL DEFAULT 0,
  KEY idx_collection (collection_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 用户资产：available/frozen 均为系统单位（GMT 的 100 = 1 GMT）
CREATE TABLE IF NOT EXISTS user_asset (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  item_id BIGINT NOT NULL,
  available BIGINT NOT NULL DEFAULT 0 COMMENT '可用(系统单位)',
  frozen BIGINT NOT NULL DEFAULT 0 COMMENT '冻结(系统单位)',
  created_at BIGINT NOT NULL DEFAULT 0,
  updated_at BIGINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_user_item (user_id, item_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- NFT：token_id 是链上 tokenId，不是本表主键 id
CREATE TABLE IF NOT EXISTS nft (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  item_id BIGINT NOT NULL,
  contract VARCHAR(64) NOT NULL,
  token_id BIGINT NOT NULL,
  owner_id BIGINT NOT NULL DEFAULT 0,
  state INT NOT NULL DEFAULT 0 COMMENT '0可用 1挂单中 2提现中',
  order_id BIGINT NOT NULL DEFAULT 0,
  image VARCHAR(128) DEFAULT NULL COMMENT 'nft 图片',
  metadata TEXT COMMENT 'nft 原始 metadata JSON',
  level INT NOT NULL DEFAULT 0 COMMENT '等级(专用列)',
  v1 INT NOT NULL DEFAULT 0 COMMENT 'trait 槽位1',
  v2 INT NOT NULL DEFAULT 0 COMMENT 'trait 槽位2',
  v3 INT NOT NULL DEFAULT 0 COMMENT 'trait 槽位3',
  v4 INT NOT NULL DEFAULT 0 COMMENT 'trait 槽位4',
  v5 INT NOT NULL DEFAULT 0 COMMENT 'trait 槽位5',
  v6 INT NOT NULL DEFAULT 0 COMMENT 'trait 槽位6',
  v7 INT NOT NULL DEFAULT 0 COMMENT 'trait 槽位7',
  v8 INT NOT NULL DEFAULT 0 COMMENT 'trait 槽位8',
  v9 INT NOT NULL DEFAULT 0 COMMENT 'trait 槽位9',
  v10 INT NOT NULL DEFAULT 0 COMMENT 'trait 槽位10',
  v11 INT NOT NULL DEFAULT 0 COMMENT 'trait 槽位11',
  v12 INT NOT NULL DEFAULT 0 COMMENT 'trait 槽位12',
  v13 INT NOT NULL DEFAULT 0 COMMENT 'trait 槽位13',
  v14 INT NOT NULL DEFAULT 0 COMMENT 'trait 槽位14',
  v15 INT NOT NULL DEFAULT 0 COMMENT 'trait 槽位15',
  str VARCHAR(255) NOT NULL DEFAULT '' COMMENT 'trait 兜底',
  created_at BIGINT NOT NULL DEFAULT 0,
  updated_at BIGINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_contract_token (contract, token_id),
  KEY idx_owner (owner_id),
  KEY idx_item_state (item_id, state),
  KEY idx_item_level (item_id, level)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 挂单：amount 是剩余可售数量，部分成交后递减
CREATE TABLE IF NOT EXISTS `order` (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  seller_id BIGINT NOT NULL,
  item_id BIGINT NOT NULL,
  nft_id BIGINT NOT NULL DEFAULT 0 COMMENT '721 挂单用，0 表示同质化资产',
  amount BIGINT NOT NULL DEFAULT 0 COMMENT '同质化数量(系统单位)',
  price BIGINT NOT NULL COMMENT '单价 GMT(系统单位)',
  state INT NOT NULL DEFAULT 0 COMMENT '0挂单中 1已成交 2已取消',
  buyer_id BIGINT NOT NULL DEFAULT 0,
  created_at BIGINT NOT NULL DEFAULT 0,
  updated_at BIGINT NOT NULL DEFAULT 0,
  KEY idx_item_price (item_id, price),
  KEY idx_seller (seller_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 成交流水：只增不改；usd_price 为成交瞬间 GMT 的美元单价 ×1e6（5600 = $0.0056）
CREATE TABLE IF NOT EXISTS trade (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  order_id BIGINT NOT NULL,
  item_id BIGINT NOT NULL,
  collection_id BIGINT NOT NULL DEFAULT 0 COMMENT '所属 collection，冗余自 item',
  nft_id BIGINT NOT NULL DEFAULT 0,
  amount BIGINT NOT NULL DEFAULT 0,
  price BIGINT NOT NULL,
  total BIGINT NOT NULL COMMENT '总价 GMT(系统单位)',
  fee BIGINT NOT NULL DEFAULT 0 COMMENT '手续费(GMT系统单位)',
  seller_id BIGINT NOT NULL,
  buyer_id BIGINT NOT NULL,
  usd_price BIGINT NOT NULL DEFAULT 0 COMMENT '成交时 GMT 美元价 ×1e6，5600=0.0056USD',
  usd_value BIGINT NOT NULL DEFAULT 0 COMMENT '成交总额折美元 ×1e6',
  usd_price_ts BIGINT NOT NULL DEFAULT 0 COMMENT '价格快照时间(毫秒)',
  created_at BIGINT NOT NULL DEFAULT 0,
  KEY idx_created_item (created_at, item_id),
  KEY idx_collection_created (collection_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 提现：state 4 为超限转人工，err_msg 落库前截断 256
CREATE TABLE IF NOT EXISTS withdraw (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  item_id BIGINT NOT NULL,
  nft_id BIGINT NOT NULL DEFAULT 0,
  amount BIGINT NOT NULL DEFAULT 0 COMMENT '同质化数量(系统单位)',
  fee BIGINT NOT NULL DEFAULT 0 COMMENT '手续费(GMT系统单位)',
  to_addr VARCHAR(64) NOT NULL,
  tx_hash VARCHAR(128) NOT NULL DEFAULT '',
  state INT NOT NULL DEFAULT 0 COMMENT '0待上链 1广播中 2成功 3失败 4超限人工',
  retry_count INT NOT NULL DEFAULT 0,
  nonce BIGINT NOT NULL DEFAULT -1,
  err_msg VARCHAR(256) NOT NULL DEFAULT '',
  created_at BIGINT NOT NULL DEFAULT 0,
  updated_at BIGINT NOT NULL DEFAULT 0,
  KEY idx_state (state)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 余额流水
CREATE TABLE IF NOT EXISTS balance_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  item_id BIGINT NOT NULL,
  change_amount BIGINT NOT NULL COMMENT '变动(系统单位, 可正可负)',
  balance_after BIGINT NOT NULL DEFAULT 0,
  biz_type INT NOT NULL COMMENT '1充值 2挂单冻结 3成交 4取消解冻 5提现 6手续费',
  ref_id BIGINT NOT NULL DEFAULT 0,
  created_at BIGINT NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 平台热钱包
CREATE TABLE IF NOT EXISTS chain_account (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  address VARCHAR(64) NOT NULL,
  encrypted_private_key VARCHAR(512) NOT NULL DEFAULT '',
  chain_id BIGINT NOT NULL DEFAULT 0,
  state INT NOT NULL DEFAULT 0,
  created_at BIGINT NOT NULL DEFAULT 0,
  updated_at BIGINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_address (address)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 充值扫块流水，uk_tx_log 保证同一笔不会被重复入账
CREATE TABLE IF NOT EXISTS deposit_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tx_hash VARCHAR(128) NOT NULL,
  log_index INT NOT NULL,
  block_number BIGINT NOT NULL DEFAULT 0 COMMENT '块号',
  block_time BIGINT NOT NULL DEFAULT 0 COMMENT '块时间戳(秒)',
  from_addr VARCHAR(64) NOT NULL DEFAULT '' COMMENT '转出地址',
  to_addr VARCHAR(64) NOT NULL DEFAULT '' COMMENT '转入地址(主地址)',
  contract VARCHAR(64) NOT NULL DEFAULT '' COMMENT '合约地址',
  token_id BIGINT NOT NULL DEFAULT 0 COMMENT 'tokenId，ERC20为0',
  amount VARCHAR(64) NOT NULL DEFAULT '' COMMENT '原始数量(wei字符串/整数)',
  json_data TEXT COMMENT '原始事件完整信息(JSON)',
  created_at BIGINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_tx_log (tx_hash, log_index),
  KEY idx_block (block_number),
  KEY idx_from (from_addr)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 键值配置：扫块游标 deposit_scan_block、GMT 美元价 gmt_usd_price / gmt_usd_price_ts
CREATE TABLE IF NOT EXISTS sys_kv (
  k VARCHAR(64) PRIMARY KEY,
  v VARCHAR(256) NOT NULL DEFAULT ''
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

SET FOREIGN_KEY_CHECKS = 1;
