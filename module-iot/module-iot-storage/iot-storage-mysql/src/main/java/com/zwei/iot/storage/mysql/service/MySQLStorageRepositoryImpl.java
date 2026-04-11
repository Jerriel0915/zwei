package com.zwei.iot.storage.mysql.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zwei.iot.core.thing.domain.DeviceProperty;
import com.zwei.iot.core.thing.domain.DevicePropertyCache;
import com.zwei.iot.core.thing.domain.ThingModel;
import com.zwei.iot.core.thing.domain.TslEvent;
import com.zwei.iot.core.thing.domain.TslProperty;
import com.zwei.iot.storage.core.IIotStorageRepository;
import com.zwei.iot.storage.mysql.TableMetaUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.security.InvalidParameterException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 基于MySQL的统一存储实现
 *
 * @author zwei
 */
@Slf4j
public class MySQLStorageRepositoryImpl implements IIotStorageRepository {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    public MySQLStorageRepositoryImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 批量保存设备属性数据到 MySQL 数据库中。
     * <p>
     * 使用 JdbcTemplate 的 batchUpdate 进行高效的批量插入。
     * 属性值会通过 Jackson 统一转换为字符串进行存储，以兼容不同的物模型数据类型。
     * 无论是否插入成功，最后都会尝试更新该设备的最新上报时间。
     *
     * @param productKey 产品标识（如果为空，将通过 deviceId 自动推导）
     * @param deviceKey  设备标识（MySQL 模式下通常不作为主键，可忽略）
     * @param deviceId   设备的物理 ID（必填，用于关联表数据）
     * @param properties 属性的 Map 集合
     * @param time       数据上报时间戳
     */
    @Override
    public void saveProperties(String productKey, String deviceKey, String deviceId, Map<String, DevicePropertyCache> properties, long time) {
        if (deviceId == null || properties == null || properties.isEmpty()) {
            return;
        }

        try {
            // 获取产品key
            String pKey = productKey != null && !productKey.isEmpty() ? productKey : getProductKeyFromDeviceId(deviceId);
            String tableName = "zw_iot_device_property_" + pKey;

            if (pKey == null || pKey.isEmpty()) {
                throw new InvalidParameterException("productKey is null!");
            }

            // 表不存在则建表
            if (!TableMetaUtils.tableExists(jdbcTemplate, tableName)) {
                createDeviceProperty(pKey);
            }

            // 批量插入属性数据
            String sql = "INSERT INTO " + tableName + " (device_id, property_name, property_value, report_time) VALUES (?, ?, ?, ?)";

            List<Object[]> batchArgs = new ArrayList<>();
            for (Map.Entry<String, DevicePropertyCache> entry : properties.entrySet()) {
                String propertyName = entry.getKey();
                DevicePropertyCache propertyCache = entry.getValue();

                // 将属性值转换为字符串存储
                String propertyValue = convertToString(propertyCache.getValue());

                batchArgs.add(new Object[]{deviceId, propertyName, propertyValue, time});
            }

            if (!batchArgs.isEmpty()) {
                jdbcTemplate.batchUpdate(sql, batchArgs);
            }

        } catch (Exception e) {
            log.error("添加设备属性数据失败, deviceId: {}, properties: {}, time: {}", deviceId, properties, time, e);
        } finally {
            // 无论属性是否上报成功，均更新最后上报时间
            updateDeviceLastReportTime(deviceId, time);
        }
    }

    /**
     * 查询 MySQL 中某设备指定属性的历史记录。
     * <p>
     * 拼接对应产品表的表名，执行原生 SQL 进行查询，并将 ResultSet 结果封装为 DeviceProperty 列表。
     * 数据按上报时间降序排列。
     *
     * @param productKey         产品标识（若为空将通过 deviceId 自动推导）
     * @param deviceKey          设备标识
     * @param deviceId           设备的物理 ID
     * @param propertyIdentifier 属性的唯一标识符
     * @param start              开始时间戳（包含）
     * @param end                结束时间戳（包含）
     * @param size               最多返回的记录条数
     * @return 历史属性数据列表，如果出现异常将返回空列表
     */
    @Override
    public List<DeviceProperty> findDevicePropertyHistory(String productKey, String deviceKey, String deviceId, String propertyIdentifier, long start, long end, int size) {
        List<DeviceProperty> result = new ArrayList<>();

        try {
            // 构建表名
            String pKey = productKey != null && !productKey.isEmpty() ? productKey : getProductKeyFromDeviceId(deviceId);
            String tableName = "zw_iot_device_property_" + pKey;

            // 查询历史数据
            String sql = "SELECT id, device_id, property_name, property_value, report_time " +
                    "FROM " + tableName + " " +
                    "WHERE device_id = ? AND property_name = ? AND report_time BETWEEN ? AND ? " +
                    "ORDER BY report_time DESC LIMIT ?";

            List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql,
                    deviceId, propertyIdentifier, start, end, size);

            // 转换结果
            for (Map<String, Object> row : rows) {
                DeviceProperty property = new DeviceProperty();
                property.setId(row.get("id").toString());
                property.setDeviceId((String) row.get("device_id"));
                property.setName((String) row.get("property_name"));
                property.setValue(row.get("property_value"));
                property.setTime((Long) row.get("report_time"));
                result.add(property);
            }
        } catch (Exception e) {
            log.error("查询设备属性历史数据失败: {}", e.getMessage());
        }

