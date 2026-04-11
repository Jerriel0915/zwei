package com.zwei.module.iot.device.service.impl;

import com.zwei.iot.core.thing.domain.DeviceProperty;
import com.zwei.iot.storage.core.IIotStorageRepository;
import com.zwei.module.iot.device.domain.Device;
import com.zwei.module.iot.device.domain.DeviceHistoryItem;
import com.zwei.module.iot.device.domain.DeviceHistoryPage;
import com.zwei.module.iot.device.service.IDeviceService;
import com.zwei.module.iot.product.domain.Product;
import com.zwei.module.iot.product.service.IProductService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

class DeviceHistoryServiceImplTest {
    private IDeviceService deviceService;
    private IProductService productService;
    private IIotStorageRepository storageRepository;
    private DeviceHistoryServiceImpl deviceHistoryService;

    @BeforeEach
    void setUp() {
        deviceService = Mockito.mock(IDeviceService.class);
        productService = Mockito.mock(IProductService.class);
        storageRepository = Mockito.mock(IIotStorageRepository.class);
        deviceHistoryService = new DeviceHistoryServiceImpl(deviceService, productService, storageRepository);

        Device device = new Device();
        device.setId(1L);
        device.setSn("sn-1");
        device.setDeviceKey("dk-1");
        device.setProductId(10L);
        Product product = new Product();
        product.setId(10L);
        product.setProductKey("pk-1");
        when(deviceService.selectDeviceById(1L)).thenReturn(device);
        when(productService.selectProductById(10L)).thenReturn(product);
    }

    @Test
    void shouldDeduplicateFields() {
        when(storageRepository.findDevicePropertyFields(anyString(), anyString(), anyString(), anyLong(), anyLong()))
                .thenReturn(Arrays.asList("temperature", "humidity", "temperature"));
        List<String> fields = deviceHistoryService.queryFields(1L, 0L, System.currentTimeMillis());
        assertEquals(2, fields.size());
        assertTrue(fields.contains("temperature"));
        assertTrue(fields.contains("humidity"));
    }

    @Test
    void shouldReturnEmptyWhenTimeBoundaryInvalid() {
        DeviceHistoryPage page = deviceHistoryService.queryHistory(1L, 2000L, 1000L, "temperature", 1, 1000);
        assertEquals(0L, page.getTotal());
        assertTrue(page.getRows().isEmpty());

        Map<String, DeviceHistoryItem> latest = deviceHistoryService.queryLatest(1L, 2000L, 1000L, "temperature");
        assertTrue(latest.isEmpty());
    }

    @Test
    void shouldReturnLatestValueByField() {
        DeviceProperty property = new DeviceProperty("1", "sn-1", "temperature", "25.6", 1700000000000L);
        when(storageRepository.findDevicePropertyHistory(anyString(), anyString(), anyString(), anyString(), anyLong(), anyLong(), anyInt()))
                .thenReturn(Collections.singletonList(property));
        Map<String, DeviceHistoryItem> latest = deviceHistoryService.queryLatest(1L, 0L, System.currentTimeMillis(), "temperature");
        assertEquals(1, latest.size());
        assertEquals("25.6", String.valueOf(latest.get("temperature").getValue()));
    }
}
