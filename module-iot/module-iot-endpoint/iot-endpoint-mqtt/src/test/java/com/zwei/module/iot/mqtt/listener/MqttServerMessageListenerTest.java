package com.zwei.module.iot.mqtt.listener;

import com.zwei.iot.storage.core.IIotStorageRepository;
import com.zwei.module.iot.device.domain.Device;
import com.zwei.module.iot.rule.service.IotRuleEngine;
import org.dromara.mica.mqtt.codec.MqttPublishMessage;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.tio.core.ChannelContext;
import org.tio.core.Node;

import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * MQTT 消息监听器测试类，验证原有链路与 IoTDB 分支路由行为。
 *
 * @author zwei
 */
class MqttServerMessageListenerTest {

    @Test
    void propertyPostListen_shouldRouteToStorageAndRuleEngineInOrder() throws Exception {
        IIotStorageRepository iotStorageRepository = mock(IIotStorageRepository.class);
        IotRuleEngine ruleEngine = mock(IotRuleEngine.class);
        Constructor<?> constructor = MqttServerMessageListener.class.getDeclaredConstructors()[0];
        constructor.setAccessible(true);
        Object collector = mock(constructor.getParameterTypes()[2]);
        MqttServerMessageListener listener = (MqttServerMessageListener) constructor.newInstance(iotStorageRepository, ruleEngine, collector);

        ChannelContext context = mock(ChannelContext.class);
        when(context.getClientNode()).thenReturn(new Node("127.0.0.1", 1883));
        Device device = new Device();
        device.setSn("sn-001");
        when(context.get("device")).thenReturn(device);

        String topic = "/device/pk001/dk001/thing/event/property/post";
        byte[] payload = "{\"temp\":23.5,\"status\":1}".getBytes(StandardCharsets.UTF_8);

        listener.propertyPostListen(context, topic, mock(MqttPublishMessage.class), payload);

        InOrder inOrder = inOrder(iotStorageRepository, ruleEngine);
        inOrder.verify(iotStorageRepository, times(1)).saveProperties(eq("pk001"), eq("dk001"), eq("sn-001"), any(), anyLong());
        inOrder.verify(ruleEngine, times(1)).match(eq("pk001"), eq("dk001"), any());
    }

}
