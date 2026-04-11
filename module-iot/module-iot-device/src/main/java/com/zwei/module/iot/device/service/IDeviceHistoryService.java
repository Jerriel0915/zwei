package com.zwei.module.iot.device.service;

import com.zwei.module.iot.device.domain.DeviceHistoryPage;
import com.zwei.module.iot.device.domain.DeviceHistoryItem;

import java.util.List;
import java.util.Map;

public interface IDeviceHistoryService {
    DeviceHistoryPage queryHistory(Long deviceId, Long start, Long end, String fields, Integer pageNum, Integer pageSize);

    List<String> queryFields(Long deviceId, Long start, Long end);

    Map<String, DeviceHistoryItem> queryLatest(Long deviceId, Long start, Long end, String fields);
}
