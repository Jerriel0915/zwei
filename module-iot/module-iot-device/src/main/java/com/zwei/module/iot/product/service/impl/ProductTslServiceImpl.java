package com.zwei.module.iot.product.service.impl;

import com.github.pagehelper.PageHelper;
import com.zwei.common.core.redis.RedisCache;
import com.zwei.framework.manager.CacheWarmupTask;
import com.zwei.iot.core.thing.domain.TslProperty;
import com.zwei.iot.storage.core.IIotStorageRepository;
import com.zwei.module.iot.product.domain.Product;
import com.zwei.module.iot.product.domain.ProductTsl;
import com.zwei.module.iot.product.mapper.ProductMapper;
import com.zwei.module.iot.product.mapper.ProductTslMapper;
import com.zwei.module.iot.product.service.IProductTslService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * 产品物模型定义Service业务层处理
 * 负责产品物模型的查询、缓存预热、持久化变更及存储结构联动更新。
 *
 * @author linx
 * @date 2026-03-14
 */
@Service
@Slf4j
public class ProductTslServiceImpl implements IProductTslService, CacheWarmupTask {
    private final ProductMapper productMapper;
    private final ProductTslMapper productTslMapper;
    private final IIotStorageRepository iotStorageRepository;
    private final RedisCache redisCache;

    private final Random random = new Random();

    private static final String CACHE_KEY_PREFIX = "iot:product:tsl:";
    private static final long EXPIRE_SECONDS = 60 * 60 * 12L;

//    @Autowired
//    private IProductChangeLogService productChangeLogService;

    /**
     * 构造产品物模型服务实现。
     *
     * @param productMapper       产品数据访问组件
     * @param productTslMapper    产品物模型数据访问组件
     * @param redisCache          Redis 缓存组件
     * @param iotStorageRepository 统一存储结构服务
     */
    @Autowired
    ProductTslServiceImpl(ProductMapper productMapper,
                          ProductTslMapper productTslMapper,
                          RedisCache redisCache,
                          IIotStorageRepository iotStorageRepository) {
        this.productMapper = productMapper;
        this.productTslMapper = productTslMapper;
        this.redisCache = redisCache;
        this.iotStorageRepository = iotStorageRepository;
    }

    /**
     * 获取缓存预热任务名称。
     *
     * @return 任务名称
     */
    @Override
    public String getTaskName() {
        return "ProductTslService";
    }

    /**
     * 执行产品物模型缓存预热。
     *
     * @throws InterruptedException 线程休眠被中断时抛出
     */
    @Override
    public void warmup() throws InterruptedException {
        int pageSize = 1_000;
        int pageNo = 1;
        long total = 0;

        while (true) {
            PageHelper.startPage(pageNo, pageSize);
            List<ProductTsl> productTsls = productTslMapper.selectProductTslList(new ProductTsl());

            if (productTsls == null || productTsls.isEmpty()) {
                break;
            }

            redisCache.redisTemplate.executePipelined((RedisCallback<?>) connections -> {
                productTsls.forEach(productTsl -> {
                    if (productTsl == null || productTsl.getProductId() == null) {
                        return;
                    }

                    String cacheKey = CACHE_KEY_PREFIX + productTsl.getProductId();
                    redisCache.validateCacheObject(cacheKey, productTsl);
                    byte[] key = cacheKey.getBytes(StandardCharsets.UTF_8);
                    byte[] value = redisCache.redisTemplate.getValueSerializer().serialize(productTsl);
                    if (value == null) {
                        return;
                    }
                    long expire = EXPIRE_SECONDS + random.nextLong() % 7200;

                    connections.setEx(key, expire, value);
                });
                return null;
            });

            total += productTsls.size();
            pageNo++;

            if (pageNo % 10 == 0) {
                Thread.sleep(100);
            }
        }

        log.info("产品物模型缓存预热结束，总量: {}", total);
    }

    /**
     * 查询产品物模型定义
     *
     * @param productId 产品ID
     * @return 产品物模型定义
     * @throws RuntimeException 查询过程中可能抛出的运行时异常
     */
    @Override
    public ProductTsl selectProductTslByProductId(String productId) {
        String cacheKey = CACHE_KEY_PREFIX + productId;
        ProductTsl productTsl = redisCache.getCacheObject(cacheKey, ProductTsl.class);
        if (productTsl != null) {
            return productTsl;
        }
        productTsl = productTslMapper.selectProductTslByProductId(productId);
        if (productTsl != null) {
            redisCache.setCacheObject(cacheKey, productTsl, 1, TimeUnit.HOURS);
        }
        return productTsl;
    }

    /**
     * 批量查询产品物模型定义并进行缓存回填。
     *
     * @param productIds 产品ID列表
     * @return 产品物模型定义列表
     * @throws RuntimeException 查询过程中可能抛出的运行时异常
     */
    @Override
    public List<ProductTsl> selectProductTslByProductIds(List<String> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Collections.emptyList();
        }

        Map<String, ProductTsl> resultMap = new HashMap<>();
        Set<String> missIdSet = new LinkedHashSet<>();

        for (int i = 0; i < productIds.size(); i++) {
            ProductTsl cachedTsl = redisCache.getCacheObject(CACHE_KEY_PREFIX + productIds.get(i), ProductTsl.class);
            if (cachedTsl != null) {
                resultMap.put(productIds.get(i), cachedTsl);
            } else {
                missIdSet.add(productIds.get(i));
            }
        }