        return result;
    }

    @Override
    public List<String> findDevicePropertyFields(String productKey, String deviceKey, String deviceId, long start, long end) {
        try {
            String pKey = productKey != null && !productKey.isEmpty() ? productKey : getProductKeyFromDeviceId(deviceId);
            if (pKey == null || pKey.isEmpty()) {
                return new ArrayList<>();
            }
            String tableName = "zw_iot_device_property_" + pKey;
            if (!TableMetaUtils.tableExists(jdbcTemplate, tableName)) {
                return new ArrayList<>();
            }
            String sql = "SELECT DISTINCT property_name FROM " + tableName + " WHERE device_id = ? AND report_time BETWEEN ? AND ? ORDER BY property_name ASC";
            return jdbcTemplate.queryForList(sql, String.class, deviceId, start, end);
        } catch (Exception e) {
            log.error("查询设备字段列表失败 deviceId={}", deviceId, e);
            return new ArrayList<>();
        }
    }

    /**
     * 根据物模型在 MySQL 中定义表结构。
     * <p>
     * 为该产品分别创建属性表 ({@code zw_ts_{productKey}}) 和事件表 ({@code zw_ts_{productKey}_event})。
     * 属性表中的各个字段将根据物模型定义的类型进行映射并创建。
     *
     * @param productKey 产品标识
     * @param thingModel 物模型对象，包含属性与事件定义
     */
    @Override
    public void defineThingModel(String productKey, ThingModel thingModel) {
        if (thingModel == null || thingModel.getProfile() == null) {
            return;
        }

        String pKey = productKey != null && !productKey.isEmpty() ? productKey : thingModel.getProfile().getProductKey();
        String tableName = "zw_ts_" + pKey;

        // 根据物模型属性创建产品表，属性作为表字段
        createProductTable(tableName, thingModel.getProperties());

        // 创建事件表
        createEventTable(tableName + "_event", thingModel.getEvents());
    }

    /**
     * 更新 MySQL 中的产品表结构。
     * <p>
     * 获取现有的表字段列表，然后遍历新传入的物模型属性；如果发现不存在的列，
     * 将通过 {@code ALTER TABLE ADD COLUMN} 执行结构变更。如果表本身不存在，则退化为调用 {@link #defineThingModel}。
     *
     * @param productKey 产品标识
     * @param thingModel 更新后的物模型对象
     */
    @Override
    public void updateThingModel(String productKey, ThingModel thingModel) {
        if (thingModel == null || thingModel.getProfile() == null) {
            return;
        }

        String pKey = productKey != null && !productKey.isEmpty() ? productKey : thingModel.getProfile().getProductKey();
        String tableName = "zw_ts_" + pKey;

        // 检查表是否存在
        if (TableMetaUtils.tableExists(jdbcTemplate, tableName)) {
            // 更新表结构
            updateProductTable(tableName, thingModel.getProperties());
        } else {
            // 如果表不存在，创建新表
            defineThingModel(pKey, thingModel);
        }
    }

    /**
     * 初始化 MySQL 数据库基础结构。
     * <p>
     * 创建系统所需的共有表，如设备实时状态表 ({@code zw_iot_device_status})。
     */
    @Override
    public void initDbStructure() {
        String createDeviceStatusTable = "CREATE TABLE IF NOT EXISTS zw_iot_device_status (" +
                "    device_id VARCHAR(128) NOT NULL, " +
                "    status INT DEFAULT 0, " +
                "    last_report_time BIGINT, " +
                "    last_connect_time BIGINT, " +
                "    last_offline_time BIGINT, " +
                "    PRIMARY KEY (device_id) " +
                ") COMMENT '设备实时状态表';";

        jdbcTemplate.execute(createDeviceStatusTable);
    }

    private void createDeviceProperty(String productKey) {
        try {
            String tableName = "zw_iot_device_property_" + productKey;

            if (!productKey.matches("^[a-zA-Z0-9_-]+$")) {
                throw new InvalidParameterException("productKey format invalid!");
            }

            String sql_1 = "SELECT COUNT(id) FROM zw_iot_product WHERE product_key = ?";
            String row = jdbcTemplate.queryForObject(sql_1, new Object[]{productKey}, String.class);
            if (row == null || row.isEmpty() || row.equals("0")) {
                throw new InvalidParameterException("productKey is not found!");
            }

            String sql_2 = "CREATE TABLE IF NOT EXISTS " + tableName + " ( " +
                    "id BIGINT AUTO_INCREMENT PRIMARY KEY, " +
                    "device_id VARCHAR(128) NOT NULL, " +
                    "property_name VARCHAR(128) NOT NULL, " +
                    "property_value VARCHAR(128) NOT NULL, " +
                    "report_time BIGINT NOT NULL);";

            jdbcTemplate.execute(sql_2);
            log.debug("成功创建了 {} 表", tableName);
        } catch (Exception e) {
            log.error("创建设备属性表失败: {}, productKey: {}", e.getMessage(), productKey);
        }
    }

    private String getProductKeyFromDeviceId(String deviceId) {
        String sql_1 = "SELECT product_id FROM zw_iot_device WHERE sn = ?";
        String productId = jdbcTemplate.queryForObject(sql_1, new Object[]{deviceId}, String.class);
        String sql_2 = "SELECT product_key FROM zw_iot_product WHERE id = ?";
        return jdbcTemplate.queryForObject(sql_2, new Object[]{productId}, String.class);
    }

    private String convertToString(Object value) {
        if (value == null) {
            return null;
        }

        try {
            if (value instanceof String) {
                return (String) value;
            }
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return value.toString();
        }
    }

    private void updateDeviceLastReportTime(String deviceId, long time) {
        try {
            String sql1 = "SELECT id FROM zw_iot_device WHERE sn = ?";
            Long id = jdbcTemplate.queryForObject(sql1, new Object[]{deviceId}, Long.class);
            if (id != null) {
                String sql2 = "INSERT INTO zw_iot_device_status (device_id, last_report_time) VALUES (?, ?) " +
                        "ON DUPLICATE KEY UPDATE last_report_time = ?";
                jdbcTemplate.update(sql2, id, time, time);
            }
        } catch (Exception e) {
            log.error("更新设备最后上报时间失败: {}", e.getMessage());
        }
    }

    private void createProductTable(String tableName, List<TslProperty> properties) {
        StringBuilder sql = new StringBuilder();
        sql.append("CREATE TABLE IF NOT EXISTS ").append(tableName).append(" ( ")
                .append("id BIGINT AUTO_INCREMENT PRIMARY KEY, ")
                .append("device_id VARCHAR(128) NOT NULL, ")
                .append("report_time BIGINT NOT NULL, ")
                .append("create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP, ");

        if (properties != null && !properties.isEmpty()) {
            for (TslProperty property : properties) {
                String fieldName = property.getIdentifier();
                String fieldType = getMysqlDataType(property.getDataType().getType().getCode());
                sql.append(fieldName).append(" ").append(fieldType).append(" COMMENT '").append(property.getName())
                        .append("', ");
            }
        }

        sql.append("INDEX idx_device_id (device_id), ")
                .append("INDEX idx_report_time (report_time) ")
                .append(") COMMENT '产品数据表 - ").append(tableName).append("';");

        jdbcTemplate.execute(sql.toString());
    }

    private void createEventTable(String tableName, List<TslEvent> events) {
        String sql = "CREATE TABLE IF NOT EXISTS " + tableName + " ( " +
                "id BIGINT AUTO_INCREMENT PRIMARY KEY, " +
                "device_id VARCHAR(128) NOT NULL, " +
                "event_name VARCHAR(128) NOT NULL, " +
                "event_data TEXT, " +
                "event_time BIGINT NOT NULL, " +
                "create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " +
                "INDEX idx_device_id (device_id), " +
                "INDEX idx_event_name (event_name), " +
                "INDEX idx_event_time (event_time) " +
                ") COMMENT '设备事件数据表';";

        jdbcTemplate.execute(sql);
    }

    private void updateProductTable(String tableName, List<TslProperty> properties) {
        if (properties == null || properties.isEmpty()) {
            return;
        }

        List<String> existingColumns;
        try {
            existingColumns = TableMetaUtils.getTableColumns(jdbcTemplate, tableName);
        } catch (Exception e) {
            log.warn(e.getMessage());
            return;
        }

        for (TslProperty property : properties) {
            String fieldName = property.getIdentifier();

            if (!existingColumns.contains(fieldName)) {
                String fieldType = getMysqlDataType(property.getDataType().getType().getCode());
                String addColumnSql = "ALTER TABLE " + tableName + " ADD COLUMN " +
                        fieldName + " " + fieldType + " COMMENT '" +
                        property.getName() + "';";
                jdbcTemplate.execute(addColumnSql);
            }
        }
        log.info("Updated product table: {}, properties: {}", tableName,
                properties.stream().map(TslProperty::getIdentifier).collect(Collectors.joining(", ")));
    }

    private String getMysqlDataType(String propertyType) {
        if (propertyType == null) {
            return "VARCHAR(255)";
        }

        switch (propertyType.toLowerCase()) {
            case "string":
            case "text":
                return "TEXT";
            case "int":
            case "integer":
                return "INT";
            case "long":
                return "BIGINT";
            case "float":
                return "FLOAT";
            case "double":
                return "DOUBLE";
            case "boolean":
            case "bool":
                return "TINYINT(1)";
            case "datetime":
            case "date":
                return "DATETIME";
            case "timestamp":
                return "BIGINT";
            default:
                return "VARCHAR(255)";
        }
    }
}
