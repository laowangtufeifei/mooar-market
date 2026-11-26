package com.mooar.market.service;

import com.mooar.market.common.BizException;
import com.mooar.market.common.ErrorCode;
import com.mooar.market.config.MarketProperties;
import com.mooar.market.dto.CollectionTradeDayVO;
import com.mooar.market.dto.CollectionTradeGroupVO;
import com.mooar.market.dto.CollectionTradeStatRow;
import com.mooar.market.dto.CollectionTradeStatsVO;
import com.mooar.market.dto.TradeDetailRow;
import com.mooar.market.entity.NftCollection;
import com.mooar.market.mapper.TradeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 财务用的 collection 维度成交统计：每个 collection 下按天拆分（日期倒序），明细按 collection 分组、时间倒序。
 * 日成交几千笔，直接按 trade 聚合，不维护小时汇总表，避免双写一致性成本
 */
@Service
@RequiredArgsConstructor
public class CollectionTradeStatsService {

    private static final int MAX_PAGE_SIZE = 1000;
    private static final String UNKNOWN_NAME = "未分类";
    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final TradeMapper tradeMapper;
    private final CollectionCache collectionCache;
    private final MarketProperties properties;

    /**
     * 时间含首不含尾：[from, to)
     */
    public CollectionTradeStatsVO stats(long from, long to, String contract, boolean detail, int page, int pageSize) {
        if (from <= 0 || to <= 0 || from >= to) {
            throw new BizException(ErrorCode.PARAM_ERROR);
        }
        NftCollection target = resolveCollection(contract);
        Long collectionId = target == null ? null : target.getId();
        ZoneId zone = zone();
        long tzOffsetMs = zone.getRules().getOffset(Instant.ofEpochMilli(from)).getTotalSeconds() * 1000L;

        List<CollectionTradeStatRow> rows = tradeMapper.selectCollectionStats(from, to, collectionId, tzOffsetMs);
        if (collectionId != null && rows.isEmpty()) {
            rows = Collections.singletonList(emptyRow(collectionId));
        }

        Map<Long, CollectionTradeGroupVO> groups = new LinkedHashMap<>();
        long[] sum = new long[5];
        for (CollectionTradeStatRow row : rows) {
            CollectionTradeGroupVO group = groups.computeIfAbsent(row.getCollectionId(),
                    id -> buildGroup(id, emptyRow(id)));
            accumulateGroup(group, row);
            if (!detail && row.getDayIndex() != null) {
                group.getDays().add(buildDay(row, zone));
            }
            sum[0] += value(row.getTradeCount());
            sum[1] += value(row.getTradeAmount());
            sum[2] += value(row.getGmtTotal());
            sum[3] += value(row.getUsdTotal());
            sum[4] += value(row.getFeeTotal());
        }

        for (CollectionTradeGroupVO group : groups.values()) {
            group.getDays().sort(Comparator.<CollectionTradeDayVO>comparingLong(
                    d -> d.getDayStart() == null ? 0L : d.getDayStart()).reversed());
        }

        List<CollectionTradeGroupVO> ordered = new ArrayList<>(groups.values());
        ordered.sort(Comparator.comparingLong((CollectionTradeGroupVO g) -> g.getGmtTotal()).reversed());

        CollectionTradeStatsVO vo = new CollectionTradeStatsVO();
        vo.setFrom(from);
        vo.setTo(to);
        vo.setDetail(detail);
        vo.setContract(target == null ? null : target.getContract());
        vo.getCollections().addAll(ordered);
        vo.setTradeCount(sum[0]);
        vo.setTradeAmount(sum[1]);
        vo.setGmtTotal(sum[2]);
        vo.setUsdTotal(sum[3]);
        vo.setFeeTotal(sum[4]);

        if (detail) {
            fillDetails(vo, groups, from, to, collectionId, page, pageSize);
        }
        return vo;
    }

