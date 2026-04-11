package com.zwei.module.iot.device.service.impl;

import com.zwei.module.iot.device.domain.Device;
import com.zwei.module.iot.device.domain.DeviceStatus;
import com.zwei.module.iot.device.domain.MetricsSnapshot;
import com.zwei.module.iot.device.service.IDashboardMetricsService;
import com.zwei.module.iot.device.service.IDeviceService;
import com.zwei.module.iot.device.service.IDeviceStatusService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@Slf4j
public class DashboardMetricsServiceImpl implements IDashboardMetricsService {
    private final IDeviceService deviceService;
    private final IDeviceStatusService deviceStatusService;
    private final MonitoringMetricsCollector metricsCollector;

    @Autowired
    DashboardMetricsServiceImpl(IDeviceService deviceService,
                                IDeviceStatusService deviceStatusService,
                                MonitoringMetricsCollector metricsCollector) {
        this.deviceService = deviceService;
        this.deviceStatusService = deviceStatusService;
        this.metricsCollector = metricsCollector;
    }

    @Override
    public MetricsSnapshot snapshot() {
        long timestamp = System.currentTimeMillis();
        MetricsSnapshot snapshot = new MetricsSnapshot();
        snapshot.setTimestamp(timestamp);

        List<Device> devices = deviceService.selectDeviceList(new Device());
        List<DeviceStatus> statuses = deviceStatusService.selectDeviceStatusList(new DeviceStatus());
        long online = statuses.stream().filter(status -> status.getStatus() != null && status.getStatus() == 1).count();
        long total = devices.size();
        long offline = Math.max(total - online, 0);
        MetricsSnapshot.DeviceConnectionMetrics connectionMetrics = new MetricsSnapshot.DeviceConnectionMetrics();
        connectionMetrics.setOnline(online);
        connectionMetrics.setOffline(offline);
        connectionMetrics.setTotal(total);
        snapshot.setDeviceConnection(connectionMetrics);

        long today = metricsCollector.todayReportCount();
        long yesterday = metricsCollector.yesterdayReportCount();
        double ratio = yesterday == 0 ? 0D : ((double) (today - yesterday)) / yesterday;
        MetricsSnapshot.DataReportMetrics reportMetrics = new MetricsSnapshot.DataReportMetrics();
        reportMetrics.setTodayTotal(today);
        reportMetrics.setPerSecondRate(metricsCollector.consumePerSecondReportRate());
        reportMetrics.setDayOverDayRatio(ratio);
        snapshot.setDataReport(reportMetrics);

        Runtime runtime = Runtime.getRuntime();
        long totalMemory = runtime.totalMemory();
        long usedMemory = totalMemory - runtime.freeMemory();
        double usagePercent = totalMemory == 0 ? 0D : (double) usedMemory * 100D / totalMemory;
        metricsCollector.appendMemoryUsage(usagePercent);
        MetricsSnapshot.MemoryMetrics memoryMetrics = new MetricsSnapshot.MemoryMetrics();
        memoryMetrics.setTotalMemory(totalMemory);
        memoryMetrics.setUsedMemory(usedMemory);
        memoryMetrics.setUsagePercent(usagePercent);
        memoryMetrics.setTrend(metricsCollector.memoryTrend());
        snapshot.setMemory(memoryMetrics);

        MetricsSnapshot.RuleEngineMetrics ruleEngineMetrics = new MetricsSnapshot.RuleEngineMetrics();
        ruleEngineMetrics.setTriggerTotal(metricsCollector.ruleTriggerTotal());
        ruleEngineMetrics.setSuccessTotal(metricsCollector.ruleSuccessTotal());
        ruleEngineMetrics.setFailTotal(metricsCollector.ruleFailTotal());
        ruleEngineMetrics.setTriggerRateTrend(metricsCollector.ruleRateTrend());
        snapshot.setRuleEngine(ruleEngineMetrics);
        return snapshot;
    }
}
