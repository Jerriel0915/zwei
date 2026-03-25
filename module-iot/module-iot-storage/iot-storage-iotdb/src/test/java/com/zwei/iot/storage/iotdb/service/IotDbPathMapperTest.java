package com.zwei.iot.storage.iotdb.service;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * IoTDB 路径映射工具测试类。
 *
 * @author Jerriel
 * @date 2026-03-14
 */
class IotDbPathMapperTest {

    @Test
    void shouldBuildPathByProductDeviceProperty() {
        String path = IotDbPathMapper.path("prod-001", "dev#001", "temperature");
        Assertions.assertEquals("root.prod_001.dev_001.temperature", path);
    }

    @Test
    void shouldBuildDevicePath() {
        String path = IotDbPathMapper.devicePath("pk", "dk");
        Assertions.assertEquals("root.pk.dk", path);
    }
}
