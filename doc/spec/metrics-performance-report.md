# 实时监控接口性能测试报告

## 测试范围

- GET /api/metrics/snapshot
- GET /api/device/{deviceId}/history
- WebSocket /ws/metrics

## 测试脚本

- JMeter 脚本：doc/spec/metrics-jmeter.jmx
- 建议执行命令：

```bash
jmeter -n -t doc/spec/metrics-jmeter.jmx -l doc/spec/metrics-jmeter-result.jtl -e -o doc/spec/metrics-jmeter-html
```

## 指标判定标准

- API QPS：≥ 500
- API P99：≤ 200ms
- 看板并发连接：1000 连接时 CPU ≤ 60%
- 内存增长：< 50MB / 15min

## 结果记录模板

- Snapshot QPS：
- Snapshot P99(ms)：
- History QPS：
- History P99(ms)：
- WebSocket 并发连接数：
- 服务器 CPU：
- 服务器内存增长：

## 截图清单

- JMeter Summary Report 截图
- JMeter Dashboard P99 曲线截图
- 服务器 CPU/内存监控截图
