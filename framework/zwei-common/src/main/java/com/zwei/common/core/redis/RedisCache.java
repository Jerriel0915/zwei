package com.zwei.common.core.redis;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.BoundSetOperations;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * spring redis 工具类
 *
 * @author zwei
 **/
@SuppressWarnings(value = { "unchecked", "rawtypes" })
@Component
public class RedisCache
{
    private static final Logger log = LoggerFactory.getLogger(RedisCache.class);

    @Autowired
    public RedisTemplate redisTemplate;
    @Autowired
    private CacheSchemaRegistry cacheSchemaRegistry;

    /**
     * 缓存基本的对象，Integer、String、实体类等
     *
     * @param key 缓存的键值
     * @param value 缓存的值
     */
    public <T> void setCacheObject(final String key, final T value)
    {
        validateCacheType(key, value);
        logCacheOperation("WRITE", key, value);
        redisTemplate.opsForValue().set(key, value);
    }

    /**
     * 缓存基本的对象，Integer、String、实体类等
     *
     * @param key 缓存的键值
     * @param value 缓存的值
     * @param timeout 时间
     * @param timeUnit 时间颗粒度
     */
    public <T> void setCacheObject(final String key, final T value, final Integer timeout, final TimeUnit timeUnit)
    {
        validateCacheType(key, value);
        logCacheOperation("WRITE", key, value);
        redisTemplate.opsForValue().set(key, value, timeout, timeUnit);
    }

    /**
     * 设置有效时间
     *
     * @param key Redis键
     * @param timeout 超时时间
     * @return true=设置成功；false=设置失败
     */
    public boolean expire(final String key, final long timeout)
    {
        return expire(key, timeout, TimeUnit.SECONDS);
    }

    /**
     * 设置有效时间
     *
     * @param key Redis键
     * @param timeout 超时时间
     * @param unit 时间单位
     * @return true=设置成功；false=设置失败
     */
    public boolean expire(final String key, final long timeout, final TimeUnit unit)
    {
        return redisTemplate.expire(key, timeout, unit);
    }

    /**
     * 获取有效时间
     *
     * @param key Redis键
     * @return 有效时间
     */
    public long getExpire(final String key)
    {
        return redisTemplate.getExpire(key);
    }

    /**
     * 判断 key是否存在
     *
     * @param key 键
     * @return true 存在 false不存在
     */
    public Boolean hasKey(String key)
    {
        return redisTemplate.hasKey(key);
    }

    /**
     * 获得缓存的基本对象。
     *
     * @param key 缓存键值
     * @return 缓存键值对应的数据
     */
    public <T> T getCacheObject(final String key)
    {
        ValueOperations<String, Object> operation = redisTemplate.opsForValue();
        Object value = operation.get(key);
        Object normalized = normalizeCacheValue(key, value);
        logCacheOperation("READ", key, normalized);
        return (T) normalized;
    }

    public <T> T getCacheObject(final String key, final Class<T> targetType)
    {
        Object value = getCacheObject(key);
        if (value == null) {
            return null;
        }
        if (targetType.isInstance(value)) {
            return targetType.cast(value);
        }
        T converted = tryConvert(value, targetType);
        if (converted != null) {
            log.warn("cache read conversion key={} fromType={} toType={}", key, value.getClass().getName(), targetType.getName());
            return converted;
        }
        log.error("cache read type incompatible key={} actualType={} expectedType={}", key, value.getClass().getName(), targetType.getName());
        return null;
    }

    /**
     * 删除单个对象
     *
     * @param key
     */
    public boolean deleteObject(final String key)
    {
        logCacheOperation("DELETE", key, null);
        return redisTemplate.delete(key);
    }

    /**
     * 删除集合对象
     *
     * @param collection 多个对象
     * @return
     */
    public boolean deleteObject(final Collection collection)
    {
        log.debug("cache operation=DELETE_BATCH keys={}", collection == null ? 0 : collection.size());
        return redisTemplate.delete(collection) > 0;
    }

    /**
     * 缓存List数据
     *
     * @param key 缓存的键值
     * @param dataList 待缓存的List数据
     * @return 缓存的对象
     */
    public <T> long setCacheList(final String key, final List<T> dataList)
    {
        validateCacheType(key, dataList);
        logCacheOperation("WRITE_LIST", key, dataList);
        Long count = redisTemplate.opsForList().rightPushAll(key, dataList);
        return count == null ? 0 : count;
    }

    /**
     * 获得缓存的list对象
     *
     * @param key 缓存的键值
     * @return 缓存键值对应的数据
     */
    public <T> List<T> getCacheList(final String key)
    {
        List<T> list = redisTemplate.opsForList().range(key, 0, -1);
        logCacheOperation("READ_LIST", key, list);
        return list;
    }

    /**
     * 缓存Set
     *
     * @param key 缓存键值
     * @param dataSet 缓存的数据
     * @return 缓存数据的对象
     */
    public <T> BoundSetOperations<String, T> setCacheSet(final String key, final Set<T> dataSet)
    {
        validateCacheType(key, dataSet);
        logCacheOperation("WRITE_SET", key, dataSet);
        BoundSetOperations<String, T> setOperation = redisTemplate.boundSetOps(key);
        Iterator<T> it = dataSet.iterator();
        while (it.hasNext())
        {
            setOperation.add(it.next());
        }
        return setOperation;
    }

    /**
     * 获得缓存的set
     *
     * @param key
     * @return
     */
    public <T> Set<T> getCacheSet(final String key)
    {
        Set<T> set = redisTemplate.opsForSet().members(key);
        logCacheOperation("READ_SET", key, set);
        return set;
    }

