package com.mooar.market.controller;

import com.mooar.market.common.Result;
import com.mooar.market.dto.CollectionTradeStatsVO;
import com.mooar.market.dto.TradeStatsVO;
import com.mooar.market.service.CollectionTradeStatsService;
import com.mooar.market.service.TradeStatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/stats")
@RequiredArgsConstructor
public class AdminStatsController {

    private final TradeStatsService tradeStatsService;
    private final CollectionTradeStatsService collectionTradeStatsService;

    /**
     * 各 item 的成交统计，支持按天/按月
     */
    @GetMapping("/trade")
    public Result<TradeStatsVO> trade(@RequestParam(defaultValue = TradeStatsService.DAY) String granularity,
                                      @RequestParam(required = false) String from,
                                      @RequestParam(required = false) String to,
                                      @RequestParam(required = false) Long itemId) {
        return Result.ok(tradeStatsService.stats(granularity, from, to, itemId));
    }

    /**
     * 财务统计：按 collection 汇总成交笔数/成交数量/GMT/USDT，detail=true 时附带成交明细
     */
    @GetMapping("/collection-trade")
    public Result<CollectionTradeStatsVO> collectionTrade(@RequestParam(defaultValue = "0") long from,
                                                          @RequestParam(defaultValue = "0") long to,
                                                          @RequestParam(required = false) String contract,
                                                          @RequestParam(defaultValue = "false") boolean detail,
                                                          @RequestParam(defaultValue = "1") int page,
                                                          @RequestParam(defaultValue = "1000") int pageSize) {
        return Result.ok(collectionTradeStatsService.stats(from, to, contract, detail, page, pageSize));
    }
}
