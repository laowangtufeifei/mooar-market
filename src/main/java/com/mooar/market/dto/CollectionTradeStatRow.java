package com.mooar.market.dto;

import lombok.Data;

/**
 * 按 天 + collection 汇总的成交统计
 */
@Data
public class CollectionTradeStatRow {
    /** 距 1970-01-01 的天数，按统计时区折算 */
    private Long dayIndex;
    private Long collectionId;
    private Long tradeCount;
    private Long tradeAmount;
    private Long gmtTotal;
    private Long usdTotal;
    private Long feeTotal;
    /** 当天该 collection 成交涉及的 NFT 数量 */
    private Long nftCount;
}
