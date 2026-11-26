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
 * GMT 价格源：每 5 分钟从币安（失败切 okx）拉 GMTUSDT 价格，换算成「单个 GMT 值多少 USD ×1e6」
 * 写入内存并落 sys_kv；成交时取快照折算 USD 价值，不参与结算
 */
@Service
public class PriceFeedService {

    private static final Logger priceLog = LoggerFactory.getLogger("PRICE_LOG");

    private static final String KEY_PRICE = "gmt_usd_price";
    private static final String KEY_PRICE_TS = "gmt_usd_price_ts";

    /** 系统金额单位：100 = 1 GMT，即两位小数 */
    private static final int SYSTEM_DECIMALS = 2;
    /** 价格单位：1e6 = 1 USD，即 6 位小数 */
    private static final int PRICE_SCALE = 1_000_000;
    /** 合理区间：GMT 单价 $0.000001 ~ $1000，超出视为脏数据 */
    private static final long MIN_PRICE_E6 = 1L;
    private static final long MAX_PRICE_E6 = 1_000_000_000L;

    private final MarketProperties properties;
    private final SysKvMapper sysKvMapper;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private volatile FxPrice snapshot = FxPrice.EMPTY;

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
     * 启动时从 sys_kv 恢复上一次价格，避免冷启动期间成交把美元价值算成 0
     */
    @PostConstruct
    public void loadFromDb() {
        try {
            long priceE6 = parseLong(sysKvMapper.get(KEY_PRICE));
            long ts = parseLong(sysKvMapper.get(KEY_PRICE_TS));
            if (valid(priceE6)) {
                snapshot = new FxPrice(priceE6, ts);
                priceLog.info("价格从 sys_kv 恢复 priceUsdE6={} ts={}", priceE6, ts);
            } else {
                priceLog.warn("sys_kv 无可用价格，等待首次刷新");
            }
        } catch (Exception e) {
            priceLog.warn("读取 sys_kv 价格失败: {}", e.getMessage());
        }
    }

    /**
     * 拉取一次价格：币安优先，失败切 okx，两者都失败保留旧值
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
            FxPrice old = snapshot;
            priceLog.warn("两个源都取价失败，沿用旧价格 priceUsdE6={} ts={}", old.priceE6(), old.ts());
            return;
        }
        long priceE6 = toPriceE6(price);
        if (priceE6 <= 0) {
            priceLog.warn("价格精度不足 6 位小数 priceUsdt={}，沿用旧值", price.toPlainString());
            return;
        }
        if (!valid(priceE6)) {
            priceLog.warn("价格超出合理区间 priceUsdt={} priceUsdE6={}，沿用旧值", price.toPlainString(), priceE6);
            return;
        }
        long ts = System.currentTimeMillis();
        snapshot = new FxPrice(priceE6, ts);
        try {
            sysKvMapper.put(KEY_PRICE, String.valueOf(priceE6));
            sysKvMapper.put(KEY_PRICE_TS, String.valueOf(ts));
        } catch (Exception e) {
            priceLog.warn("价格落 sys_kv 失败 priceUsdE6={}: {}", priceE6, e.getMessage());
        }
        priceLog.info("价格刷新 source={} priceUsdt={} priceUsdE6={}", source, price.toPlainString(), priceE6);
    }

    /**
     * 当前价格快照，成交时取一次保证同批成交口径一致
     */
    public FxPrice current() {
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
     * priceE6 = round(GMT 单价 USD × 1e6)，0.0056 存 5600
     */
    private long toPriceE6(BigDecimal price) {
        try {
            return price.movePointRight(6).setScale(0, RoundingMode.HALF_UP).longValueExact();
        } catch (ArithmeticException e) {
            return 0L;
        }
    }

    private boolean valid(long priceE6) {
        return priceE6 >= MIN_PRICE_E6 && priceE6 <= MAX_PRICE_E6;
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
     * 价格快照：priceE6 为单个 GMT 的美元价 ×1e6，ts 为该价格的拉取时间
     */
    public record FxPrice(long priceE6, long ts) {

        public static final FxPrice EMPTY = new FxPrice(0L, 0L);

        /**
         * 系统金额（100 = 1 GMT）折算成美元 ×1e6，即 total × priceE6 / 100
         */
        public long usdValueE6(long totalSystemAmount) {
            if (priceE6 <= 0 || totalSystemAmount <= 0) {
                return 0L;
            }
            return BigDecimal.valueOf(totalSystemAmount)
                    .multiply(BigDecimal.valueOf(priceE6))
                    .movePointLeft(SYSTEM_DECIMALS)
                    .setScale(0, RoundingMode.HALF_UP)
                    .longValue();
        }
    }
}
