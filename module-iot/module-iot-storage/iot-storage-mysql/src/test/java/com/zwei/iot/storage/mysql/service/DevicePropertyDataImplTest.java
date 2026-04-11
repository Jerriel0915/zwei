package com.zwei.iot.storage.mysql.service;

import com.zwei.iot.core.thing.domain.DeviceProperty;
import com.zwei.iot.core.thing.domain.DevicePropertyCache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.*;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

public class DevicePropertyDataImplTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    private MySQLStorageRepositoryImpl repository;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        repository = new MySQLStorageRepositoryImpl(jdbcTemplate);
    }

    @Test
    void findDevicePropertyHistoryShouldReturnRows() {
        String deviceId = "dev-1";
        String propertyName = "temperature";
        long startTime = 1600000000000L;
        long endTime = 1610000000000L;
        int size = 10;
        List<Map<String, Object>> mockResult = new ArrayList<>();
        Map<String, Object> row1 = new HashMap<>();
        row1.put("id", "1");
        row1.put("device_id", deviceId);
        row1.put("property_name", propertyName);
        row1.put("property_value", "25.5");
        row1.put("report_time", 1605000000000L);
        mockResult.add(row1);
        when(jdbcTemplate.queryForList(anyString(), eq(deviceId), eq(propertyName),
                eq(startTime), eq(endTime), eq(size))).thenReturn(mockResult);
        List<DeviceProperty> result = repository.findDevicePropertyHistory(
                "pk-1", null, deviceId, propertyName, startTime, endTime, size);
        assertEquals(1, result.size());
        assertEquals(deviceId, result.get(0).getDeviceId());
        assertEquals(propertyName, result.get(0).getName());
        assertEquals("25.5", result.get(0).getValue());
    }

    @Test
    void savePropertiesShouldInsertBatchAndUpdateReportTime() {
        String deviceId = "dev-1";
        long time = 1605000000000L;
        Map<String, DevicePropertyCache> properties = new HashMap<>();
        DevicePropertyCache cache1 = new DevicePropertyCache();
        cache1.setValue(25.5);
        properties.put("temperature", cache1);

        DevicePropertyCache cache2 = new DevicePropertyCache();
        cache2.setValue(60.0);
        properties.put("humidity", cache2);
        when(jdbcTemplate.queryForObject(
                contains("information_schema.TABLES"),
                any(Object[].class),
                eq(Integer.class)
        )).thenReturn(1);
        when(jdbcTemplate.queryForObject(contains("SELECT id FROM zw_iot_device WHERE sn = ?"), any(Object[].class), eq(Long.class)))
                .thenReturn(1L);
        repository.saveProperties("pk-1", "dk-1", deviceId, properties, time);
        verify(jdbcTemplate).batchUpdate(contains("INSERT INTO zw_iot_device_property_pk-1"), anyList());
        verify(jdbcTemplate).update(contains("INSERT INTO zw_iot_device_status"), any(), any(), any());
    }

    @Test
    void savePropertiesShouldReturnWhenPropertiesEmpty() {
        repository.saveProperties("pk-1", "dk-1", "dev-1", Collections.emptyMap(), 1605000000000L);
        verify(jdbcTemplate, never()).batchUpdate(anyString(), anyList());
        verify(jdbcTemplate, never()).update(anyString(), any(), any(), any());
    }

    @Test
    void savePropertiesShouldDeriveProductKeyFromDevice() {
        Map<String, DevicePropertyCache> properties = new HashMap<>();
        properties.put("temperature", new DevicePropertyCache(25.5, System.currentTimeMillis()));
        when(jdbcTemplate.queryForObject(contains("SELECT product_id FROM zw_iot_device WHERE sn = ?"), any(Object[].class), eq(String.class)))
                .thenReturn("2");
        when(jdbcTemplate.queryForObject(contains("SELECT product_key FROM zw_iot_product WHERE id = ?"), any(Object[].class), eq(String.class)))
                .thenReturn("pk-2");
        when(jdbcTemplate.queryForObject(contains("information_schema.TABLES"), any(Object[].class), eq(Integer.class)))
                .thenReturn(1);
        when(jdbcTemplate.queryForObject(contains("SELECT id FROM zw_iot_device WHERE sn = ?"), any(Object[].class), eq(Long.class)))
                .thenReturn(10L);
        repository.saveProperties(null, null, "dev-2", properties, 1605000000000L);
        verify(jdbcTemplate).queryForObject(contains("SELECT product_id FROM zw_iot_device WHERE sn = ?"), any(Object[].class), eq(String.class));
        verify(jdbcTemplate).queryForObject(contains("SELECT product_key FROM zw_iot_product WHERE id = ?"), any(Object[].class), eq(String.class));
        verify(jdbcTemplate).batchUpdate(contains("INSERT INTO zw_iot_device_property_pk-2"), anyList());
    }

    @Test
    void savePropertiesShouldCreateTableWhenNotExists() {
        Map<String, DevicePropertyCache> properties = new HashMap<>();
        properties.put("temperature", new DevicePropertyCache(25.5, System.currentTimeMillis()));
        when(jdbcTemplate.queryForObject(contains("information_schema.TABLES"), any(Object[].class), eq(Integer.class)))
                .thenReturn(0);
        when(jdbcTemplate.queryForObject(contains("SELECT COUNT(id) FROM zw_iot_product WHERE product_key = ?"), any(Object[].class), eq(String.class)))
                .thenReturn("1");
        when(jdbcTemplate.queryForObject(contains("SELECT id FROM zw_iot_device WHERE sn = ?"), any(Object[].class), eq(Long.class)))
                .thenReturn(10L);
        repository.saveProperties("pk-3", "dk-3", "dev-3", properties, 1605000000000L);
        verify(jdbcTemplate).execute(contains("CREATE TABLE IF NOT EXISTS zw_iot_device_property_pk-3"));
    }

    @Test
    void savePropertiesShouldIgnoreNullInput() {
        repository.saveProperties("pk-1", "dk-1", null, new HashMap<>(), 1605000000000L);
        repository.saveProperties("pk-1", "dk-1", "dev-1", null, 1605000000000L);
        verify(jdbcTemplate, never()).batchUpdate(anyString(), anyList());
        verify(jdbcTemplate, never()).update(anyString(), any(), any(), any());
    }
}
