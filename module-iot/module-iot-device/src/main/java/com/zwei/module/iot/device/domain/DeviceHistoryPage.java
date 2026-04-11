package com.zwei.module.iot.device.domain;

import java.util.Collections;
import java.util.List;

public class DeviceHistoryPage {
    private Long total;
    private Integer pageNum;
    private Integer pageSize;
    private List<DeviceHistoryItem> rows;

    public static DeviceHistoryPage empty(Integer pageNum, Integer pageSize) {
        DeviceHistoryPage page = new DeviceHistoryPage();
        page.setTotal(0L);
        page.setPageNum(pageNum);
        page.setPageSize(pageSize);
        page.setRows(Collections.emptyList());
        return page;
    }

    public Long getTotal() {
        return total;
    }

    public void setTotal(Long total) {
        this.total = total;
    }

    public Integer getPageNum() {
        return pageNum;
    }

    public void setPageNum(Integer pageNum) {
        this.pageNum = pageNum;
    }

    public Integer getPageSize() {
        return pageSize;
    }

    public void setPageSize(Integer pageSize) {
        this.pageSize = pageSize;
    }

    public List<DeviceHistoryItem> getRows() {
        return rows;
    }

    public void setRows(List<DeviceHistoryItem> rows) {
        this.rows = rows;
    }
}
