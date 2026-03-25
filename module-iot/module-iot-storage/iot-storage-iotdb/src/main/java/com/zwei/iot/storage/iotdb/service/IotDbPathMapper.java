package com.zwei.iot.storage.iotdb.service;

/**
 * IoTDB 路径映射工具类，用于构建产品、设备、属性对应的时序路径。
 *
 * @author Jerriel
 * @date 2026-03-14
 */
public final class IotDbPathMapper {
    /**
     * 工具类私有构造方法，禁止实例化。
     */
    private IotDbPathMapper() {
    }

    /**
     * 构建完整属性路径：root.{productKey}.{deviceKey}.{propertyIdentifier}。
     *
     * @param productKey         产品唯一标识
     * @param deviceKey          设备唯一标识
     * @param propertyIdentifier 属性唯一标识
     * @return 完整 IoTDB 属性路径
     */
    public static String path(String productKey, String deviceKey, String propertyIdentifier) {
        return "root." + sanitize(productKey) + "." + sanitize(deviceKey) + "." + sanitize(propertyIdentifier);
    }

    /**
     * 构建设备级路径：root.{productKey}.{deviceKey}。
     *
     * @param productKey 产品唯一标识
     * @param deviceKey  设备唯一标识
     * @return 设备级路径
     */
    public static String devicePath(String productKey, String deviceKey) {
        return "root." + sanitize(productKey) + "." + sanitize(deviceKey);
    }

    /**
     * 构建产品级路径：root.{productKey}。
     *
     * @param productKey 产品唯一标识
     * @return 产品级路径
     */
    public static String productPath(String productKey) {
        return "root." + sanitize(productKey);
    }

    private static String sanitize(String value) {
        if (value == null || value.trim().isEmpty()) {
            return "_";
        }
        return value.replaceAll("[^a-zA-Z0-9_]", "_");
    }
}
