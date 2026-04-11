package com.zwei.iot.storage.core;

import com.zwei.iot.core.thing.domain.DeviceProperty;
import com.zwei.iot.core.thing.domain.DevicePropertyCache;
import com.zwei.iot.core.thing.domain.ThingModel;

import java.util.List;
import java.util.Map;

/**
 * 统一存储访问接口，涵盖业务所需方法。
 * 方法签名不包含任何特定数据库的类型，保证底层实现可灵活切换。
 *
 * @author Jerriel
 */
public interface IIotStorageRepository {

    /**
     * 批量保存设备属性数据到存储层。
     * <p>
     * 无论底层是 MySQL 还是 IoTDB，该方法均负责将传入的属性键值对持久化。
     * 在 MySQL 模式下，通常使用 {@code jdbcTemplate.batchUpdate}；
     * 在 IoTDB 模式下，数据可能被压入队列后异步写入。
     *
     * @param productKey 产品的唯一标识 (可为空，此时由实现类通过设备ID查找)
     * @param deviceKey  设备的唯一标识 (通常为 IoTDB 时序路径所需)
     * @param deviceId   设备的物理ID或系统序列号 (通常为 MySQL 外键关联所需)
     * @param properties 包含属性名和属性值的映射集合
     * @param time       数据上报的时间戳 (毫秒)
     */
    void saveProperties(String productKey, String deviceKey, String deviceId, Map<String, DevicePropertyCache> properties, long time);

    /**
     * 查询设备指定属性的历史数据。
     * <p>
     * 检索指定时间范围内该设备某个属性的所有上报记录，按时间倒序排列。
     *
     * @param productKey         产品的唯一标识
     * @param deviceKey          设备的唯一标识
     * @param deviceId           设备的物理ID
     * @param propertyIdentifier 需要查询的属性标识符 (如: "temperature")
     * @param start              查询开始时间戳 (毫秒)
     * @param end                查询结束时间戳 (毫秒)
     * @param size               最多返回的记录条数
     * @return 历史属性数据列表，如果未找到则返回空列表
     */
    List<DeviceProperty> findDevicePropertyHistory(String productKey, String deviceKey, String deviceId, String propertyIdentifier, long start, long end, int size);

    /**
     * 查询设备在指定时间区间内出现过的属性字段（去重）。
     *
     * @param productKey 产品唯一标识
     * @param deviceKey  设备唯一标识
     * @param deviceId   设备物理ID
     * @param start      查询开始时间戳（毫秒）
     * @param end        查询结束时间戳（毫秒）
     * @return 字段名称集合（去重）
     */
    List<String> findDevicePropertyFields(String productKey, String deviceKey, String deviceId, long start, long end);

    /**
     * 根据产品物模型定义数据库底层结构。
     * <p>
     * 在 MySQL 中，这将执行 {@code CREATE TABLE}；
     * 在 IoTDB 中，这将执行 {@code CREATE TIMESERIES}。
     *
     * @param productKey 产品标识，如果为 null，实现应从 thingModel 提取
     * @param thingModel 产品的物模型对象，包含所有属性和事件定义
     */
    void defineThingModel(String productKey, ThingModel thingModel);

    /**
     * 根据更新后的物模型同步数据库结构。
     * <p>
     * 如果新增了属性，底层数据库将执行结构修改(如 MySQL 的 {@code ALTER TABLE ADD COLUMN} 
     * 或 IoTDB 的 {@code ALTER TIMESERIES UPSERT})。
     *
     * @param productKey 产品标识
     * @param thingModel 更新后的物模型对象
     */
    void updateThingModel(String productKey, ThingModel thingModel);

    /**
     * 初始化基础数据库结构。
     * <p>
     * 负责在系统启动或初始化阶段，创建必需的系统表或数据库（如 IoTDB 的 {@code root} 库）。
     */
    void initDbStructure();
}
