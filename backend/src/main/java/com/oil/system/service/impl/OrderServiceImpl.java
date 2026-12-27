package com.oil.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.oil.system.dto.OrderDTO;
import com.oil.system.dto.OrderItemDTO;
import com.oil.system.entity.*;
import com.oil.system.mapper.ProductMapper;
import com.oil.system.mapper.OrdersMapper;
import com.oil.system.service.*;
import com.oil.system.vo.OrderDetailVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class OrderServiceImpl extends ServiceImpl<OrdersMapper, Orders> implements OrderService {

    private final ProductService productService;
    private final OrderItemService orderItemService;
    private final CustomerService customerService;
    private final ProductMapper productMapper;

    @Override
    @Transactional
    public Orders createOrder(OrderDTO orderDTO) {
        // 计算订单总金额
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (OrderItemDTO itemDTO : orderDTO.getItems()) {
            validateQuantity(itemDTO);
            // 优先使用商品编码查询，如果没有编码则使用ID查询
            Product product = null;
            if (itemDTO.getProductCode() != null && !itemDTO.getProductCode().isEmpty()) {
                // 通过商品编码查询
                product = productService.lambdaQuery()
                        .eq(Product::getCode, itemDTO.getProductCode())
                        .one();
            } else if (itemDTO.getProductId() != null) {
                // 通过商品ID查询
                product = productService.getById(itemDTO.getProductId());
            }

            if (product == null) {
                String identifier = itemDTO.getProductCode() != null ? itemDTO.getProductCode() : String.valueOf(itemDTO.getProductId());
                throw new RuntimeException("商品不存在: " + identifier);
            }
            // 检查库存
            if (product.getStock() < itemDTO.getQuantity()) {
                throw new RuntimeException("商品库存不足: " + product.getName() + " (库存: " + product.getStock() + ")");
            }

            // 使用实际售价计算小计，如果没有实际售价则使用标准价格
            BigDecimal finalPrice = itemDTO.getActualPrice() != null ? itemDTO.getActualPrice() : product.getPrice();
            BigDecimal subtotal = finalPrice.multiply(new BigDecimal(itemDTO.getQuantity()));
            totalAmount = totalAmount.add(subtotal);
        }

        // 创建订单
        Orders order = new Orders();
        order.setOrderNo(generateOrderNo());
        order.setCustomerId(orderDTO.getCustomerId());
        order.setCustomerName(orderDTO.getCustomerName());
        order.setPaymentType(orderDTO.getPaymentType());
        order.setRemark(orderDTO.getRemark());
        order.setTotalAmount(totalAmount);

        // 如果DTO中传递了创建时间，使用自定义时间（管理员功能）
        if (orderDTO.getCreateTime() != null) {
            order.setCreateTime(orderDTO.getCreateTime());
        }

        // 保存订单
        save(order);

        // 保存订单明细并扣减库存
        for (OrderItemDTO itemDTO : orderDTO.getItems()) {
            // 优先使用商品编码查询，如果没有编码则使用ID查询
            Product product = null;
            if (itemDTO.getProductCode() != null && !itemDTO.getProductCode().isEmpty()) {
                product = productService.lambdaQuery()
                        .eq(Product::getCode, itemDTO.getProductCode())
                        .one();
            } else if (itemDTO.getProductId() != null) {
                product = productService.getById(itemDTO.getProductId());
            }

            if (product != null) {
                // 使用实际售价，如果没有则使用标准价格
                BigDecimal finalPrice = itemDTO.getActualPrice() != null ? itemDTO.getActualPrice() : product.getPrice();

                OrderItem item = new OrderItem();
                item.setOrderId(order.getId());
                item.setProductId(product.getId());
                item.setProductName(product.getName());
                item.setProductCode(product.getCode());
                item.setProductSpec(product.getSpec());
                item.setUnit(product.getUnit());
                item.setPrice(product.getPrice());  // 保存标准价格
                item.setActualPrice(finalPrice);    // 保存实际成交价格
                item.setQuantity(itemDTO.getQuantity());
                item.setSubtotal(finalPrice.multiply(new BigDecimal(itemDTO.getQuantity())));

                // 计算利润（使用实际售价计算）
                if (product.getCost() != null) {
                    item.setCost(product.getCost());
                    BigDecimal profit = finalPrice
                            .subtract(product.getCost())
                            .multiply(new BigDecimal(itemDTO.getQuantity()));
                    item.setProfit(profit);
                } else {
                    item.setCost(null);
                    item.setProfit(null);
                }

                orderItemService.save(item);

                // 扣减库存
                decreaseStockOrThrow(product, itemDTO.getQuantity());
            }
        }

        return order;
    }

    @Override
    @Transactional
    public Orders updateOrder(Long orderId, OrderDTO orderDTO) {
        // 查询原订单
        Orders oldOrder = baseMapper.selectActiveByIdForUpdate(orderId);
        if (oldOrder == null) {
            throw new RuntimeException("订单不存在");
        }

        // 查询原订单明细
        List<OrderItem> oldItems = orderItemService.lambdaQuery()
                .eq(OrderItem::getOrderId, orderId)
                .list();

        // 恢复原订单商品的库存
        for (OrderItem oldItem : oldItems) {
            if (oldItem.getProductId() != null && oldItem.getQuantity() != null && oldItem.getQuantity() > 0) {
                productMapper.increaseStock(oldItem.getProductId(), oldItem.getQuantity());
            }
        }

        // 删除原订单明细
        orderItemService.remove(
                new LambdaQueryWrapper<OrderItem>().eq(OrderItem::getOrderId, orderId)
        );

        // 计算新订单总金额
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (OrderItemDTO itemDTO : orderDTO.getItems()) {
            validateQuantity(itemDTO);
            Product product = null;
            if (itemDTO.getProductCode() != null && !itemDTO.getProductCode().isEmpty()) {
                product = productService.lambdaQuery()
                        .eq(Product::getCode, itemDTO.getProductCode())
                        .one();
            } else if (itemDTO.getProductId() != null) {
                product = productService.getById(itemDTO.getProductId());
            }

            if (product == null) {
                String identifier = itemDTO.getProductCode() != null ? itemDTO.getProductCode() : String.valueOf(itemDTO.getProductId());
                throw new RuntimeException("商品不存在: " + identifier);
            }
            // 检查库存
            if (product.getStock() < itemDTO.getQuantity()) {
                throw new RuntimeException("商品库存不足: " + product.getName() + " (库存: " + product.getStock() + ")");
            }
            // 使用实际售价计算小计，如果没有实际售价则使用标准价格
            BigDecimal finalPrice = itemDTO.getActualPrice() != null ? itemDTO.getActualPrice() : product.getPrice();
            BigDecimal subtotal = finalPrice.multiply(new BigDecimal(itemDTO.getQuantity()));
            totalAmount = totalAmount.add(subtotal);
        }

        // 更新订单主表
        oldOrder.setCustomerId(orderDTO.getCustomerId());
        oldOrder.setCustomerName(orderDTO.getCustomerName());
        oldOrder.setPaymentType(orderDTO.getPaymentType());
        oldOrder.setRemark(orderDTO.getRemark());
        oldOrder.setTotalAmount(totalAmount);

        // 如果DTO中传递了创建时间，更新创建时间（管理员功能）
        if (orderDTO.getCreateTime() != null) {
            oldOrder.setCreateTime(orderDTO.getCreateTime());
        }

        updateById(oldOrder);

        // 保存新订单明细并扣减库存
        for (OrderItemDTO itemDTO : orderDTO.getItems()) {
            Product product = null;
            if (itemDTO.getProductCode() != null && !itemDTO.getProductCode().isEmpty()) {
                product = productService.lambdaQuery()
                        .eq(Product::getCode, itemDTO.getProductCode())
                        .one();
            } else if (itemDTO.getProductId() != null) {
                product = productService.getById(itemDTO.getProductId());
            }

            if (product != null) {
                // 使用实际售价，如果没有则使用标准价格
                BigDecimal finalPrice = itemDTO.getActualPrice() != null ? itemDTO.getActualPrice() : product.getPrice();

                OrderItem item = new OrderItem();
                item.setOrderId(orderId);
                item.setProductId(product.getId());
                item.setProductName(product.getName());
                item.setProductCode(product.getCode());
                item.setProductSpec(product.getSpec());
                item.setUnit(product.getUnit());
                item.setPrice(product.getPrice());
                item.setActualPrice(finalPrice);    // 保存实际成交价格
                item.setQuantity(itemDTO.getQuantity());
                item.setSubtotal(finalPrice.multiply(new BigDecimal(itemDTO.getQuantity())));

                // 计算利润（使用实际售价计算）
                if (product.getCost() != null) {
                    item.setCost(product.getCost());
                    BigDecimal profit = finalPrice
                            .subtract(product.getCost())
                            .multiply(new BigDecimal(itemDTO.getQuantity()));
                    item.setProfit(profit);
                } else {
                    item.setCost(null);
                    item.setProfit(null);
                }

                orderItemService.save(item);

                // 扣减库存
                decreaseStockOrThrow(product, itemDTO.getQuantity());
            }
        }

        return oldOrder;
    }

    @Override
    public void scanProduct(String productCode) {
        // 扫码逻辑，可以在前端实现
    }

    @Override
    public OrderDetailVO getOrderDetail(Long orderId) {
        // 查询订单基本信息
        Orders order = getById(orderId);
        if (order == null) {
            throw new RuntimeException("订单不存在");
        }

        // 查询订单明细
        List<OrderItem> items = orderItemService.lambdaQuery()
                .eq(OrderItem::getOrderId, orderId)
                .list();

        // 组装返回结果
        OrderDetailVO detailVO = new OrderDetailVO();
        detailVO.setOrder(order);
        detailVO.setItems(items);

        return detailVO;
    }

    @Override
    @Transactional
    public boolean deleteOrder(Long orderId) {
        if (orderId == null || !super.removeById(orderId)) {
            return false;
        }
        restoreStockForOrder(orderId);
        return true;
    }

    @Override
    @Transactional
    public boolean deleteOrders(Collection<Long> orderIds) {
        if (orderIds == null || orderIds.isEmpty()) {
            return false;
        }

        Set<Long> uniqueIds = new HashSet<>(orderIds);
        boolean removedAny = false;
        for (Long orderId : uniqueIds) {
            if (orderId != null && super.removeById(orderId)) {
                restoreStockForOrder(orderId);
                removedAny = true;
            }
        }
        return removedAny;
    }

    private void restoreStockForOrder(Long orderId) {
        List<OrderItem> items = orderItemService.lambdaQuery()
                .eq(OrderItem::getOrderId, orderId)
                .list();
        for (OrderItem item : items) {
            if (item.getProductId() != null && item.getQuantity() != null && item.getQuantity() > 0) {
                productMapper.increaseStock(item.getProductId(), item.getQuantity());
            }
        }
    }

    private void validateQuantity(OrderItemDTO itemDTO) {
        if (itemDTO == null || itemDTO.getQuantity() == null || itemDTO.getQuantity() <= 0) {
            throw new RuntimeException("商品数量必须大于0");
        }
    }

    private void decreaseStockOrThrow(Product product, Integer quantity) {
        if (productMapper.decreaseStockIfAvailable(product.getId(), quantity) != 1) {
            throw new RuntimeException("商品库存不足或库存已变化，请刷新后重试: " + product.getName());
        }
    }

    private String generateOrderNo() {
        return "ORD" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
    }
}
