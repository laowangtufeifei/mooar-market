package com.mooar.market.dto;

import lombok.Data;

/**
 * 成交明细行，fid 取自 user.fid（扫块先建的用户为空串）
 */
@Data
public class TradeDetailRow {
    private Long tradeId;
    private Long orderId;
    private Long collectionId;
    private Long itemId;
    private String itemName;
    private Long nftId;
    private Long tokenId;
    private Long amount;
    private Long price;
    private Long total;
    private Long fee;
    private Long usdValue;
    private String buyerFid;
    private String sellerFid;
    private Long createdAt;
}
