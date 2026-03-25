package com.zwei.iot.storage.mysql.config;

import com.zwei.iot.storage.core.IIotStorageRepository;
import com.zwei.iot.storage.mysql.service.MySQLStorageRepositoryImpl;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * MySQL存储模块配置类
 *
 * @author zwei
 */
@Configuration
@ConditionalOnClass(JdbcTemplateAutoConfiguration.class)
@ConditionalOnProperty(name = "storage.mode", havingValue = "mysql")
public class MySQLStorageConfig {

    @Bean
    @ConditionalOnMissingBean(IIotStorageRepository.class)
    public IIotStorageRepository iotStorageRepository(JdbcTemplate jdbcTemplate) {
        return new MySQLStorageRepositoryImpl(jdbcTemplate);
    }
}
