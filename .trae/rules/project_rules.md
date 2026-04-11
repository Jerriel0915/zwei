# 日志记录
- 所有服务类和控制器类都应添加 `@Slf4j` 注解，用于日志记录。
- 日志记录应遵循 SLF4J 规范，使用 `log` 变量进行日志输出。
- 禁止在业务逻辑中直接使用 `System.out.println` 或 `System.err.println` 进行日志输出。

# 数据库规范
- 表名都加前缀 `zw_`，例如 `zw_product_change_log`。
- 表名都采用下划线命名法，例如 `zw_product_change_log`。


# Java规范

- 接口命名都需要大写字母I开头且不以Service，例如 `IDeviceAuthentication`。

# 项目构建
- 项目采用pnpm作为包管理工具。
- 项目采用Maven作为项目管理工具。
- 前端启动开发服务的命令：`npm run dev`, 该命令会启动一个本地开发服务器，监听默认端口 `80`。

# 缓存规范
- 所有 Redis 键必须使用统一前缀并在 `CacheSchemaRegistry` 中登记类型Schema。
- 缓存写入必须经过 `RedisCache` 的类型校验，禁止绕过校验直接写入不确定类型对象。
- 缓存读取必须使用 `redisCache.getCacheObject(key, Class)` 或等效的显式类型读取方式。
- 发现缓存读取类型不一致时，必须执行容错转换或清理脏缓存，禁止直接强制类型转换。
- 前端 `localStorage/sessionStorage` 的 JSON 缓存必须通过 `web/src/plugins/cache.js` 统一读写。
- 缓存相关改动必须补充测试，覆盖类型匹配、类型不匹配、异常序列化/反序列化三类场景。

# 代码评审Checklist
- 检查新增缓存键是否已登记 Schema。
- 检查缓存读写是否记录数据类型日志。
- 检查是否存在 `getCacheObject` 的隐式泛型强转。
- 检查是否存在直接 `localStorage.getItem + JSON.parse` 的绕过写法。
- 检查异常缓存值是否有降级处理（转换或删除）。
