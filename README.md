# 知微（Zwei）- 监测预警平台

<p align="center">
  <img src="https://img.shields.io/badge/version-3.9.0-blue.svg" alt="version">
  <img src="https://img.shields.io/badge/license-MIT-green.svg" alt="license">
</p>

知微（Zwei）是一个基于 Spring Boot + Vue3 的监测预警平台，面向物联网设备数据采集、存储、分析与预警场景，提供设备管理、产品/物模型（TSL）、规则引擎、告警联动等能力。

## 功能特性

- **系统管理**：用户/角色/权限、菜单、字典、参数、日志、在线用户、通知公告
- **任务调度**：Quartz 定时任务与执行日志
- **IoT 设备管理**：设备注册、状态管理、在线/心跳、日志
- **产品与物模型（TSL）**：产品、TSL 管理与下发（用于规则/解析/展示）
- **规则引擎**：可视化规则编辑器、表达式校验、规则测试、草稿双轨与原子发布
- **通信端点**：MQTT Server（含 WS/HTTP 管理端口）
- **数据存储**：支持 MySQL / IoTDB 存储模式切换（见配置）

## 代码结构

项目为 Maven 多模块 + 前端独立工程结构：

```text
zwei/
├── server/                         # Spring Boot 入口（打包为 server.jar）
├── framework/                      # 框架与通用能力
│   ├── zwei-common/                # 通用工具、注解、异常、XSS、权限等
│   └── sql/                        # 基础库表（若依/Quartz）
├── module-system/                  # 系统管理
│   └── zwei-system/
├── module-infra/                   # 基础设施
│   ├── zwei-generator/             # 代码生成器
│   └── zwei-quartz/                # 定时任务
├── module-biz/                     # 业务模块
│   └── module-biz-monitor/         # 监测业务
├── module-iot/                     # IoT 模块
│   ├── module-iot-core/            # IoT 核心模型/接口
│   ├── module-iot-device/          # 设备/产品/TSL
│   ├── module-iot-rule/            # 规则引擎（含草稿双轨）
│   ├── module-iot-endpoint/        # 通信端点（MQTT）
│   └── module-iot-storage/         # 存储实现（MySQL/IoTDB）
├── web/                            # 前端（Vite + Vue3 + Element Plus）
└── doc/                            # 文档与 SQL 脚本
    ├── spec/                       # 规则编辑器/TSL 等设计说明
    └── sql/                        # 业务库脚本（含 IoT 模块增量脚本）
```

## 环境要求

- **后端**：JDK 8+，Maven 3.6+，MySQL 5.7+
- **前端**：Node.js 18+（Vite 5），建议使用 **pnpm**（仓库包含 `pnpm-lock.yaml`）

## 快速开始（最小可运行）

### 1）初始化数据库

1. 创建数据库：`zwei`
2. 导入基础表结构：
   - `framework/sql/ry_20250522.sql`
   - `framework/sql/quartz.sql`
3. 导入业务模块脚本（按文件编号顺序执行）：
   - `doc/sql/*.sql`（包含 IoT 模块与规则草稿等增量脚本，例如 `v006_zw_iot_rule_draft.sql`）

### 2）配置后端

后端配置位于：
- `server/src/main/resources/application.yml`
- `server/src/main/resources/application-druid.yml`

关键参数（默认示例值以代码为准）：
- **HTTP 端口**：`server.port`（默认 `8080`）
- **数据库**：`spring.datasource.druid.master.url/username/password`
- **Redis**：`spring.redis.host/port`（默认 `localhost:6378`）
- **存储模式**：`storage.mode`（`iotdb` 或 `mysql`）
- **MQTT Server**：`mqtt.server.*`（默认监听 `1883`，WS `8083`，HTTP 管理端口 `18083`）

### 3）启动后端

开发启动：

```bash
mvn -pl server spring-boot:run
```

打包运行：

```bash
mvn -pl server -am -DskipTests package
java -jar server/target/server.jar
```

最小验证（验证码接口）：

```bash
curl http://localhost:8080/captchaImage
```

### 4）启动前端

```bash
cd web
pnpm install
pnpm dev
```

默认前端端口：`80`（见 `web/vite.config.js`），后端代理前缀：`/dev-api`。

## API 与接口说明

### Swagger / OpenAPI

后端启用 Swagger（见 `swagger.enabled=true`）后，可访问：

- Swagger UI（Springfox）：`http://localhost:8080/swagger-ui/index.html`
- OpenAPI JSON：`http://localhost:8080/v3/api-docs`

前端开发代理：
- `/dev-api/**` → 转发到后端并移除 `/dev-api`
- `^/v3/api-docs/**` → 转发到后端（用于 Swagger UI 资源/JSON）

### 规则引擎（与规则编辑器相关）

说明：编辑器包含“生效规则”与“草稿”双轨体系；只有显式“发布草稿”才会原子替换生效规则。

- 生效规则 CRUD：`/iot/rule`
- 表达式校验：`POST /iot/rule/validate`
- 表达式测试：`POST /iot/rule/test`
- 草稿接口：
  - `GET /iot/rule/draft/{ruleId}`：获取草稿
  - `POST /iot/rule/draft/{ruleId}`：保存草稿（不影响生效规则）
  - `POST /iot/rule/draft/{ruleId}/publish`：发布草稿（原子更新生效规则并清理草稿）
  - `DELETE /iot/rule/draft/{ruleId}`：删除草稿

## 前端开发指南

### 本地开发要求

- Node.js：18+
- 包管理：pnpm（建议），npm 可用但不推荐
- 端口：
  - 前端：`80`（`web/vite.config.js`）
  - 后端：`8080`（`application.yml`）

### 常用命令

```bash
# 单元测试
cd web
pnpm test

# E2E（Playwright）
pnpm e2e
```

## 后端开发指南

### 常用命令

```bash
# 编译（跳过测试）
mvn -DskipTests package

# 单模块编译示例
mvn -pl module-iot/module-iot-rule -am -DskipTests package
```

### 分支策略（建议）

- `main`：稳定发布分支
- `develop`：集成分支
- `feature/<topic>`：功能分支（从 develop 拉出）
- `hotfix/<issue>`：线上修复分支（从 main 拉出）

### 提交信息规范（建议）

采用 Conventional Commits：

```text
feat(rule-editor): 支持规则草稿双轨与原子发布
fix(tsl): 修复缓存预热编码导致的中文乱码
test(web): 补齐规则编辑器单元测试
docs(readme): 更新项目文档
```

### CI/CD 触发条件（建议）

- Push/PR 到 `main`、`develop`：执行后端构建 + 前端构建 + 前端测试
- Tag `v*.*.*`：生成发布包与制品归档

## 版本变更记录（Changelog）

### 3.9.0

- 前端：规则编辑器重构（新增/编辑路由分离、回填修复、TSL 解析修复）
- 前端：规则草稿会话级隔离与精确脏检测（未点击保存不落库）
- 后端：规则草稿双轨存储与原子发布接口（`/iot/rule/draft/*`）
- 后端：修复 Redis 缓存预热默认编码导致的中文字段乱码风险（建议上线后清理旧缓存重建）

## 贡献指南

欢迎提交 Issue / PR：

1. Fork 仓库并创建分支：`feature/<topic>`
2. 保持单次提交粒度清晰，提交信息符合规范
3. 确保通过：
   - 后端编译（至少 `mvn -DskipTests package`）
   - 前端测试（`pnpm test`）
4. 提交 PR 并说明变更动机、影响范围与回归验证方式

## 许可证

本项目采用 MIT 许可证，详见 [LICENSE](LICENSE)。
