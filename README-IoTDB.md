# Zwei IoTDB 存储接入说明

## 1. Docker Compose 一键启动

```yaml
version: "3.8"
services:
  iotdb:
    image: apache/iotdb:2.0.3-standalone
    container_name: zwei-iotdb
    ports:
      - "6667:6667"
      - "18080:18080"
    environment:
      - cn_internal_address=0.0.0.0
      - dn_rpc_address=0.0.0.0
    restart: unless-stopped
```

启动命令：

```bash
docker compose up -d
```

## 2. 服务端配置

启用 `server/src/main/resources/application-iotdb.yml`：

```yaml
iot:
  storage:
    iotdb:
      enabled: true
      jdbc-url: jdbc:iotdb://127.0.0.1:6667/
      username: root
      password: root
```

## 3. 初始化存储组脚本

```sql
CREATE DATABASE root.zwei_demo;
SET STORAGE GROUP TO root.zwei_demo;
```

产品-设备-测点路径规则：

```text
root.{productKey}.{deviceKey}.{propertyIdentifier}
```

## 4. 常用 SQL 查询示例

写入：

```sql
INSERT INTO root.demo_product.demo_device(timestamp, temperature, humidity)
VALUES (1741939200000, 25.6, 68);
```

按属性查最近数据：

```sql
SELECT temperature
FROM root.demo_product.demo_device
WHERE time >= 1741939100000 AND time <= 1741939300000
ORDER BY TIME DESC
LIMIT 100;
```

查看时序：

```sql
SHOW TIMESERIES root.demo_product.demo_device.*;
```

删除时序：

```sql
DROP TIMESERIES root.demo_product.demo_device.temperature;
```

## 5. Prometheus 与 Grafana

Prometheus 采集地址：

```text
http://{server-host}:8080/actuator/prometheus
```

新增指标：

- `iotdb.write.success`
- `iotdb.write.error`
- `iotdb.write.latency`
- `iotdb.structure.sync.success`
- `iotdb.structure.sync.error`
- `iotdb.structure.sync.latency`
- `iotdb.write.queue.size`
