package com.mooar.market.dto;

import lombok.Data;

/**
 * 单个 collection 的单日成交汇总
 */
@Data
public class CollectionTradeDayVO {
    /** yyyy-MM-dd，按 market.admin.statsZone 折算 */
    private String date;
    /** 当天 00:00 的时间戳(毫秒) */
    private Long dayStart;
    /** 成交笔数 */
    private Long tradeCount;
    /** 成交数量，1155 为件数累加 */
    private Long tradeAmount;
    /** 成交总额，单位分 */
    private Long gmtTotal;
    /** 成交额折美元 ×1e6 */
    private Long usdTotal;
    /** 当天成交涉及的 NFT 数量：721 按 nft_id 去重，1155 按 item_id 去重 */
    private Long nftCount;
}
