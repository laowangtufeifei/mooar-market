package com.mooar.market.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * collection 维度成交统计：detail=false 时每个 collection 下按天拆分，detail=true 时只给成交明细（时间倒序）
 */
@Data
public class CollectionTradeStatsVO {
    private Long from;
    private Long to;
    private String contract;
    private Boolean detail;
    /** 明细模式：符合时间与 collection 条件的总笔数，用于分页；仅 detail=true 时返回 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Long total;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer page;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer pageSize;
    /** 明细分页是否还有下一页；仅 detail=true 时返回 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Boolean truncated;
    /** 全部 collection 合计 */
    private Long tradeCount;
    private Long tradeAmount;
    private Long gmtTotal;
    private Long usdTotal;
    private Long feeTotal;
    /** 按 collection 分组，组内含按天汇总与可选的成交明细 */
    private List<CollectionTradeGroupVO> collections = new ArrayList<>();
}
