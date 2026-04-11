package com.zwei.common.core.redis;

import com.zwei.common.constant.CacheConstants;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class CacheSchemaRegistry {
    private final Map<String, CacheSchemaDefinition> schemaMap = new ConcurrentHashMap<>();

    public CacheSchemaRegistry() {
        register(CacheConstants.LOGIN_TOKEN_KEY, "com.zwei.common.core.domain.model.LoginUser");
        register(CacheConstants.CAPTCHA_CODE_KEY, "java.lang.String");
        register(CacheConstants.SYS_CONFIG_KEY, "java.lang.String");
        register(CacheConstants.SYS_DICT_KEY, "java.util.List");
        register(CacheConstants.REPEAT_SUBMIT_KEY, "java.util.Map");
        register(CacheConstants.PWD_ERR_CNT_KEY, "java.lang.Integer");
        register("iot:device:id:", "com.zwei.module.iot.device.domain.Device");
        register("iot:product:id:", "com.zwei.module.iot.product.domain.Product");
        register("iot:product:tsl:", "com.zwei.module.iot.product.domain.ProductTsl");
    }

    public void register(String keyPrefix, String expectedTypeName) {
        if (keyPrefix == null || keyPrefix.isEmpty() || expectedTypeName == null || expectedTypeName.isEmpty()) {
            return;
        }
        schemaMap.put(keyPrefix, new CacheSchemaDefinition(keyPrefix, expectedTypeName));
    }

    public Optional<CacheSchemaDefinition> match(String key) {
        if (key == null || key.isEmpty()) {
            return Optional.empty();
        }
        return schemaMap.values().stream()
                .filter(schema -> key.startsWith(schema.getKeyPrefix()))
                .max(Comparator.comparingInt(schema -> schema.getKeyPrefix().length()));
    }
}
