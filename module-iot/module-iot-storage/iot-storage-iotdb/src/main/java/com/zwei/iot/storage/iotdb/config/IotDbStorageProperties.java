package com.zwei.iot.storage.iotdb.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * IoTDB 存储配置属性
 */
@Data
@ConfigurationProperties(prefix = "iot.storage.iotdb")
public class IotDbStorageProperties {
    
    private String jdbcUrl = "jdbc:iotdb://127.0.0.1:6667/";
    private String username = "root";
    private String password = "root";
    
    /**
     * 异步写入队列容量
     */
    private int queueCapacity = 10000;
    
    /**
     * 单次批处理写入的最大条数
     */
    private int batchSize = 1000;
}
