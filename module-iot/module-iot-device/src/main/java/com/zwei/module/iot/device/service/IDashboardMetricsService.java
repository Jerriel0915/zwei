package com.zwei.module.iot.device.service;

import com.zwei.module.iot.device.domain.MetricsSnapshot;

public interface IDashboardMetricsService {
    MetricsSnapshot snapshot();
}
