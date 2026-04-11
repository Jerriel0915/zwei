package com.zwei.module.iot.device.domain;

import java.util.List;

public class MetricsSnapshot {
    private Long timestamp;
    private DeviceConnectionMetrics deviceConnection;
    private DataReportMetrics dataReport;
    private MemoryMetrics memory;
    private RuleEngineMetrics ruleEngine;

    public Long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(Long timestamp) {
        this.timestamp = timestamp;
    }

    public DeviceConnectionMetrics getDeviceConnection() {
        return deviceConnection;
    }

    public void setDeviceConnection(DeviceConnectionMetrics deviceConnection) {
        this.deviceConnection = deviceConnection;
    }

    public DataReportMetrics getDataReport() {
        return dataReport;
    }

    public void setDataReport(DataReportMetrics dataReport) {
        this.dataReport = dataReport;
    }

    public MemoryMetrics getMemory() {
        return memory;
    }

    public void setMemory(MemoryMetrics memory) {
        this.memory = memory;
    }

    public RuleEngineMetrics getRuleEngine() {
        return ruleEngine;
    }

    public void setRuleEngine(RuleEngineMetrics ruleEngine) {
        this.ruleEngine = ruleEngine;
    }

    public static class TrendPoint {
        private Long timestamp;
        private Double value;

        public Long getTimestamp() {
            return timestamp;
        }

        public void setTimestamp(Long timestamp) {
            this.timestamp = timestamp;
        }

        public Double getValue() {
            return value;
        }

        public void setValue(Double value) {
            this.value = value;
        }
    }

    public static class DeviceConnectionMetrics {
        private Long online;
        private Long offline;
        private Long total;

        public Long getOnline() {
            return online;
        }

        public void setOnline(Long online) {
            this.online = online;
        }

        public Long getOffline() {
            return offline;
        }

        public void setOffline(Long offline) {
            this.offline = offline;
        }

        public Long getTotal() {
            return total;
        }

        public void setTotal(Long total) {
            this.total = total;
        }
    }

    public static class DataReportMetrics {
        private Long todayTotal;
        private Double perSecondRate;
        private Double dayOverDayRatio;

        public Long getTodayTotal() {
            return todayTotal;
        }

        public void setTodayTotal(Long todayTotal) {
            this.todayTotal = todayTotal;
        }

        public Double getPerSecondRate() {
            return perSecondRate;
        }

        public void setPerSecondRate(Double perSecondRate) {
            this.perSecondRate = perSecondRate;
        }

        public Double getDayOverDayRatio() {
            return dayOverDayRatio;
        }

        public void setDayOverDayRatio(Double dayOverDayRatio) {
            this.dayOverDayRatio = dayOverDayRatio;
        }
    }

    public static class MemoryMetrics {
        private Long totalMemory;
        private Long usedMemory;
        private Double usagePercent;
        private List<TrendPoint> trend;

        public Long getTotalMemory() {
            return totalMemory;
        }

        public void setTotalMemory(Long totalMemory) {
            this.totalMemory = totalMemory;
        }

        public Long getUsedMemory() {
            return usedMemory;
        }

        public void setUsedMemory(Long usedMemory) {
            this.usedMemory = usedMemory;
        }

        public Double getUsagePercent() {
            return usagePercent;
        }

        public void setUsagePercent(Double usagePercent) {
            this.usagePercent = usagePercent;
        }

        public List<TrendPoint> getTrend() {
            return trend;
        }

        public void setTrend(List<TrendPoint> trend) {
            this.trend = trend;
        }
    }

    public static class RuleEngineMetrics {
        private Long triggerTotal;
        private Long successTotal;
        private Long failTotal;
        private List<TrendPoint> triggerRateTrend;

        public Long getTriggerTotal() {
            return triggerTotal;
        }

        public void setTriggerTotal(Long triggerTotal) {
            this.triggerTotal = triggerTotal;
        }

        public Long getSuccessTotal() {
            return successTotal;
        }

        public void setSuccessTotal(Long successTotal) {
            this.successTotal = successTotal;
        }

        public Long getFailTotal() {
            return failTotal;
        }

        public void setFailTotal(Long failTotal) {
            this.failTotal = failTotal;
        }

        public List<TrendPoint> getTriggerRateTrend() {
            return triggerRateTrend;
        }

        public void setTriggerRateTrend(List<TrendPoint> triggerRateTrend) {
            this.triggerRateTrend = triggerRateTrend;
        }
    }
}
