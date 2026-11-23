package com.mooar.market.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mooar.market.config.MarketProperties;
import com.mooar.market.mapper.SysKvMapper;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * GMT 汇率源：每 5 分钟从币安（失败切 okx）拉 GMTUSDT 价格，换算成「1 USD 兑多少 GMT ×1e6」
 * 写入内存并落 sys_kv；成交时取快照折算 USD 价值，不参与结算
 */
@Service
public class PriceFeedService {

    private static final Logger priceLog = LoggerFactory.getLogger("PRICE_LOG");

    private static final String KEY_RATE = "gmt_usd_rate";
    private static final String KEY_RATE_TS = "gmt_usd_rate_ts";

    /** 系统金额单位：100 = 1 GMT，即两位小数 */
    private static final int SYSTEM_DECIMALS = 2;
    /** 汇率单位：1e6 = 1 个 GMT */
    private static final int RATE_SCALE = 1_000_000;
    /** rateE6 = 1e6 / priceUsdt，price 为每 GMT 的 USDT 价 */
    private static final BigDecimal RATE_BASE = BigDecimal.valueOf(RATE_SCALE);
    /** 合理区间：1 USD 兑 0.001 ~ 1e7 个 GMT，超出视为脏数据 */
    private static final long MIN_RATE = 1_000L;
    private static final long MAX_RATE = 10_000_000_000_000L;

    private final MarketProperties properties;
    private final SysKvMapper sysKvMapper;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private volatile FxRate snapshot = FxRate.EMPTY;

    public PriceFeedService(MarketProperties properties, SysKvMapper sysKvMapper) {
        this.properties = properties;
        this.sysKvMapper = sysKvMapper;
        MarketProperties.Price conf = properties.getPrice();
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(conf.getTimeoutMs());
        factory.setReadTimeout(conf.getTimeoutMs());
        this.restTemplate = new RestTemplate(factory);
    }

    /**
     * 启动时从 sys_kv 恢复上一次汇率，避免冷启动期间成交把美元价值算成 0
     */
    @PostConstruct
    public void loadFromDb() {
        try {
            long rate = parseLong(sysKvMapper.get(KEY_RATE));
            long ts = parseLong(sysKvMapper.get(KEY_RATE_TS));
            if (rate >= MIN_RATE && rate <= MAX_RATE) {
                snapshot = new FxRate(rate, ts);
                priceLog.info("汇率从 sys_kv 恢复 rateE6={} ts={}", rate, ts);
            } else {
                priceLog.warn("sys_kv 无可用汇率，等待首次刷新");
            }
        } catch (Exception e) {
            priceLog.warn("读取 sys_kv 汇率失败: {}", e.getMessage());
        }
    }

    /**
     * 拉取一次汇率：币安优先，失败切 okx，两者都失败保留旧值
     */
    public void refresh() {
        String source = "binance";
        BigDecimal price = null;
        try {
            price = fetchBinance();
        } catch (Exception e) {
            priceLog.warn("币安取价失败，切 okx: {}", brief(e));
            source = "okx";
        }
        if (price == null) {
            try {
                price = fetchOkx();
            } catch (Exception e) {
                priceLog.warn("okx 取价失败: {}", brief(e));
            }
        }
        if (price == null) {
            FxRate old = snapshot;
            priceLog.warn("两个源都取价失败，沿用旧汇率 rateE6={} ts={}", old.rateE6(), old.ts());
            return;
        }
        long rate = toRate(price);
        if (rate <= 0) {
            priceLog.warn("汇率换算失败 priceUsdt={}，沿用旧值", price.toPlainString());
            return;
        }
        if (rate < MIN_RATE || rate > MAX_RATE) {
            priceLog.warn("汇率超出合理区间 priceUsdt={} rateE6={}，沿用旧值", price.toPlainString(), rate);
            return;
        }
        long ts = System.currentTimeMillis();
        snapshot = new FxRate(rate, ts);
        try {
            sysKvMapper.put(KEY_RATE, String.valueOf(rate));
            sysKvMapper.put(KEY_RATE_TS, String.valueOf(ts));
        } catch (Exception e) {
            priceLog.warn("汇率落 sys_kv 失败 rateE6={}: {}", rate, e.getMessage());
        }
        priceLog.info("汇率刷新 source={} priceUsdt={} rateE6={} priceUsdE6={}",
                source, price.toPlainString(), rate, snapshot.priceUsdE6());
    }

