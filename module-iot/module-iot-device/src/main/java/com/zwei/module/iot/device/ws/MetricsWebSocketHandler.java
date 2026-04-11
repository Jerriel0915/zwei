package com.zwei.module.iot.device.ws;

import com.alibaba.fastjson2.JSON;
import com.zwei.module.iot.device.domain.MetricsSnapshot;
import com.zwei.module.iot.device.service.IDashboardMetricsService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Component
@Slf4j
public class MetricsWebSocketHandler extends TextWebSocketHandler {
    private final IDashboardMetricsService dashboardMetricsService;
    private final Set<WebSocketSession> sessions = ConcurrentHashMap.newKeySet();

    @Autowired
    MetricsWebSocketHandler(IDashboardMetricsService dashboardMetricsService) {
        this.dashboardMetricsService = dashboardMetricsService;
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        scheduler.scheduleAtFixedRate(this::broadcastSnapshot, 1, 5, TimeUnit.SECONDS);
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        sessions.add(session);
        pushSnapshot(session);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session);
    }

    private void broadcastSnapshot() {
        for (WebSocketSession session : sessions) {
            pushSnapshot(session);
        }
    }

    private void pushSnapshot(WebSocketSession session) {
        if (!session.isOpen()) {
            sessions.remove(session);
            return;
        }
        try {
            MetricsSnapshot snapshot = dashboardMetricsService.snapshot();
            session.sendMessage(new TextMessage(JSON.toJSONString(snapshot)));
        } catch (IOException e) {
            sessions.remove(session);
            log.warn("ws push failed session={}", session.getId());
        } catch (Exception e) {
            log.error("ws snapshot error", e);
        }
    }
}
