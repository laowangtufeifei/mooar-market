package com.mooar.market.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 按 collection 分组的成交统计与明细
 */
@Data
public class CollectionTradeGroupVO {
    private Long collectionId;
    private String contract;
    private String name;
    private Long tradeCount;
    private Long tradeAmount;
    private Long gmtTotal;
    private Long usdTotal;
    private Long feeTotal;
    /** 按天拆分，date 倒序（最新在前）；仅 detail=false 时返回，detail=true 不返回该字段 */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private List<CollectionTradeDayVO> days = new ArrayList<>();
    private List<TradeDetailRow> trades = new ArrayList<>();
}
