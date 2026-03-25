package com.zwei.iot.storage.iotdb.service;

import com.zwei.iot.core.thing.domain.enums.TslDataTypeEnum;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

/**
 * IoTDB 类型映射工具测试类。
 *
 * @author Jerriel
 * @date 2026-03-14
 */
class IotDbTypeMapperTest {

    @Test
    void shouldMapTslTypeToIotDbType() {
        Assertions.assertEquals("INT32", IotDbTypeMapper.toIotDbType(TslDataTypeEnum.INT));
        Assertions.assertEquals("INT64", IotDbTypeMapper.toIotDbType(TslDataTypeEnum.DATE));
        Assertions.assertEquals("BOOLEAN", IotDbTypeMapper.toIotDbType(TslDataTypeEnum.BOOL));
        Assertions.assertEquals("TEXT", IotDbTypeMapper.toIotDbType(TslDataTypeEnum.ARRAY));
    }

    @Test
    void shouldConvertValuesBothWays() {
        Assertions.assertEquals(12, IotDbTypeMapper.toIotDbValue(TslDataTypeEnum.INT, "12"));
        Assertions.assertEquals(12L, IotDbTypeMapper.toIotDbValue(TslDataTypeEnum.DATE, "12"));
        Assertions.assertEquals(true, IotDbTypeMapper.toIotDbValue(TslDataTypeEnum.BOOL, 1));
        Assertions.assertEquals("abc", IotDbTypeMapper.fromIotDbValue(TslDataTypeEnum.TEXT, "abc"));
        Map<String, Object> struct = new HashMap<>();
        struct.put("k", "v");
        String structJson = (String) IotDbTypeMapper.toIotDbValue(TslDataTypeEnum.STRUCT, struct);
        Assertions.assertTrue(structJson.contains("\"k\":\"v\""));
    }
}
