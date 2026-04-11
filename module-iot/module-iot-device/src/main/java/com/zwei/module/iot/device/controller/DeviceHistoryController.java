package com.zwei.module.iot.device.controller;

import com.zwei.common.core.controller.BaseController;
import com.zwei.common.core.domain.AjaxResult;
import com.zwei.module.iot.device.domain.DeviceHistoryItem;
import com.zwei.module.iot.device.domain.DeviceHistoryPage;
import com.zwei.module.iot.device.service.IDeviceHistoryService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.HashMap;
import java.util.Map;

@Api(tags = "设备历史数据")
@Slf4j
@RestController
@RequestMapping("/api/device")
public class DeviceHistoryController extends BaseController {
    private final IDeviceHistoryService deviceHistoryService;

    @Autowired
    DeviceHistoryController(IDeviceHistoryService deviceHistoryService) {
        this.deviceHistoryService = deviceHistoryService;
    }

    @ApiOperation("分页查询设备历史数据")
    @PreAuthorize("@ss.hasPermi('device:device:query')")
    @GetMapping("/{deviceId}/history")
    public AjaxResult history(@PathVariable("deviceId") Long deviceId,
                              @RequestParam(value = "start", required = false) Long start,
                              @RequestParam(value = "end", required = false) Long end,
                              @RequestParam(value = "fields", required = false) String fields,
                              @RequestParam(value = "pageNum", required = false) Integer pageNum,
                              @RequestParam(value = "pageSize", required = false) Integer pageSize) {
        DeviceHistoryPage page = deviceHistoryService.queryHistory(deviceId, start, end, fields, pageNum, pageSize);
        return success(page);
    }

    @ApiOperation("查询设备历史字段列表")
    @PreAuthorize("@ss.hasPermi('device:device:query')")
    @GetMapping("/{deviceId}/history/fields")
    public AjaxResult fields(@PathVariable("deviceId") Long deviceId,
                             @RequestParam(value = "start", required = false) Long start,
                             @RequestParam(value = "end", required = false) Long end) {
        List<String> fieldList = deviceHistoryService.queryFields(deviceId, start, end);
        return success(fieldList);
    }

    @ApiOperation("查询设备字段最新值")
    @PreAuthorize("@ss.hasPermi('device:device:query')")
    @GetMapping("/{deviceId}/history/latest")
    public AjaxResult latest(@PathVariable("deviceId") Long deviceId,
                             @RequestParam(value = "start", required = false) Long start,
                             @RequestParam(value = "end", required = false) Long end,
                             @RequestParam(value = "fields", required = false) String fields) {
        Map<String, DeviceHistoryItem> latestMap = deviceHistoryService.queryLatest(deviceId, start, end, fields);
        return success(latestMap);
    }

    @ApiOperation("查询设备历史默认时间区间")
    @PreAuthorize("@ss.hasPermi('device:device:query')")
    @GetMapping("/{deviceId}/history/default-range")
    public AjaxResult defaultRange(@PathVariable("deviceId") Long deviceId) {
        long end = System.currentTimeMillis();
        long start = end - 24L * 60L * 60L * 1000L;
        Map<String, Long> range = new HashMap<>(2);
        range.put("start", start);
        range.put("end", end);
        return success(range);
    }
}
