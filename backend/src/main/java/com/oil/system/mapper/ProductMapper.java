package com.oil.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.oil.system.entity.Product;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Map;

@Mapper
public interface ProductMapper extends BaseMapper<Product> {
    /**
     * Atomically add stock while ignoring products that have been deleted.
     */
    @Update("UPDATE product SET stock = COALESCE(stock, 0) + #{quantity} WHERE id = #{productId} AND deleted = 0")
    int increaseStock(@Param("productId") Long productId, @Param("quantity") Integer quantity);

    /**
     * Atomically reserve stock only when the product is still active and has enough units.
     */
    @Update("UPDATE product SET stock = stock - #{quantity} " +
            "WHERE id = #{productId} AND deleted = 0 AND stock >= #{quantity} AND #{quantity} > 0")
    int decreaseStockIfAvailable(@Param("productId") Long productId, @Param("quantity") Integer quantity);

    /**
     * 查询商品类别库存分布
     */
    List<Map<String, Object>> selectCategoryStock();

    /**
     * 查询库存不足商品详情（库存 <= 10）
     */
    List<Map<String, Object>> selectLowStockProducts();

    /**
     * 查询库存排行 TOP10
     */
    List<Map<String, Object>> selectStockRank();
}