    private void fillDetails(CollectionTradeStatsVO vo, Map<Long, CollectionTradeGroupVO> groups,
                             long from, long to, Long collectionId, int page, int pageSize) {
        int p = Math.max(page, 1);
        int size = Math.min(Math.max(pageSize, 1), MAX_PAGE_SIZE);
        long total = tradeMapper.countDetails(from, to, collectionId);
        long offset = (long) (p - 1) * size;
        if (total > 0 && offset < total) {
            for (TradeDetailRow detail : tradeMapper.selectDetails(from, to, collectionId, offset, size)) {
                groups.computeIfAbsent(detail.getCollectionId(), id -> buildGroup(id, emptyRow(id)))
                        .getTrades().add(detail);
            }
        }
        vo.setTotal(total);
        vo.setPage(p);
        vo.setPageSize(size);
        vo.setTruncated(offset + size < total);
    }

    private NftCollection resolveCollection(String contract) {
        if (contract == null || contract.isBlank()) {
            return null;
        }
        NftCollection collection = collectionCache.getByContract(contract.trim());
        if (collection == null) {
            throw new BizException(ErrorCode.COLLECTION_NOT_FOUND);
        }
        return collection;
    }

    private CollectionTradeDayVO buildDay(CollectionTradeStatRow row, ZoneId zone) {
        LocalDate date = LocalDate.ofEpochDay(row.getDayIndex());
        CollectionTradeDayVO day = new CollectionTradeDayVO();
        day.setDate(date.format(DAY_FMT));
        day.setDayStart(date.atStartOfDay(zone).toInstant().toEpochMilli());
        day.setTradeCount(value(row.getTradeCount()));
        day.setTradeAmount(value(row.getTradeAmount()));
        day.setGmtTotal(value(row.getGmtTotal()));
        day.setUsdTotal(value(row.getUsdTotal()));
        day.setNftCount(value(row.getNftCount()));
        return day;
    }

    private void accumulateGroup(CollectionTradeGroupVO group, CollectionTradeStatRow row) {
        group.setTradeCount(group.getTradeCount() + value(row.getTradeCount()));
        group.setTradeAmount(group.getTradeAmount() + value(row.getTradeAmount()));
        group.setGmtTotal(group.getGmtTotal() + value(row.getGmtTotal()));
        group.setUsdTotal(group.getUsdTotal() + value(row.getUsdTotal()));
        group.setFeeTotal(group.getFeeTotal() + value(row.getFeeTotal()));
    }

    private CollectionTradeGroupVO buildGroup(Long collectionId, CollectionTradeStatRow row) {
        CollectionTradeGroupVO group = new CollectionTradeGroupVO();
        group.setCollectionId(collectionId);
        group.setTradeCount(value(row.getTradeCount()));
        group.setTradeAmount(value(row.getTradeAmount()));
        group.setGmtTotal(value(row.getGmtTotal()));
        group.setUsdTotal(value(row.getUsdTotal()));
        group.setFeeTotal(value(row.getFeeTotal()));
        NftCollection collection = collectionCache.getById(collectionId);
        if (collection != null) {
            group.setContract(collection.getContract());
            group.setName(collection.getName());
        } else {
            group.setContract("");
            group.setName(UNKNOWN_NAME);
        }
        return group;
    }

    private CollectionTradeStatRow emptyRow(Long collectionId) {
        CollectionTradeStatRow row = new CollectionTradeStatRow();
        row.setCollectionId(collectionId);
        row.setTradeCount(0L);
        row.setTradeAmount(0L);
        row.setGmtTotal(0L);
        row.setUsdTotal(0L);
        row.setFeeTotal(0L);
        row.setNftCount(0L);
        return row;
    }

    private ZoneId zone() {
        try {
            return ZoneId.of(properties.getAdmin().getStatsZone());
        } catch (Exception e) {
            return ZoneId.of("Asia/Shanghai");
        }
    }

    private long value(Long v) {
        return v == null ? 0L : v;
    }
}
