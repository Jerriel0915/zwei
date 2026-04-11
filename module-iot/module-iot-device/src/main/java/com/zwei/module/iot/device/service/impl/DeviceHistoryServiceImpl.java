package com.zwei.module.iot.device.service.impl;

import com.zwei.iot.core.thing.domain.DeviceProperty;
import com.zwei.iot.storage.core.IIotStorageRepository;
import com.zwei.module.iot.device.domain.Device;
import com.zwei.module.iot.device.domain.DeviceHistoryItem;
import com.zwei.module.iot.device.domain.DeviceHistoryPage;
import com.zwei.module.iot.device.service.IDeviceHistoryService;
import com.zwei.module.iot.device.service.IDeviceService;
import com.zwei.module.iot.product.domain.Product;
import com.zwei.module.iot.product.service.IProductService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Slf4j
public class DeviceHistoryServiceImpl implements IDeviceHistoryService {
    private static final int DEFAULT_PAGE_SIZE = 1000;
    private static final int MAX_PAGE_SIZE = 10000;
    private final IDeviceService deviceService;
    private final IProductService productService;
    private final IIotStorageRepository iotStorageRepository;

    @Autowired
    DeviceHistoryServiceImpl(IDeviceService deviceService,
                             IProductService productService,
                             IIotStorageRepository iotStorageRepository) {
        this.deviceService = deviceService;
        this.productService = productService;
        this.iotStorageRepository = iotStorageRepository;
    }

    @Override
    public DeviceHistoryPage queryHistory(Long deviceId, Long start, Long end, String fields, Integer pageNum, Integer pageSize) {
        int safePageNum = pageNum == null || pageNum < 1 ? 1 : pageNum;
        int safePageSize = pageSize == null || pageSize < 1 ? DEFAULT_PAGE_SIZE : Math.min(pageSize, MAX_PAGE_SIZE);
        long safeEnd = end == null || end <= 0 ? System.currentTimeMillis() : end;
        long safeStart = start == null || start <= 0 ? safeEnd - 24L * 60L * 60L * 1000L : start;
        if (safeStart > safeEnd) {
            return DeviceHistoryPage.empty(safePageNum, safePageSize);
        }
        DeviceAccessContext context = loadDeviceContext(deviceId);
        if (context == null) {
            return DeviceHistoryPage.empty(safePageNum, safePageSize);
        }
        List<String> fieldList = parseFields(fields);
        if (fieldList.isEmpty()) {
            return DeviceHistoryPage.empty(safePageNum, safePageSize);
        }
        int fetchSize = Math.min(safePageNum * safePageSize, MAX_PAGE_SIZE);
        List<DeviceHistoryItem> merged = new ArrayList<>();
        for (String field : fieldList) {
            List<DeviceProperty> history = iotStorageRepository.findDevicePropertyHistory(
                    context.productKey,
                    context.deviceKey,
                    context.deviceSn,
                    field,
                    safeStart,
                    safeEnd,
                    fetchSize
            );
            for (DeviceProperty property : history) {
                DeviceHistoryItem item = new DeviceHistoryItem();
                item.setTimestamp(property.getTime());
                item.setField(field);
                item.setValue(property.getValue());
                merged.add(item);
            }
        }
        merged.sort(Comparator.comparing(DeviceHistoryItem::getTimestamp));
        int total = merged.size();
        int fromIndex = Math.min((safePageNum - 1) * safePageSize, total);
        int toIndex = Math.min(fromIndex + safePageSize, total);
        List<DeviceHistoryItem> pageRows = total == 0 ? Collections.emptyList() : merged.subList(fromIndex, toIndex);
        DeviceHistoryPage page = new DeviceHistoryPage();
        page.setPageNum(safePageNum);
        page.setPageSize(safePageSize);
        page.setTotal((long) total);
        page.setRows(pageRows);
        return page;
    }

    @Override
    public List<String> queryFields(Long deviceId, Long start, Long end) {
        long safeEnd = end == null || end <= 0 ? System.currentTimeMillis() : end;
        long safeStart = start == null || start <= 0 ? 0L : start;
        if (safeStart > safeEnd) {
            return Collections.emptyList();
        }
        DeviceAccessContext context = loadDeviceContext(deviceId);
        if (context == null) {
            return Collections.emptyList();
        }
        List<String> fields = iotStorageRepository.findDevicePropertyFields(
                context.productKey,
                context.deviceKey,
                context.deviceSn,
                safeStart,
                safeEnd
        );
        return fields == null ? Collections.emptyList() : fields.stream()
                .filter(field -> field != null && !field.trim().isEmpty())
                .distinct()
                .collect(Collectors.toList());
    }

    @Override
    public Map<String, DeviceHistoryItem> queryLatest(Long deviceId, Long start, Long end, String fields) {
        long safeEnd = end == null || end <= 0 ? System.currentTimeMillis() : end;
        long safeStart = start == null || start <= 0 ? safeEnd - 24L * 60L * 60L * 1000L : start;
        if (safeStart > safeEnd) {
            return Collections.emptyMap();
        }
        DeviceAccessContext context = loadDeviceContext(deviceId);
        if (context == null) {
            return Collections.emptyMap();
        }
        List<String> fieldList = parseFields(fields);
        if (fieldList.isEmpty()) {
            fieldList = queryFields(deviceId, safeStart, safeEnd);
        }
        Map<String, DeviceHistoryItem> latestMap = new HashMap<>();
        for (String field : fieldList) {
            List<DeviceProperty> history = iotStorageRepository.findDevicePropertyHistory(
                    context.productKey,
                    context.deviceKey,
                    context.deviceSn,
                    field,
                    safeStart,
                    safeEnd,
                    1
            );
            if (history == null || history.isEmpty()) {
                continue;
            }
            DeviceProperty property = history.get(0);
            DeviceHistoryItem item = new DeviceHistoryItem();
            item.setTimestamp(property.getTime());
            item.setField(field);
            item.setValue(property.getValue());
            latestMap.put(field, item);
        }
        return latestMap;
    }

    private List<String> parseFields(String fields) {
        String source = fields == null ? "" : fields;
        return Arrays.stream(source.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .distinct()
                .collect(Collectors.toList());
    }

    private DeviceAccessContext loadDeviceContext(Long deviceId) {
        Device device = deviceService.selectDeviceById(deviceId);
        if (device == null || device.getProductId() == null || device.getDeviceKey() == null || device.getSn() == null) {
            return null;
        }
        Product product = productService.selectProductById(device.getProductId());
        if (product == null || product.getProductKey() == null) {
            return null;
        }
        return new DeviceAccessContext(product.getProductKey(), device.getDeviceKey(), device.getSn());
    }

    private static class DeviceAccessContext {
        private final String productKey;
        private final String deviceKey;
        private final String deviceSn;

        private DeviceAccessContext(String productKey, String deviceKey, String deviceSn) {
            this.productKey = productKey;
            this.deviceKey = deviceKey;
            this.deviceSn = deviceSn;
        }
    }
}