    /**
     * 缓存Map
     *
     * @param key
     * @param dataMap
     */
    public <T> void setCacheMap(final String key, final Map<String, T> dataMap)
    {
        validateCacheType(key, dataMap);
        logCacheOperation("WRITE_MAP", key, dataMap);
        if (dataMap != null) {
            redisTemplate.opsForHash().putAll(key, dataMap);
        }
    }

    /**
     * 获得缓存的Map
     *
     * @param key
     * @return
     */
    public <T> Map<String, T> getCacheMap(final String key)
    {
        Map<String, T> map = redisTemplate.opsForHash().entries(key);
        logCacheOperation("READ_MAP", key, map);
        return map;
    }

    /**
     * 往Hash中存入数据
     *
     * @param key Redis键
     * @param hKey Hash键
     * @param value 值
     */
    public <T> void setCacheMapValue(final String key, final String hKey, final T value)
    {
        log.debug("cache operation=WRITE_HASH key={} hashKey={} dataType={}", key, hKey, typeName(value));
        redisTemplate.opsForHash().put(key, hKey, value);
    }

    /**
     * 获取Hash中的数据
     *
     * @param key Redis键
     * @param hKey Hash键
     * @return Hash中的对象
     */
    public <T> T getCacheMapValue(final String key, final String hKey)
    {
        HashOperations<String, String, T> opsForHash = redisTemplate.opsForHash();
        T value = opsForHash.get(key, hKey);
        log.debug("cache operation=READ_HASH key={} hashKey={} dataType={}", key, hKey, typeName(value));
        return value;
    }

    /**
     * 获取多个Hash中的数据
     *
     * @param key Redis键
     * @param hKeys Hash键集合
     * @return Hash对象集合
     */
    public <T> List<T> getMultiCacheMapValue(final String key, final Collection<Object> hKeys)
    {
        List<T> values = redisTemplate.opsForHash().multiGet(key, hKeys);
        log.debug("cache operation=READ_MULTI_HASH key={} hashKeys={} dataType={}", key, hKeys == null ? 0 : hKeys.size(), typeName(values));
        return values;
    }

    /**
     * 删除Hash中的某条数据
     *
     * @param key Redis键
     * @param hKey Hash键
     * @return 是否成功
     */
    public boolean deleteCacheMapValue(final String key, final String hKey)
    {
        log.debug("cache operation=DELETE_HASH key={} hashKey={}", key, hKey);
        return redisTemplate.opsForHash().delete(key, hKey) > 0;
    }

    /**
     * 获得缓存的基本对象列表
     *
     * @param pattern 字符串前缀
     * @return 对象列表
     */
    public Collection<String> keys(final String pattern)
    {
        return redisTemplate.keys(pattern);
    }

    public void registerSchema(String keyPrefix, String expectedTypeName) {
        cacheSchemaRegistry.register(keyPrefix, expectedTypeName);
    }

    public void validateCacheObject(String key, Object value) {
        validateCacheType(key, value);
        logCacheOperation("WRITE_VALIDATE", key, value);
    }

    private void validateCacheType(String key, Object value) {
        if (value == null) {
            return;
        }
        CacheSchemaDefinition schema = cacheSchemaRegistry.match(key).orElse(null);
        if (schema == null) {
            return;
        }
        Class<?> expected = resolveType(schema.getExpectedTypeName());
        if (expected == null) {
            return;
        }
        if (!expected.isAssignableFrom(value.getClass())) {
            throw new IllegalArgumentException("cache type mismatch key=" + key + ", expected=" + expected.getName() + ", actual=" + value.getClass().getName());
        }
    }

    private Object normalizeCacheValue(String key, Object value) {
        if (value == null) {
            return null;
        }
        CacheSchemaDefinition schema = cacheSchemaRegistry.match(key).orElse(null);
        if (schema == null) {
            return value;
        }
        Class<?> expected = resolveType(schema.getExpectedTypeName());
        if (expected == null || expected.isInstance(value)) {
            return value;
        }
        Object converted = tryConvertObject(value, expected);
        if (converted != null) {
            log.warn("cache schema converted key={} fromType={} toType={}", key, value.getClass().getName(), expected.getName());
            return converted;
        }
        log.error("cache schema incompatible key={} expected={} actual={} and entry will be evicted", key, expected.getName(), value.getClass().getName());
        deleteObject(key);
        return null;
    }

    private <T> T tryConvert(Object value, Class<T> targetType) {
        Object converted = tryConvertObject(value, targetType);
        if (converted == null) {
            return null;
        }
        return targetType.cast(converted);
    }

    private Object tryConvertObject(Object value, Class<?> targetType) {
        if (targetType.isInstance(value)) {
            return value;
        }
        if (targetType == String.class) {
            return String.valueOf(value);
        }
        if (targetType == Integer.class && value instanceof Number) {
            return ((Number) value).intValue();
        }
        if (targetType == Long.class && value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (targetType == Double.class && value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        if (targetType == Float.class && value instanceof Number) {
            return ((Number) value).floatValue();
        }
        if (value instanceof JSONObject) {
            return ((JSONObject) value).to(targetType);
        }
        if (value instanceof JSONArray && List.class.isAssignableFrom(targetType)) {
            return ((JSONArray) value).toJavaList(Object.class);
        }
        try {
            return JSON.parseObject(JSON.toJSONString(value), targetType);
        } catch (Exception e) {
            return null;
        }
    }

    private Class<?> resolveType(String className) {
        if (className == null || className.isEmpty()) {
            return null;
        }
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException e) {
            log.warn("cache schema type not found class={}", className);
            return null;
        }
    }

    private void logCacheOperation(String operation, String key, Object value) {
        log.debug("cache operation={} key={} dataType={}", operation, key, typeName(value));
    }

    private String typeName(Object value) {
        return value == null ? "null" : value.getClass().getName();
    }
}
