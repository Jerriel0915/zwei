package com.zwei.iot.storage.mysql.service;

import com.zwei.iot.core.thing.domain.ThingModel;
import com.zwei.iot.core.thing.domain.TslProperty;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

public class DbStructureDataImplTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    private MySQLStorageRepositoryImpl repository;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        repository = new MySQLStorageRepositoryImpl(jdbcTemplate);
    }

    @Test
    void defineThingModelShouldCreateProductAndEventTable() {
        ThingModel thingModel = new ThingModel("test_product");
        repository.defineThingModel(null, thingModel);
        verify(jdbcTemplate, times(2)).execute(anyString());
        verify(jdbcTemplate).execute(contains("CREATE TABLE IF NOT EXISTS zw_ts_test_product ("));
        verify(jdbcTemplate).execute(contains("CREATE TABLE IF NOT EXISTS zw_ts_test_product_event"));
    }

    @Test
    void updateThingModelShouldAlterWhenTableExists() {
        ThingModel thingModel = new ThingModel("test_product");
        List<TslProperty> properties = new ArrayList<>();
        TslProperty property = new TslProperty("test_property");
        property.setName("测试属性");
        properties.add(property);
        thingModel.setProperties(properties);
        when(jdbcTemplate.queryForObject(contains("information_schema.TABLES"), any(Object[].class), eq(Integer.class)))
                .thenReturn(1);
        when(jdbcTemplate.queryForList(contains("information_schema.COLUMNS"), any(Object[].class), eq(String.class)))
                .thenReturn(Arrays.asList("id", "device_id", "report_time", "create_time"));
        repository.updateThingModel(null, thingModel);
        verify(jdbcTemplate).execute(contains("ALTER TABLE zw_ts_test_product ADD COLUMN test_property"));
    }

    @Test
    void updateThingModelShouldCreateWhenTableNotExists() {
        ThingModel thingModel = new ThingModel("test_product");
        when(jdbcTemplate.queryForObject(contains("information_schema.TABLES"), any(Object[].class), eq(Integer.class)))
                .thenReturn(0);
        repository.updateThingModel(null, thingModel);
        verify(jdbcTemplate, times(2)).execute(anyString());
    }

    @Test
    void initDbStructureShouldCreateStatusTable() {
        repository.initDbStructure();
        verify(jdbcTemplate).execute(contains("CREATE TABLE IF NOT EXISTS zw_iot_device_status"));
    }
}
