package com.zwei.iot.storage.mysql.config;

import com.zwei.iot.storage.core.IIotStorageRepository;
import com.zwei.iot.storage.mysql.service.MySQLStorageRepositoryImpl;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * MySQLStorageConfig的单元测试类
 */
@SpringBootTest(
        classes = {
                MySQLStorageConfig.class,
                JdbcTemplateAutoConfiguration.class
        },
        properties = {
                "storage.mode=mysql"
        }
)
public class MySQLStorageConfigTest {

    @Autowired
    private ApplicationContext applicationContext;

    @MockBean
    private JdbcTemplate jdbcTemplate;

    @Test
    void testIotStorageRepositoryBeanCreation() {
        // 验证IIotStorageRepository类型的Bean存在
        assertTrue(applicationContext.containsBean("iotStorageRepository"));
        
        // 获取Bean并验证类型
        IIotStorageRepository iotStorageRepository = applicationContext.getBean(IIotStorageRepository.class);
        assertNotNull(iotStorageRepository);
        assertTrue(iotStorageRepository instanceof MySQLStorageRepositoryImpl);
    }

    @Test
    void testBeanUniqueness() {
        // 验证不存在重复的Bean定义
        String[] beanNames = applicationContext.getBeanNamesForType(IIotStorageRepository.class);
        assertEquals(1, beanNames.length);
    }

    @Test
    void testConditionalOnClassWorking() {
        // 验证当JdbcTemplateAutoConfiguration存在时，配置类被正确加载
        // 这通过前面的测试已经间接验证，这里主要是确认配置生效
        assertNotNull(applicationContext.getBean(MySQLStorageConfig.class));
    }
}