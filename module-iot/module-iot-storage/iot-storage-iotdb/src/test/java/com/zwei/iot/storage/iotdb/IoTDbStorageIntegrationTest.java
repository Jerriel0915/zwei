package com.zwei.iot.storage.iotdb;

import com.zwei.iot.core.thing.domain.DevicePropertyCache;
import com.zwei.iot.storage.core.IIotStorageRepository;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * IoTDB 存储集成测试套件
 * 验证千万级时间序列数据写入性能≥10万点/秒，查询延迟P99<500ms
 */
@SpringBootTest
@Disabled("集成测试需要真实的 IoTDB 环境，平时构建跳过")
public class IoTDbStorageIntegrationTest {

    @Autowired
    private IIotStorageRepository iotStorageRepository;

    @Test
    public void testWritePerformance() throws InterruptedException {
        int totalPoints = 10_000_000;
        int threads = 10;
        int pointsPerThread = totalPoints / threads;
        CountDownLatch latch = new CountDownLatch(threads);
        ExecutorService executor = Executors.newFixedThreadPool(threads);

        long startTime = System.currentTimeMillis();

        for (int i = 0; i < threads; i++) {
            final int threadIndex = i;
            executor.submit(() -> {
                try {
                    String productKey = "perf_test_product";
                    String deviceKey = "device_" + threadIndex;
                    for (int j = 0; j < pointsPerThread; j++) {
                        Map<String, DevicePropertyCache> props = new HashMap<>();
                        props.put("temperature", new DevicePropertyCache(Math.random() * 100, System.currentTimeMillis()));
                        iotStorageRepository.saveProperties(productKey, deviceKey, deviceKey, props, System.currentTimeMillis());
                    }
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await();
        long endTime = System.currentTimeMillis();
        double seconds = (endTime - startTime) / 1000.0;
        double pointsPerSecond = totalPoints / seconds;

        System.out.printf("Total Points: %d, Time: %.2f s, Speed: %.2f points/s%n", totalPoints, seconds, pointsPerSecond);
        assert pointsPerSecond >= 100_000 : "写入性能不达标: " + pointsPerSecond;
    }

    @Test
    public void testQueryLatency() {
        String productKey = "perf_test_product";
        String deviceKey = "device_0";
        long start = System.currentTimeMillis() - 86400000; // past 24 hours
        long end = System.currentTimeMillis();

        int testCount = 100;
        long[] latencies = new long[testCount];

        for (int i = 0; i < testCount; i++) {
            long queryStart = System.currentTimeMillis();
            iotStorageRepository.findDevicePropertyHistory(productKey, deviceKey, deviceKey, "temperature", start, end, 1000);
            latencies[i] = System.currentTimeMillis() - queryStart;
        }

        java.util.Arrays.sort(latencies);
        long p99 = latencies[(int) (testCount * 0.99)];
        System.out.printf("Query P99 Latency: %d ms%n", p99);

        assert p99 < 500 : "查询延迟P99不达标: " + p99 + "ms";
    }
}
