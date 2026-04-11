package com.zwei.module.iot.device.controller;

import com.zwei.module.iot.device.domain.DeviceHistoryItem;
import com.zwei.module.iot.device.domain.DeviceHistoryPage;
import com.zwei.module.iot.device.service.IDeviceHistoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DeviceHistoryControllerTest {
    private IDeviceHistoryService deviceHistoryService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        deviceHistoryService = Mockito.mock(IDeviceHistoryService.class);
        DeviceHistoryController controller = new DeviceHistoryController(deviceHistoryService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void shouldReturnFieldList() throws Exception {
        when(deviceHistoryService.queryFields(anyLong(), anyLong(), anyLong()))
                .thenReturn(Collections.singletonList("temperature"));
        mockMvc.perform(get("/api/device/1/history/fields")
                        .param("start", "1")
                        .param("end", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0]").value("temperature"));
    }

    @Test
    void shouldReturnLatestMap() throws Exception {
        DeviceHistoryItem item = new DeviceHistoryItem();
        item.setField("temperature");
        item.setTimestamp(1700000000000L);
        item.setValue("26.1");
        Map<String, DeviceHistoryItem> latestMap = new HashMap<>();
        latestMap.put("temperature", item);
        when(deviceHistoryService.queryLatest(anyLong(), anyLong(), anyLong(), anyString())).thenReturn(latestMap);
        mockMvc.perform(get("/api/device/1/history/latest")
                        .param("start", "1")
                        .param("end", "2")
                        .param("fields", "temperature"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.temperature.field").value("temperature"))
                .andExpect(jsonPath("$.data.temperature.value").value("26.1"));
    }

    @Test
    void shouldReturnHistoryRows() throws Exception {
        DeviceHistoryPage page = new DeviceHistoryPage();
        page.setTotal(1L);
        page.setPageNum(1);
        page.setPageSize(1000);
        DeviceHistoryItem item = new DeviceHistoryItem();
        item.setField("temperature");
        item.setTimestamp(1700000000000L);
        item.setValue("24.2");
        page.setRows(Collections.singletonList(item));
        when(deviceHistoryService.queryHistory(anyLong(), anyLong(), anyLong(), anyString(), anyInt(), anyInt())).thenReturn(page);
        mockMvc.perform(get("/api/device/1/history")
                        .param("start", "1")
                        .param("end", "2")
                        .param("fields", "temperature")
                        .param("pageNum", "1")
                        .param("pageSize", "1000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.rows[0].field").value("temperature"));
    }

    @Test
    void shouldReturnDefaultRange() throws Exception {
        mockMvc.perform(get("/api/device/1/history/default-range"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.start").isNumber())
                .andExpect(jsonPath("$.data.end").isNumber());
    }
}
