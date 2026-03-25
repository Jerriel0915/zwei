package com.zwei.iot.storage.iotdb.config;

import com.zwei.iot.storage.core.IIotStorageRepository;
import com.zwei.iot.storage.iotdb.service.IoTDbStorageRepositoryImpl;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * IoTDB 存储自动配置类，用于注册 IoTDB 结构同步与属性写入组件。
 *
 * @author zwei
 */
@Configuration
@EnableConfigurationProperties(IotDbStorageProperties.class)
@ConditionalOnProperty(name = "storage.mode", havingValue = "iotdb", matchIfMissing = true)
public class IotDbStorageConfig {

    @Bean
    @ConditionalOnMissingBean(IIotStorageRepository.class)
    public IIotStorageRepository iotStorageRepository(JdbcTemplate jdbcTemplate,
                                                      IotDbStorageProperties properties,
                                                      MeterRegistry meterRegistry) {
        return new IoTDbStorageRepositoryImpl(jdbcTemplate, properties, meterRegistry);
    }
}
