package com.zwei.common.core.redis;

public class CacheSchemaDefinition {
    private final String keyPrefix;
    private final String expectedTypeName;

    public CacheSchemaDefinition(String keyPrefix, String expectedTypeName) {
        this.keyPrefix = keyPrefix;
        this.expectedTypeName = expectedTypeName;
    }

    public String getKeyPrefix() {
        return keyPrefix;
    }

    public String getExpectedTypeName() {
        return expectedTypeName;
    }
}
