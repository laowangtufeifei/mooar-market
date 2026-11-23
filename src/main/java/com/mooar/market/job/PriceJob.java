package com.mooar.market.job;

import com.mooar.market.service.PriceFeedService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PriceJob {

    private final PriceFeedService priceFeedService;

    /**
     * 不走 AppShutdown 闸门：汇率只读外部接口、写 sys_kv，
     * 与扫块/提现共用闸门会让慢请求排队阻塞成交主链路
     */
    @Scheduled(fixedDelayString = "#{@marketProperties.price.refreshMs}",
            initialDelayString = "#{@marketProperties.price.initialDelayMs}")
    public void refresh() {
        priceFeedService.refresh();
    }
}
