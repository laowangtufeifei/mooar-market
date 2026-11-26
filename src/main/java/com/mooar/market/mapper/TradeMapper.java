package com.mooar.market.mapper;

import com.mooar.market.dto.CollectionTradeStatRow;
import com.mooar.market.dto.TradeDetailRow;
import com.mooar.market.dto.TradeStatRow;
import com.mooar.market.entity.Trade;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

public interface TradeMapper {

    @Insert("INSERT INTO trade (order_id, item_id, collection_id, nft_id, amount, price, total, fee, seller_id, buyer_id, " +
            "usd_price, usd_value, usd_price_ts, created_at) " +
            "VALUES (#{orderId}, #{itemId}, #{collectionId}, #{nftId}, #{amount}, #{price}, #{total}, #{fee}, #{sellerId}, #{buyerId}, " +
            "#{usdPrice}, #{usdValue}, #{usdPriceTs}, #{createdAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Trade trade);

    /**
     * 按 item + 天聚合成交量，天按传入的时区偏移折算，避免依赖数据库会话时区
     */
    @Select("<script>SELECT item_id AS itemId, " +
            "((created_at + #{tzOffsetMs}) DIV 86400000) AS dayIndex, " +
            "COUNT(*) AS tradeCount, IFNULL(SUM(amount), 0) AS tradeAmount, IFNULL(SUM(total), 0) AS tradeValue " +
            "FROM trade WHERE created_at &gt;= #{fromMs} AND created_at &lt; #{toMs} " +
            "<if test='itemId != null'>AND item_id = #{itemId} </if>" +
            "GROUP BY item_id, dayIndex ORDER BY item_id, dayIndex</script>")
    List<TradeStatRow> selectStats(Map<String, Object> params);

    /**
     * 按 天 + collection 汇总，时间含首不含尾；collectionId 为空时返回全部 collection。
     * 天按 tzOffsetMs 折算成距 1970 的天数，避免依赖数据库会话时区；
     * nftCount 对 721 按 nft_id 去重、对 1155 按 item_id 去重（1155 的 nft_id 恒为 0）
     */
    @Select("<script>SELECT ((created_at + #{tzOffsetMs}) DIV 86400000) AS dayIndex, " +
            "collection_id AS collectionId, COUNT(*) AS tradeCount, " +
            "COALESCE(SUM(amount), 0) AS tradeAmount, COALESCE(SUM(total), 0) AS gmtTotal, " +
            "COALESCE(SUM(usd_value), 0) AS usdTotal, COALESCE(SUM(fee), 0) AS feeTotal, " +
            "COUNT(DISTINCT IF(nft_id &gt; 0, CONCAT('n', nft_id), CONCAT('i', item_id))) AS nftCount " +
            "FROM trade WHERE created_at &gt;= #{from} AND created_at &lt; #{to} " +
            "<if test='collectionId != null'>AND collection_id = #{collectionId} </if>" +
            "GROUP BY dayIndex, collection_id ORDER BY dayIndex DESC, gmtTotal DESC</script>")
    List<CollectionTradeStatRow> selectCollectionStats(@Param("from") long from, @Param("to") long to,
                                                       @Param("collectionId") Long collectionId,
                                                       @Param("tzOffsetMs") long tzOffsetMs);

    /**
     * 明细总笔数，分页用
     */
    @Select("<script>SELECT COUNT(*) FROM trade WHERE created_at &gt;= #{from} AND created_at &lt; #{to} " +
            "<if test='collectionId != null'>AND collection_id = #{collectionId} </if></script>")
    long countDetails(@Param("from") long from, @Param("to") long to, @Param("collectionId") Long collectionId);

    /**
     * 成交明细，时间倒序；tokenId 721 取 nft 表、1155 取 item 表（trade.nft_id 为 0）
     */
    @Select("<script>SELECT t.id AS tradeId, t.order_id AS orderId, t.collection_id AS collectionId, " +
            "t.item_id AS itemId, i.name AS itemName, t.nft_id AS nftId, " +
            "IF(t.nft_id &gt; 0, n.token_id, i.token_id) AS tokenId, " +
            "t.amount AS amount, t.price AS price, t.total AS total, t.fee AS fee, " +
            "t.usd_value AS usdValue, t.created_at AS createdAt, bu.fid AS buyerFid, su.fid AS sellerFid " +
            "FROM trade t " +
            "LEFT JOIN `user` bu ON bu.id = t.buyer_id " +
            "LEFT JOIN `user` su ON su.id = t.seller_id " +
            "LEFT JOIN nft n ON n.id = t.nft_id " +
            "LEFT JOIN item i ON i.id = t.item_id " +
            "WHERE t.created_at &gt;= #{from} AND t.created_at &lt; #{to} " +
            "<if test='collectionId != null'>AND t.collection_id = #{collectionId} </if>" +
            "ORDER BY t.created_at DESC, t.id DESC LIMIT #{offset}, #{limit}</script>")
    List<TradeDetailRow> selectDetails(@Param("from") long from, @Param("to") long to,
                                       @Param("collectionId") Long collectionId,
                                       @Param("offset") long offset, @Param("limit") int limit);
}
