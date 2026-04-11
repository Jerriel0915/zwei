package com.zwei.iot.storage.iotdb.service;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.zwei.iot.core.thing.domain.DeviceProperty;
import com.zwei.iot.core.thing.domain.DevicePropertyCache;
import com.zwei.iot.core.thing.domain.ThingModel;
import com.zwei.iot.core.thing.domain.TslProperty;
import com.zwei.iot.core.thing.domain.enums.TslDataTypeEnum;
import com.zwei.iot.storage.core.IIotStorageRepository;
import com.zwei.iot.storage.iotdb.config.IotDbStorageProperties;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * IoTDB 统一存储实现
 *
 * @author zwei
 */
@Slf4j
public class IoTDbStorageRepositoryImpl implements IIotStorageRepository {

    private final JdbcTemplate jdbcTemplate;
    private final IotDbStorageProperties properties;
    private final MeterRegistry meterRegistry;

    private final LinkedBlockingQueue<WriteRequest> queue;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final AtomicBoolean started = new AtomicBoolean(false);
    private final Map<String, Map<String, TslDataTypeEnum>> tslTypeCache = new ConcurrentHashMap<>();
    private final Set<String> seriesCache = ConcurrentHashMap.newKeySet();

    public IoTDbStorageRepositoryImpl(JdbcTemplate jdbcTemplate,
                                      IotDbStorageProperties properties,
                                      MeterRegistry meterRegistry) {
        this.jdbcTemplate = jdbcTemplate;
        this.properties = properties;
        this.meterRegistry = meterRegistry;
        this.queue = new LinkedBlockingQueue<>(Math.max(properties.getQueueCapacity(), 1000));
        Gauge.builder("iotdb.write.queue.size", queue, LinkedBlockingQueue::size).register(meterRegistry);
        // 开启后台线程
        startWorker();
    }

    /**
     * 将设备属性数据保存到 IoTDB。
     * <p>
     * 该方法不会直接阻塞等待数据库写入完成，而是将写入请求 (WriteRequest) 封装后压入<br>
     * 内部的 {@code LinkedBlockingQueue} 中。后台单一工作线程将批量从队列中提取请求并写入。
     *
     * @param productKey    产品唯一标识 (对应 IoTDB 存储组/Database)
     * @param deviceKey     设备唯一标识 (对应 IoTDB 设备节点)
     * @param deviceId      设备的物理ID (依赖 deviceKey 构建时序路径)
     * @param propertiesMap 包含属性键值对的集合
     * @param time          上报的时间戳 (作为时序数据的 Time 字段)
     */
    @Override
    public void saveProperties(String productKey, String deviceKey, String deviceId, Map<String, DevicePropertyCache> propertiesMap, long time) {
        if (productKey == null || productKey.isEmpty() || deviceKey == null || deviceKey.isEmpty() || propertiesMap == null || propertiesMap.isEmpty()) {
            return;
        }
        try {
            queue.put(new WriteRequest(productKey, deviceKey, propertiesMap, time));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            meterRegistry.counter("iotdb.write.error").increment();
            log.error("Enqueue IoTDB write interrupted", e);
        }
    }

