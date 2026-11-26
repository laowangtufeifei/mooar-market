package com.mooar.market.entity;

import lombok.Data;

@Data
public class Trade {
    private Long id;
    private Long orderId;
    private Long itemId;
    private Long collectionId;
    private Long nftId;
    private Long amount;
    private Long price;
    private Long total;
    private Long fee;
    private Long sellerId;
    private Long buyerId;
    private Long usdPrice;
    private Long usdValue;
    private Long usdPriceTs;
    private Long createdAt;
}
