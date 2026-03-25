package com.zwei.iot.storage.iotdb.service;

import com.alibaba.fastjson2.JSON;
import com.zwei.iot.core.thing.domain.enums.TslDataTypeEnum;

/**
 * IoTDB 类型映射工具类，负责 TSL 类型与 IoTDB 类型的双向转换。
 * 其中 struct 与 array 类型统一序列化为 JSON 文本存入 TEXT。
 *
 * @author Jerriel
 * @date 2026-03-14
 */
public final class IotDbTypeMapper {
    /**
     * 工具类私有构造方法，禁止实例化。
     */
    private IotDbTypeMapper() {
    }

    /**
     * 将 TSL 类型映射为 IoTDB 数据类型。
     *
     * @param tslType TSL 数据类型
     * @return IoTDB 数据类型名称
     */
    public static String toIotDbType(TslDataTypeEnum tslType) {
        if (tslType == null) {
            return "TEXT";
        }
        switch (tslType) {
            case INT:
            case ENUM:
                return "INT32";
            case DATE:
                return "INT64";
            case FLOAT:
                return "FLOAT";
            case DOUBLE:
                return "DOUBLE";
            case BOOL:
                return "BOOLEAN";
            case STRUCT:
            case ARRAY:
            case TEXT:
            default:
                return "TEXT";
        }
    }

    /**
     * 将上报值转换为 IoTDB 可写入值。
     *
     * @param tslType TSL 数据类型
     * @param value   原始上报值
     * @return 转换后的 IoTDB 写入值
     * @throws RuntimeException 类型转换失败时可能抛出的运行时异常
     */
    public static Object toIotDbValue(TslDataTypeEnum tslType, Object value) {
        if (value == null) {
            return null;
        }
        switch (tslType == null ? TslDataTypeEnum.TEXT : tslType) {
            case INT:
            case ENUM:
                return toInt(value);
            case DATE:
                return toLong(value);
            case FLOAT:
                return toFloat(value);
            case DOUBLE:
                return toDouble(value);
            case BOOL:
                return toBoolean(value);
            case STRUCT:
            case ARRAY:
                return JSON.toJSONString(value);
            case TEXT:
            default:
                return String.valueOf(value);
        }
    }

    /**
     * 将 IoTDB 查询结果转换为业务层可用值。
     *
     * @param tslType TSL 数据类型
     * @param value   IoTDB 原始值
     * @return 转换后的业务值
     * @throws RuntimeException 类型转换失败时可能抛出的运行时异常
     */
    public static Object fromIotDbValue(TslDataTypeEnum tslType, Object value) {
        if (value == null) {
            return null;
        }
        switch (tslType == null ? TslDataTypeEnum.TEXT : tslType) {
            case INT:
            case ENUM:
                return toInt(value);
            case DATE:
                return toLong(value);
            case FLOAT:
                return toFloat(value);
            case DOUBLE:
                return toDouble(value);
            case BOOL:
                return toBoolean(value);
            case STRUCT:
            case ARRAY:
                return String.valueOf(value);
            case TEXT:
            default:
                return String.valueOf(value);
        }
    }

    private static Integer toInt(Object value) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        return Integer.parseInt(String.valueOf(value));
    }

    private static Long toLong(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        return Long.parseLong(String.valueOf(value));
    }

    private static Float toFloat(Object value) {
        if (value instanceof Number) {
            return ((Number) value).floatValue();
        }
        return Float.parseFloat(String.valueOf(value));
    }

    private static Double toDouble(Object value) {
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        return Double.parseDouble(String.valueOf(value));
    }

    private static Boolean toBoolean(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value instanceof Number) {
            return ((Number) value).intValue() != 0;
        }
        String text = String.valueOf(value).trim();
        return "1".equals(text) || "true".equalsIgnoreCase(text);
    }
}