    /**
     * 从 IoTDB 查询指定属性的历史时序数据。
     * <p>
     * 使用原生的 IoTDB SQL
     *
     * @param productKey         产品的唯一标识
     * @param deviceKey          设备的唯一标识
     * @param deviceId           设备的物理ID
     * @param propertyIdentifier 属性的唯一标识符
     * @param start              查询开始时间戳 (包含)
     * @param end                查询结束时间戳 (包含)
     * @param size               最多返回的结果数量
     * @return 按时间倒序排列的历史属性集合
     */
    @Override
    public List<DeviceProperty> findDevicePropertyHistory(String productKey, String deviceKey, String deviceId, String propertyIdentifier, long start, long end, int size) {
        if (productKey == null || deviceKey == null || propertyIdentifier == null) {
            return Collections.emptyList();
        }
        String query = "SELECT " + propertyIdentifier + " FROM " + IotDbPathMapper.devicePath(productKey, deviceKey) +
                " WHERE time >= " + start + " AND time <= " + end + " ORDER BY TIME DESC LIMIT " + size;
        List<DeviceProperty> result = new ArrayList<>();
        try (Connection connection = iotDbConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(query)) {
            while (rs.next()) {
                DeviceProperty property = new DeviceProperty();
                property.setDeviceId(deviceId != null ? deviceId : deviceKey);
                property.setName(propertyIdentifier);
                property.setTime(rs.getLong("Time"));
                Object value;
                try {
                    value = rs.getObject(2);
                } catch (Exception e) {
                    value = rs.getObject(propertyIdentifier);
                }
                property.setValue(value);
                result.add(property);
            }
        } catch (Exception e) {
            meterRegistry.counter("iotdb.read.error").increment();
            log.error("Query IoTDB history failed, productKey={}, deviceKey={}, propertyIdentifier={}", productKey, deviceKey, propertyIdentifier, e);
        }
        result.sort(Comparator.comparingLong(DeviceProperty::getTime).reversed());
        return result;
    }

