package com.zwei.common.core.redis;

import com.alibaba.fastjson2.JSONObject;
import com.zwei.common.core.domain.model.LoginUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RedisCacheTypeSafetyTest {
    private RedisCache redisCache;
    private RedisTemplate redisTemplate;
    private ValueOperations<String, Object> valueOperations;

    @BeforeEach
    void setUp() {
        redisCache = new RedisCache();
        redisTemplate = Mockito.mock(RedisTemplate.class);
        valueOperations = Mockito.mock(ValueOperations.class);
        ReflectionTestUtils.setField(redisCache, "redisTemplate", redisTemplate);
        ReflectionTestUtils.setField(redisCache, "cacheSchemaRegistry", new CacheSchemaRegistry());
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    void shouldConvertJSONObjectToLoginUserAfterRead() {
        JSONObject jsonObject = new JSONObject();
        jsonObject.put("userId", 1001L);
        when(valueOperations.get(anyString())).thenReturn(jsonObject);
        LoginUser loginUser = redisCache.getCacheObject("login_tokens:test", LoginUser.class);
        assertNotNull(loginUser);
        assertEquals(1001L, loginUser.getUserId());
    }

    @Test
    void shouldRejectInvalidWriteTypeBySchema() {
        assertThrows(IllegalArgumentException.class, () ->
                redisCache.setCacheObject("captcha_codes:test", 1234)
        );
    }

    @Test
    void shouldEvictIncompatibleCacheValue() {
        when(valueOperations.get(anyString())).thenReturn("not-a-json-object");
        LoginUser loginUser = redisCache.getCacheObject("login_tokens:test", LoginUser.class);
        assertNull(loginUser);
        verify(redisTemplate).delete("login_tokens:test");
    }
}
