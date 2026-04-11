package com.zwei.module.iot.device.service.impl;

import com.zwei.module.iot.device.domain.MetricsSnapshot;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

@Service
@Slf4j
public class MonitoringMetricsCollector {
    private static final long ONE_HOUR_MILLIS = 60L * 60L * 1000L;
    private final LongAdder reportTotal = new LongAdder();
    private final LongAdder ruleTriggerTotal = new LongAdder();
    private final LongAdder ruleSuccessTotal = new LongAdder();
    private final LongAdder ruleFailTotal = new LongAdder();
    private final AtomicLong currentSecondReportCounter = new AtomicLong(0);
    private final Map<LocalDate, LongAdder> reportDailyCounter = new ConcurrentHashMap<>();
    private final ConcurrentLinkedDeque<TimePoint> memoryTrend = new ConcurrentLinkedDeque<>();
    private final ConcurrentLinkedDeque<TimePoint> ruleRateTrend = new ConcurrentLinkedDeque<>();

    public void recordReport() {
        reportTotal.increment();
        currentSecondReportCounter.incrementAndGet();
        reportDailyCounter.computeIfAbsent(LocalDate.now(), key -> new LongAdder()).increment();
    }

    public void recordRuleSuccess() {
        ruleTriggerTotal.increment();
        ruleSuccessTotal.increment();
        appendRuleRate(1D);
    }

    public void recordRuleFail() {
        ruleTriggerTotal.increment();
        ruleFailTotal.increment();
        appendRuleRate(1D);
    }

    public double consumePerSecondReportRate() {
        long count = currentSecondReportCounter.getAndSet(0);
        return (double) count;
    }

    public long todayReportCount() {
        return reportDailyCounter.getOrDefault(LocalDate.now(), new LongAdder()).sum();
    }

    public long yesterdayReportCount() {
        return reportDailyCounter.getOrDefault(LocalDate.now().minusDays(1), new LongAdder()).sum();
    }

    public long ruleTriggerTotal() {
        return ruleTriggerTotal.sum();
    }

    public long ruleSuccessTotal() {
        return ruleSuccessTotal.sum();
    }

    public long ruleFailTotal() {
        return ruleFailTotal.sum();
    }

    public void appendMemoryUsage(double percent) {
        long now = System.currentTimeMillis();
        memoryTrend.addLast(new TimePoint(now, percent));
        trimOld(memoryTrend, now);
    }

    public List<MetricsSnapshot.TrendPoint> memoryTrend() {
        return toTrend(memoryTrend);
    }

    public List<MetricsSnapshot.TrendPoint> ruleRateTrend() {
        return toTrend(ruleRateTrend);
    }

    private void appendRuleRate(double value) {
        long now = System.currentTimeMillis();
        ruleRateTrend.addLast(new TimePoint(now, value));
        trimOld(ruleRateTrend, now);
    }

    private void trimOld(ConcurrentLinkedDeque<TimePoint> deque, long now) {
        while (!deque.isEmpty()) {
            TimePoint head = deque.peekFirst();
            if (head == null || now - head.timestamp <= ONE_HOUR_MILLIS) {
                return;
            }
            deque.pollFirst();
        }
    }

    private List<MetricsSnapshot.TrendPoint> toTrend(ConcurrentLinkedDeque<TimePoint> deque) {
        List<MetricsSnapshot.TrendPoint> list = new ArrayList<>(deque.size());
        for (TimePoint point : deque) {
            MetricsSnapshot.TrendPoint trendPoint = new MetricsSnapshot.TrendPoint();
            trendPoint.setTimestamp(point.timestamp);
            trendPoint.setValue(point.value);
            list.add(trendPoint);
        }
        return list;
    }

    private static class TimePoint {
        private final long timestamp;
        private final double value;

        private TimePoint(long timestamp, double value) {
            this.timestamp = timestamp;
            this.value = value;
        }
    }
}