    /**
     * 当前汇率快照，成交时取一次保证同批成交口径一致
     */
    public FxRate current() {
        return snapshot;
    }

    private BigDecimal fetchBinance() {
        String body = restTemplate.getForObject(properties.getPrice().getBinanceUrl(), String.class);
        JsonNode node = readTree(body);
        return parsePrice(node.path("price").asText(""));
    }

    private BigDecimal fetchOkx() {
        String body = restTemplate.getForObject(properties.getPrice().getOkxUrl(), String.class);
        JsonNode node = readTree(body);
        String code = node.path("code").asText("");
        if (!"0".equals(code)) {
            throw new IllegalStateException("okx code=" + code);
        }
        JsonNode data = node.path("data");
        if (!data.isArray() || data.isEmpty()) {
            throw new IllegalStateException("okx data 为空");
        }
        return parsePrice(data.get(0).path("last").asText(""));
    }

    private JsonNode readTree(String body) {
        if (body == null || body.isBlank()) {
            throw new IllegalStateException("响应为空");
        }
        try {
            return objectMapper.readTree(body);
        } catch (Exception e) {
            throw new IllegalStateException("响应不是合法 JSON: " + cut(body, 200));
        }
    }

    private BigDecimal parsePrice(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalStateException("价格字段为空");
        }
        BigDecimal price = new BigDecimal(text.trim());
        if (price.signum() <= 0) {
            throw new IllegalStateException("非法价格 " + text);
        }
        return price;
    }

    /**
     * rateE6 = round(1e6 / priceUsdt)，价格越低汇率越大，低价币用倒数存精度更高
     */
    private long toRate(BigDecimal price) {
        try {
            return RATE_BASE.divide(price, 0, RoundingMode.HALF_UP).longValueExact();
        } catch (ArithmeticException e) {
            return 0L;
        }
    }

    private long parseLong(String value) {
        if (value == null || value.isBlank()) {
            return 0L;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private String brief(Exception e) {
        return e.getMessage() == null ? e.getClass().getSimpleName() : cut(e.getMessage(), 200);
    }

    private String cut(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max);
    }

    /**
     * 汇率快照：rateE6 为 1 USD 可兑的 GMT 数 ×1e6，ts 为该价格的拉取时间
     */
    public record FxRate(long rateE6, long ts) {

        public static final FxRate EMPTY = new FxRate(0L, 0L);

        /**
         * 系统金额（100 = 1 GMT）折算成美元 ×1e6
         */
        public long usdValueE6(long totalSystemAmount) {
            if (rateE6 <= 0 || totalSystemAmount <= 0) {
                return 0L;
            }
            return BigDecimal.valueOf(totalSystemAmount)
                    .movePointLeft(SYSTEM_DECIMALS)
                    .divide(BigDecimal.valueOf(rateE6).movePointLeft(6), 12, RoundingMode.HALF_UP)
                    .movePointRight(6)
                    .setScale(0, RoundingMode.HALF_UP)
                    .longValue();
        }

        /**
         * 单个 GMT 的美元价 ×1e6，用于日志与核对
         */
        public long priceUsdE6() {
            if (rateE6 <= 0) {
                return 0L;
            }
            BigDecimal rateReal = BigDecimal.valueOf(rateE6).movePointLeft(6);
            return BigDecimal.ONE.divide(rateReal, 12, RoundingMode.HALF_UP)
                    .movePointRight(6)
                    .setScale(0, RoundingMode.HALF_UP)
                    .longValue();
        }
    }
}