    @Override
    public List<String> findDevicePropertyFields(String productKey, String deviceKey, String deviceId, long start, long end) {
        if (productKey == null || productKey.isEmpty() || deviceKey == null || deviceKey.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, String> existingSeries = listExistingSeries(productKey, deviceKey);
        if (existingSeries.isEmpty()) {
            return Collections.emptyList();
        }
        LinkedHashSet<String> fieldSet = new LinkedHashSet<>();
        existingSeries.keySet().forEach(path -> {
            int index = path.lastIndexOf('.');
            if (index >= 0 && index < path.length() - 1) {
                fieldSet.add(path.substring(index + 1));
            }
        });
        return new ArrayList<>(fieldSet);
    }

    /**
     * 根据产品物模型定义 IoTDB 中的结构。
     * <p>
     * 提取出产品标识后，委托给 {@link #syncThingModel(String, ThingModel)} 进行具体的数据库创建和时序同步操作。
     *
     * @param productKey 产品标识（若为空，从 thingModel 获取）
     * @param thingModel 包含所有属性与事件类型的物模型对象
     */
    @Override
    public void defineThingModel(String productKey, ThingModel thingModel) {
        if (thingModel == null || thingModel.getProfile() == null) {
            return;
        }
        String pKey = (productKey != null && !productKey.isEmpty()) ? productKey : thingModel.getProfile().getProductKey();
        syncThingModel(pKey, thingModel);
    }

    /**
     * 更新 IoTDB 结构，默认复用定义逻辑进行幂等同步。
     * <p>
     * IoTDB 支持 {@code ALTER TIMESERIES UPSERT}，因此可以直接调用定义方法进行覆盖与新增。
     *
     * @param productKey 产品唯一标识
     * @param thingModel 新物模型定义
     */
    @Override
    public void updateThingModel(String productKey, ThingModel thingModel) {
        defineThingModel(productKey, thingModel);
    }

    /**
     * 初始化 IoTDB 基础结构。
     * <p>
     * 在连接 IoTDB 时，默认创建一个最高层级的 {@code root} Database。如果已存在，捕获异常并忽略。
     */
    @Override
    public void initDbStructure() {
        try (Connection connection = iotDbConnection(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE root");
        } catch (Exception e) {
            log.debug("Init root database skipped: {}", e.getMessage());
        }
    }

    /**
     * 按产品维度同步 IoTDB 时序结构。
     * 会基于当前产品下的设备列表，计算并执行时序的新增、删除与类型变更。
     *
     * @param productKey 产品唯一标识
     * @param thingModel 物模型定义
     */
    private void syncThingModel(String productKey, ThingModel thingModel) {
        if (productKey == null || productKey.isEmpty() || thingModel == null) {
            return;
        }
        long startNanos = System.nanoTime();
        try (Connection connection = iotDbConnection(); Statement statement = connection.createStatement()) {
            ensureProductDatabase(statement, productKey);
            List<String> deviceKeys = findDeviceKeysByProductKey(productKey);
            if (deviceKeys.isEmpty()) {
                return;
            }
            Map<String, TslDataTypeEnum> newTypeMap = extractTslTypeMap(thingModel);
            for (String deviceKey : deviceKeys) {
                syncDeviceSeries(statement, productKey, deviceKey, newTypeMap);
            }
            meterRegistry.counter("iotdb.structure.sync.success").increment();
        } catch (Exception e) {
            meterRegistry.counter("iotdb.structure.sync.error").increment();
            log.error("Sync thing model to IoTDB failed, productKey={}", productKey, e);
        } finally {
            meterRegistry.timer("iotdb.structure.sync.latency").record(System.nanoTime() - startNanos, java.util.concurrent.TimeUnit.NANOSECONDS);
        }
    }

    /**
     * 确保为指定产品创建了 IoTDB Database (原存储组)。
     *
     * @param statement  JDBC Statement
     * @param productKey 产品标识
     */
    private void ensureProductDatabase(Statement statement, String productKey) {
        String productPath = IotDbPathMapper.productPath(productKey);
        try {
            statement.execute("CREATE DATABASE " + productPath);
        } catch (Exception ignored) {
        }
        try {
            statement.execute("SET STORAGE GROUP TO " + productPath);
        } catch (Exception ignored) {
        }
    }

    /**
     * 同步设备的具体时序列结构。
     * 根据现有的时序路径和新物模型的类型定义，生成对应的 CREATE/ALTER/DROP TIMESERIES 语句并执行。
     *
     * @param statement  JDBC Statement
     * @param productKey 产品标识
     * @param deviceKey  设备标识
     * @param newTypeMap 从最新物模型解析出的属性及其类型的映射
     */
    private void syncDeviceSeries(Statement statement, String productKey, String deviceKey, Map<String, TslDataTypeEnum> newTypeMap) {
        Map<String, String> existingSeries = listExistingSeries(productKey, deviceKey);
        Set<String> newProperties = newTypeMap.keySet();
        List<String> ddl = new ArrayList<>();

        for (Map.Entry<String, TslDataTypeEnum> entry : newTypeMap.entrySet()) {
            String property = entry.getKey();
            String path = IotDbPathMapper.path(productKey, deviceKey, property);
            String expectedType = IotDbTypeMapper.toIotDbType(entry.getValue());
            String currentType = existingSeries.get(path);
            if (currentType == null) {
                ddl.add("CREATE TIMESERIES " + path + " WITH DATATYPE=" + expectedType + ", ENCODING=PLAIN, COMPRESSOR=SNAPPY");
                continue;
            }
            if (!expectedType.equalsIgnoreCase(currentType)) {
                ddl.add("ALTER TIMESERIES " + path + " UPSERT DATATYPE=" + expectedType);
            }
        }

        for (String path : existingSeries.keySet()) {
            String[] parts = path.split("\\.");
            String propertyIdentifier = parts[parts.length - 1];
            if (!newProperties.contains(propertyIdentifier)) {
                ddl.add("DROP TIMESERIES " + path);
            }
        }

        executeDdlBatch(statement, ddl);
    }

    /**
     * 批量执行 DDL 语句。
     *
     * @param statement JDBC Statement
     * @param ddlList   待执行的 DDL 语句列表
     */
    private void executeDdlBatch(Statement statement, List<String> ddlList) {
        if (ddlList.isEmpty()) {
            return;
        }
        for (String ddl : ddlList) {
            try {
                statement.execute(ddl);
            } catch (Exception e) {
                log.warn("DDL failed: {}", ddl, e);
            }
        }
    }

    /**
     * 查询指定设备在 IoTDB 中已经存在的所有时序路径及数据类型。
     *
     * @param productKey 产品标识
     * @param deviceKey  设备标识
     * @return 返回包含时序路径为 Key，大写数据类型为 Value 的 Map 集合
     */
    private Map<String, String> listExistingSeries(String productKey, String deviceKey) {
        String sql = "SHOW TIMESERIES " + IotDbPathMapper.devicePath(productKey, deviceKey) + ".*";
        Map<String, String> result = new LinkedHashMap<>();
        try (Connection connection = iotDbConnection(); Statement statement = connection.createStatement(); ResultSet rs = statement.executeQuery(sql)) {
            while (rs.next()) {
                String path = safeGet(rs, "Timeseries");
                if (path == null) {
                    path = safeGet(rs, "timeseries");
                }
                String dataType = safeGet(rs, "DataType");
                if (dataType == null) {
                    dataType = safeGet(rs, "datatype");
                }
                if (path != null) {
                    result.put(path, dataType == null ? "TEXT" : dataType.toUpperCase());
                }
            }
            return result;
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    /**
     * 安全地从 ResultSet 中获取列值，忽略不存在列的异常。
     *
     * @param rs         JDBC ResultSet
     * @param columnName 列名
     * @return 列的字符串值，如果异常则返回 null
     */
    private String safeGet(ResultSet rs, String columnName) {
        try {
            return rs.getString(columnName);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 从物模型对象中提取所有属性的标识符及其对应的数据类型映射。
     *
     * @param thingModel 物模型对象
     * @return 属性标识符 -> 物模型数据类型的映射集合
     */
    private Map<String, TslDataTypeEnum> extractTslTypeMap(ThingModel thingModel) {
        if (thingModel.getProperties() == null) {
            return Collections.emptyMap();
        }
        Map<String, TslDataTypeEnum> map = new HashMap<>();
        for (TslProperty property : thingModel.getProperties()) {
            if (property == null || property.getIdentifier() == null || property.getDataType() == null) {
                continue;
            }
            TslDataTypeEnum type = property.getDataType().getType();
            map.put(property.getIdentifier(), type == null ? TslDataTypeEnum.TEXT : type);
        }
        return map;
    }

    /**
     * 通过产品标识查询当前产品下所有设备的唯一标识列表。
     *
     * @param productKey 产品标识
     * @return 设备的 device_key 列表
     */
    private List<String> findDeviceKeysByProductKey(String productKey) {
        String sql = "SELECT d.device_key FROM zw_iot_device d " +
                "JOIN zw_iot_product p ON d.product_id = p.id " +
                "WHERE p.product_key = ? AND d.device_key IS NOT NULL AND d.device_key <> ''";
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, productKey);
        return rows.stream()
                .map(row -> String.valueOf(row.get("device_key")))
                .filter(item -> item != null && !item.trim().isEmpty())
                .collect(Collectors.toList());
    }

    /**
     * 启动异步批处理写入工作线程。
     * 该线程将不断从阻塞队列中拉取请求，积攒成批次后统一刷新到 IoTDB 中，减少网路往返开销
     */
    private void startWorker() {
        // CAS 确保 Worker 线程只启动一次
        if (!started.compareAndSet(false, true)) {
            return;
        }
        worker.submit(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                try {
                    List<WriteRequest> batch = new ArrayList<>();
                    WriteRequest first = queue.poll(1, TimeUnit.SECONDS);
                    if (first == null) {
                        continue;
                    }
                    batch.add(first);
                    queue.drainTo(batch, Math.max(properties.getBatchSize() - 1, 1));
                    flushBatch(batch);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (Exception e) {
                    meterRegistry.counter("iotdb.write.error").increment();
                    log.error("Flush IoTDB batch failed", e);
                }
            }
        });
    }

    /**
     * 将收集到的请求批次刷新写入至 IoTDB。
     * 首先会确保相关的时序路径（序列）存在，然后拼接为批处理 SQL（addBatch）后统一执行（executeBatch）。
     *
     * @param batch 写入请求批次
     */
    private void flushBatch(List<WriteRequest> batch) {
        if (batch.isEmpty()) {
            return;
        }
        long begin = System.nanoTime();
        try (Connection connection = iotDbConnection(); Statement statement = connection.createStatement()) {
            for (WriteRequest request : batch) {
                Map<String, TslDataTypeEnum> typeMap = resolveTslTypeMap(request.productKey);
                ensureSeries(statement, request.productKey, request.deviceKey, request.propertiesMap, typeMap);
                String insertSql = buildInsertSql(request.productKey, request.deviceKey, request.time, request.propertiesMap, typeMap);
                statement.addBatch(insertSql);
            }
            statement.executeBatch();
            meterRegistry.counter("iotdb.write.success").increment(batch.size());
        } catch (Exception e) {
            meterRegistry.counter("iotdb.write.error").increment(batch.size());
            log.error("Write batch to IoTDB failed", e);
        } finally {
            meterRegistry.timer("iotdb.write.latency").record(Duration.ofNanos(System.nanoTime() - begin));
        }
    }

    /**
     * 确保设备将要写入属性的时序路径在 IoTDB 中已经被创建。
     * 为了提高性能，内部会维护一个 {@code seriesCache} 缓存，避免重复执行 {@code CREATE TIMESERIES}。
     *
     * @param statement     JDBC Statement
     * @param productKey    产品标识
     * @param deviceKey     设备标识
     * @param propertiesMap 包含将要写入的属性键值对
     * @param typeMap       当前产品的物模型类型映射表
     */
    private void ensureSeries(Statement statement,
                              String productKey,
                              String deviceKey,
                              Map<String, DevicePropertyCache> propertiesMap,
                              Map<String, TslDataTypeEnum> typeMap) {
        for (String property : propertiesMap.keySet()) {
            String path = IotDbPathMapper.path(productKey, deviceKey, property);
            if (seriesCache.contains(path)) {
                continue;
            }
            TslDataTypeEnum tslType = typeMap.getOrDefault(property, TslDataTypeEnum.TEXT);
            String createSql = "CREATE TIMESERIES " + path + " WITH DATATYPE=" +
                    IotDbTypeMapper.toIotDbType(tslType) + ", ENCODING=PLAIN, COMPRESSOR=SNAPPY";
            try {
                statement.execute(createSql);
            } catch (Exception ignored) {
            }
            seriesCache.add(path);
        }
    }

    /**
     * 构建 IoTDB 的 INSERT 原生 SQL 语句。
     * 例如: {@code INSERT INTO root.product.device (timestamp, temp, status) VALUES (162334..., 25.5, 'on')}
     *
     * @param productKey    产品标识
     * @param deviceKey     设备标识
     * @param time          上报时间戳
     * @param propertiesMap 属性集合
     * @param typeMap       类型映射表，用于对齐数据类型格式
     * @return 拼接好的 INSERT 语句
     */
    private String buildInsertSql(String productKey,
                                  String deviceKey,
                                  long time,
                                  Map<String, DevicePropertyCache> propertiesMap,
                                  Map<String, TslDataTypeEnum> typeMap) {
        StringBuilder columns = new StringBuilder("timestamp");
        StringBuilder values = new StringBuilder(String.valueOf(time));
        for (Map.Entry<String, DevicePropertyCache> entry : propertiesMap.entrySet()) {
            String property = entry.getKey();
            DevicePropertyCache cache = entry.getValue();
            TslDataTypeEnum tslType = typeMap.getOrDefault(property, TslDataTypeEnum.TEXT);
            Object converted = IotDbTypeMapper.toIotDbValue(tslType, cache == null ? null : cache.getValue());
            columns.append(",").append(property);
            values.append(",").append(toSqlLiteral(converted));
        }
        return "INSERT INTO " + IotDbPathMapper.devicePath(productKey, deviceKey) +
                " (" + columns + ") VALUES (" + values + ")";
    }

    /**
     * 将对象转换为适合拼接进 SQL 语句中的字面量表示。
     * 主要处理字符串内部的单引号转义，防止 SQL 注入或语法错误。
     *
     * @param value 原始属性值
     * @return 转义或格式化后的字符串
     */
    private String toSqlLiteral(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Number || value instanceof Boolean) {
            return String.valueOf(value);
        }
        String escaped = String.valueOf(value).replace("'", "''");
        return "'" + escaped + "'";
    }

    /**
     * 解析产品的物模型 JSON 获取每个属性的数据类型。
     * 内部带有内存缓存 ({@code tslTypeCache}) 以避免频繁查询关系型数据库。
     *
     * @param productKey 产品标识
     * @return 属性标识符与其数据类型的映射集合
     */
    private Map<String, TslDataTypeEnum> resolveTslTypeMap(String productKey) {
        Map<String, TslDataTypeEnum> cached = tslTypeCache.get(productKey);
        if (cached != null) {
            return cached;
        }
        String sql = "SELECT t.tsl FROM zw_iot_product_tsl t " +
                "JOIN zw_iot_product p ON t.product_id = p.id WHERE p.product_key = ?";
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, productKey);
        if (rows.isEmpty()) {
            Map<String, TslDataTypeEnum> empty = Collections.emptyMap();
            tslTypeCache.put(productKey, empty);
            return empty;
        }
        Object tslObject = rows.get(0).get("tsl");
        Map<String, TslDataTypeEnum> typeMap = parseTslTypeMap(tslObject == null ? "{}" : String.valueOf(tslObject));
        tslTypeCache.put(productKey, typeMap);
        return typeMap;
    }

    /**
     * 将物模型的 JSON 字符串解析为属性和数据类型的映射。
     * 如果解析失败或无属性，则返回空映射。对于无法识别的类型，将默认退化为 {@link TslDataTypeEnum#TEXT}。
     *
     * @param tslJson 物模型的 JSON 字符串
     * @return 解析出的类型映射集合
     */
    private Map<String, TslDataTypeEnum> parseTslTypeMap(String tslJson) {
        try {
            JSONObject object = JSONObject.parseObject(tslJson);
            JSONArray propertiesArray = object.getJSONArray("properties");
            if (propertiesArray == null) {
                return Collections.emptyMap();
            }
            Map<String, TslDataTypeEnum> typeMap = new HashMap<>();
            for (int i = 0; i < propertiesArray.size(); i++) {
                JSONObject property = propertiesArray.getJSONObject(i);
                if (property == null) {
                    continue;
                }
                String identifier = property.getString("identifier");
                JSONObject dataType = property.getJSONObject("dataType");
                String type = dataType == null ? null : dataType.getString("type");
                if (identifier == null || type == null) {
                    continue;
                }
                try {
                    typeMap.put(identifier, TslDataTypeEnum.fromCode(type));
                } catch (Exception ignored) {
                    typeMap.put(identifier, TslDataTypeEnum.TEXT);
                }
            }
            return typeMap;
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    /**
     * 获取一个原生的 IoTDB JDBC 连接。
     * 由于连接在创建和使用时较为昂贵，建议结合连接池（如 Druid 或 HikariCP）进行优化。
     * 本实现默认通过 Driver 直接获取短连接用于批处理刷新。
     *
     * @return {@link Connection} 实例
     * @throws Exception 获取连接失败时抛出异常
     */
    private Connection iotDbConnection() throws Exception {
        try {
            Class.forName("org.apache.iotdb.jdbc.IoTDBDriver");
        } catch (ClassNotFoundException ignored) {
        }
        return DriverManager.getConnection(properties.getJdbcUrl(), properties.getUsername(), properties.getPassword());
    }

    /**
     * 内部的写入请求对象，用于在异步队列中传递数据。
     */
    private static class WriteRequest {
        private final String productKey;
        private final String deviceKey;
        private final Map<String, DevicePropertyCache> propertiesMap;
        private final long time;

        private WriteRequest(String productKey, String deviceKey, Map<String, DevicePropertyCache> propertiesMap, long time) {
            this.productKey = productKey;
            this.deviceKey = deviceKey;
            this.propertiesMap = propertiesMap;
            this.time = time;
        }
    }
}
