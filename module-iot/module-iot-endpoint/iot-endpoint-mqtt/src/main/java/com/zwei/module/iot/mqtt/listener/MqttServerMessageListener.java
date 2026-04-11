package com.zwei.module.iot.mqtt.listener;


import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONObject;
import com.zwei.iot.core.thing.domain.DevicePropertyCache;
import com.zwei.iot.storage.core.IIotStorageRepository;
import com.zwei.module.iot.device.domain.Device;
import com.zwei.module.iot.device.service.impl.MonitoringMetricsCollector;
import com.zwei.module.iot.rule.service.IotRuleEngine;
import lombok.extern.slf4j.Slf4j;
import org.dromara.mica.mqtt.codec.MqttPublishMessage;
import org.dromara.mica.mqtt.spring.server.MqttServerFunction;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.tio.core.ChannelContext;
import org.tio.core.Node;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * MQTT Server 消息监听器，负责解析设备属性上报并分发到存储与规则引擎。
 * 该监听器会先写入原有持久化链路，再按配置写入 IoTDB 分支。
 *
 * @author linx
 * @date 2026-03-14
 */
@Slf4j
@Service
public class MqttServerMessageListener {
    private final IIotStorageRepository iotStorageRepository;
    private final IotRuleEngine ruleEngine;
    private final MonitoringMetricsCollector monitoringMetricsCollector;

    /**
     * 构造消息监听器并注入依赖。
     *
     * @param iotStorageRepository     存储服务
     * @param ruleEngine               规则引擎服务
     */
    @Autowired
    public MqttServerMessageListener(IIotStorageRepository iotStorageRepository,
                                     IotRuleEngine ruleEngine,
                                     MonitoringMetricsCollector monitoringMetricsCollector) {
        this.iotStorageRepository = iotStorageRepository;
        this.ruleEngine = ruleEngine;
        this.monitoringMetricsCollector = monitoringMetricsCollector;
    }

    /**
     * 监听属性上报事件
     *
     * @param context        ChannelContext，可选参数
     * @param topic          实际接收到消息的主题名称，可选参数
     * @param publishMessage 完整的MQTT发布消息对象，包含消息头和负载，可选参数
     * @param message        消息负载内容，以字节数组形式提供，可选参数，也可支持对象形式，默认 json 序列化
     * @throws RuntimeException 消息处理过程中底层服务异常可能触发的运行时异常
     */
    @MqttServerFunction("/device/${productKey}/${deviceKey}/thing/event/property/post")
    public void propertyPostListen(ChannelContext context, String topic, MqttPublishMessage publishMessage, byte[] message) {
        // 获取客户端节点信息
        Node clientNode = context.getClientNode();
        // 记录接收到的MQTT消息原始信息
        log.info("clientNode:{} topic:{} publishMessage:{} message:{}", clientNode, topic, publishMessage, new String(message));
        // 统一编码
        String msg = new String(message, StandardCharsets.UTF_8);

        // 消息序列化
        JSONObject object;
        try {
            object = JSONObject.parseObject(msg);
        } catch (JSONException e) {
            log.warn("Error when parsing message, msg={}, err={}", msg, e.getMessage());
            return;
        }
        if (object == null) {
            log.debug("Message is empty or null!");
            return;
        }

        // 记录属性上报信息
        Device device = context.get("device");
        String deviceId = device.getSn();
        long time = Instant.now().toEpochMilli();

        Map<String, DevicePropertyCache> properties = new HashMap<>();
        object.forEach((key, value) -> {
            properties.put(key, new DevicePropertyCache(value, time));
        });

        String[] parts = topic.split("/");
        String productKey = parts.length > 2 ? parts[2] : "";
        String deviceKey = parts.length > 3 ? parts[3] : "";

        iotStorageRepository.saveProperties(productKey, deviceKey, deviceId, properties, time);
        monitoringMetricsCollector.recordReport();

        // 触发规则引擎
        try {
            // Topic格式: /device/${productKey}/${deviceKey}/thing/event/property/post
            if (!productKey.isEmpty() && !deviceKey.isEmpty()) {
                ruleEngine.match(productKey, deviceKey, object);
            }
        } catch (Exception e) {
            log.error("Rule engine match failed", e);
        }

    }

}