        if (!missIdSet.isEmpty()) {
            List<String> missIds = new ArrayList<>(missIdSet);
            List<ProductTsl> dbValues = productTslMapper.selectProductTslByProductIds(missIds);

            if (dbValues != null && !dbValues.isEmpty()) {
                redisCache.redisTemplate.executePipelined((RedisCallback<?>) connections -> {
                    dbValues.forEach(productTsl -> {
                        if (productTsl == null || productTsl.getProductId() == null) {
                            return;
                        }

                        String cacheKey = CACHE_KEY_PREFIX + productTsl.getProductId();
                        redisCache.validateCacheObject(cacheKey, productTsl);
                        byte[] key = cacheKey.getBytes(StandardCharsets.UTF_8);
                        byte[] value = redisCache.redisTemplate.getValueSerializer().serialize(productTsl);
                        if (value == null) {
                            return;
                        }
                        long expire = EXPIRE_SECONDS + random.nextInt(600);

                        connections.setEx(key, expire, value);
                    });
                    return null;
                });

                for (ProductTsl productTsl : dbValues) {
                    if (productTsl != null && productTsl.getProductId() != null) {
                        resultMap.put(String.valueOf(productTsl.getProductId()), productTsl);
                    }
                }
            }
        }

        List<ProductTsl> results = new ArrayList<>(productIds.size());
        for (String productId : productIds) {
            ProductTsl productTsl = resultMap.get(productId);
            if (productTsl != null) {
                results.add(productTsl);
            }
        }
        return results;
    }

    @Override
    /**
     * 获取指定产品的物模型属性列表。
     *
     * @param productId 产品ID
     * @return 属性定义列表，若产品不存在则返回空集合
     * @throws RuntimeException 查询过程中可能抛出的运行时异常
     */
    public List<TslProperty> selectTslPropertyByProductId(String productId) {
        ProductTsl productTsl = selectProductTslByProductId(productId);
        if (productTsl != null) {
            return productTsl.getTsl().getProperties();
        }
        return Collections.emptyList();
    }

    /**
     * 新增产品物模型定义
     *
     * @param productTsl 产品物模型定义
     * @return 结果
     * @throws RuntimeException 数据写入或结构同步失败时可能抛出的运行时异常
     */
    @Override
    @Transactional
    public int insertProductTsl(ProductTsl productTsl) {
        int result = productTslMapper.insertProductTsl(productTsl);

        // 根据物模型定义更新数据库表结构
        updateDbStructureFromTsl(productTsl);

        if (result > 0 && productTsl.getProductId() != null) {
            redisCache.deleteObject(CACHE_KEY_PREFIX + productTsl.getProductId());
        }

        return result;
    }

    /**
     * 修改产品物模型定义
     *
     * @param productTsl 产品物模型定义
     * @return 结果
     * @throws RuntimeException 数据更新或结构同步失败时可能抛出的运行时异常
     */
    @Override
    @Transactional
    public int updateProductTsl(ProductTsl productTsl) {
        int result = productTslMapper.updateProductTsl(productTsl);

        // 根据物模型定义更新数据库表结构
        updateDbStructureFromTsl(productTsl);

        if (result > 0 && productTsl.getProductId() != null) {
            redisCache.deleteObject(CACHE_KEY_PREFIX + productTsl.getProductId());
        }

        return result;
    }

    /**
     * 删除产品物模型定义
     *
     * @param productId 产品ID
     * @return 结果
     * @throws RuntimeException 删除失败时可能抛出的运行时异常
     */
    @Override
    @Transactional
    public int deleteProductTslByProductId(String productId) {
        // 这里可以添加清理相关数据表结构的逻辑
        // 注意：删除数据表需要谨慎操作

        int result = productTslMapper.deleteProductTslByProductId(productId);
        if (result > 0) {
            redisCache.deleteObject(CACHE_KEY_PREFIX + productId);
        }
        return result;
    }

    /**
     * 根据物模型定义更新数据库表结构
     *
     * @param productTsl 产品物模型定义
     */
    private void updateDbStructureFromTsl(ProductTsl productTsl) {
        try {
            if (productTsl != null && productTsl.getProductId() != null && productTsl.getTsl() != null) {
                Product product = productMapper.selectProductById(productTsl.getProductId());
                if (product == null) {
                    log.error("产品 {} 不存在", productTsl.getProductId());
                    return;
                }

                // 检查是否已存在该产品的物模型，判断是新增还是更新操作
                Integer operationType = 0; // 默认为新增操作
                ProductTsl existingTsl = productTslMapper.selectProductTslByProductId(productTsl.getProductId().toString());
                if (existingTsl != null) {
                    operationType = 1; // 更新操作
                }

//                // 记录变更日志并异步执行表结构更新
//                productChangeLogService.recordTslChangeLog(
//                    productTsl.getProductId(),
//                    product.getProductKey(),
//                    productTsl.getTsl(),
//                    operationType
//                );

                switch (operationType) {
                    case 0:
                        iotStorageRepository.defineThingModel(product.getProductKey(), productTsl.getTsl());
                        break;
                    case 1:
                        iotStorageRepository.updateThingModel(product.getProductKey(), productTsl.getTsl());
                        break;
                }

                log.info("已提交产品 {} 的物模型变更，内容为 {}",
                        productTsl.getProductId(),
                        productTsl.getTsl());
            }
        } catch (Exception e) {
            log.error("提交物模型变更失败: {}", e.getMessage());
            // 即使提交失败，也不影响主流程，但需要提示用户查看变更日志
        }
    }
}
