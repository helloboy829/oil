package com.oil.system.util;

import com.oil.system.entity.OrderItem;
import com.oil.system.entity.Product;
import com.oil.system.vo.OrderDetailVO;

import java.util.List;

/**
 * 敏感数据脱敏工具类 — 成本/利润数据仅管理员可见
 * <p>
 * 普通用户（无有效管理员 token）请求时，将成本价、利润等敏感字段置为 null，
 * 防止通过直接调用接口获取敏感经营数据。
 */
public class SensitiveDataUtil {

    private SensitiveDataUtil() {
    }

    /**
     * 判断请求是否为管理员
     */
    public static boolean isAdmin(String authHeader, String jwtSecret) {
        return JwtUtil.isAdmin(authHeader, jwtSecret);
    }

    /**
     * 脱敏单个商品：非管理员时清空成本价
     */
    public static void maskProduct(Product product) {
        if (product != null) {
            product.setCost(null);
        }
    }

    /**
     * 脱敏商品列表（非管理员时清空每个商品的成本价）
     */
    public static void maskProducts(List<Product> products) {
        if (products == null) return;
        for (Product product : products) {
            maskProduct(product);
        }
    }

    /**
     * 脱敏单个订单明细（非管理员时清空成本价和利润）
     */
    public static void maskOrderItem(OrderItem item) {
        if (item != null) {
            item.setCost(null);
            item.setProfit(null);
        }
    }

    /**
     * 脱敏订单明细列表
     */
    public static void maskOrderItems(List<OrderItem> items) {
        if (items == null) return;
        for (OrderItem item : items) {
            maskOrderItem(item);
        }
    }

    /**
     * 脱敏订单详情（非管理员时清空明细中的成本价和利润）
     */
    public static void maskOrderDetail(OrderDetailVO vo) {
        if (vo != null) {
            maskOrderItems(vo.getItems());
        }
    }
}