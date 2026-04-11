package com.zwei.module.iot.device.controller;

import com.zwei.common.core.controller.BaseController;
import com.zwei.common.core.domain.AjaxResult;
import com.zwei.module.iot.device.domain.MetricsSnapshot;
import com.zwei.module.iot.device.service.IDashboardMetricsService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Api(tags = "实时监控看板")
@Slf4j
@RestController
@RequestMapping("/api/metrics")
public class MetricsController extends BaseController {
    private final IDashboardMetricsService dashboardMetricsService;

    @Autowired
    MetricsController(IDashboardMetricsService dashboardMetricsService) {
        this.dashboardMetricsService = dashboardMetricsService;
    }

    @ApiOperation("获取实时指标快照")
    @PreAuthorize("@ss.hasPermi('monitor:dashboard:list')")
    @GetMapping("/snapshot")
    public AjaxResult snapshot() {
        MetricsSnapshot snapshot = dashboardMetricsService.snapshot();
        return success(snapshot);
    }
}
