package com.oil.system.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.oil.system.annotation.OperationLog;
import com.oil.system.dto.Result;
import com.oil.system.entity.Product;
import com.oil.system.service.ProductService;
import com.oil.system.util.SensitiveDataUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/product")
@RequiredArgsConstructor
@CrossOrigin
public class ProductController {

    private final ProductService productService;

    @Value("${jwt.secret}")
    private String jwtSecret;

    /**
     * 分页查询商品
     */
    @GetMapping("/page")
    public Result<Page<Product>> page(@RequestParam(defaultValue = "1") Integer current,
                                       @RequestParam(defaultValue = "10") Integer size,
                                       @RequestParam(required = false) String name,
                                       @RequestParam(required = false) Long categoryId,
                                       @RequestHeader(value = "Authorization", required = false) String authHeader) {
        LambdaQueryWrapper<Product> wrapper = new LambdaQueryWrapper<>();
        if (name != null && !name.isEmpty()) {
            wrapper.like(Product::getName, name);
        }
        if (categoryId != null) {
            wrapper.eq(Product::getCategoryId, categoryId);
        }
        // 按创建时间倒序排列，新增的商品显示在最前面
        wrapper.orderByDesc(Product::getCreateTime);
        Page<Product> page = productService.page(new Page<>(current, size), wrapper);

        // 非管理员脱敏成本价
        if (!SensitiveDataUtil.isAdmin(authHeader, jwtSecret)) {
            SensitiveDataUtil.maskProducts(page.getRecords());
        }

        return Result.success(page);
    }

    /**
     * 根据编码查询商品
     */
    @GetMapping("/code/{code}")
    public Result<Product> getByCode(@PathVariable String code,
                                     @RequestHeader(value = "Authorization", required = false) String authHeader) {
        LambdaQueryWrapper<Product> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Product::getCode, code);
        Product product = productService.getOne(wrapper);
        if (!SensitiveDataUtil.isAdmin(authHeader, jwtSecret)) {
            SensitiveDataUtil.maskProduct(product);
        }
        return Result.success(product);
    }

    /**
     * 新增商品
     */
    @PostMapping
    @OperationLog(module = "商品管理", action = "新增")
    public Result<Void> save(@RequestBody Product product) {
        productService.save(product);
        // 生成二维码
        productService.generateQrCode(product.getId());
        return Result.success();
    }

    /**
     * 更新商品
     */
    @PutMapping
    @OperationLog(module = "商品管理", action = "修改", targetEntity = Product.class)
    public Result<Void> update(@RequestBody Product product) {
        productService.updateById(product);
        return Result.success();
    }

    /**
     * 删除商品
     */
    @DeleteMapping("/{id}")
    @OperationLog(module = "商品管理", action = "删除", targetEntity = Product.class)
    public Result<Void> delete(@PathVariable Long id) {
        productService.removeById(id);
        return Result.success();
    }

    /**
     * 批量删除商品
     */
    @DeleteMapping("/batch")
    @OperationLog(module = "商品管理", action = "批量删除", targetEntity = Product.class)
    public Result<Void> deleteBatch(@RequestBody java.util.List<Long> ids) {
        productService.removeByIds(ids);
        return Result.success();
    }

    /**
     * 生成商品二维码
     */
    @PostMapping("/qrcode/{id}")
    @OperationLog(module = "商品管理", action = "生成二维码")
    public Result<String> generateQrCode(@PathVariable Long id) {
        String qrCodePath = productService.generateQrCode(id);
        return Result.success(qrCodePath);
    }

    /**
     * 获取商品二维码
     */
    @GetMapping("/qrcode/{id}")
    public Result<String> getQrCode(@PathVariable Long id) {
        Product product = productService.getById(id);
        if (product == null) {
            return Result.error("商品不存在");
        }
        return Result.success(product.getQrcodePath());  // 注意：实体类字段是qrcodePath
    }
}
