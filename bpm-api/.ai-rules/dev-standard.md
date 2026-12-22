# AI 开发规范（阿里巴巴 Java 开发手册 · 黄山版 · 精炼执行版）

> **适用时机：AI 编写/修改任何 Java 代码时，本文件所有【强制】项必须无条件遵守。**
> 详细背景、错误/正确示例与完整规则见本目录 `review/` 下对应主题文档。

## 1. 命名与结构

- 类名 UpperCamelCase，方法/变量/参数 lowerCamelCase，常量 `UPPER_SNAKE_CASE`，包名全小写单数。
- 禁止拼音与英文混合命名、不规范缩写（望文不知义）；Service 层方法按 get/list/count/save/remove/update 命名。
- POJO 布尔属性**不加** `is` 前缀（用 `deleted`，不用 `isDeleted`）。
- 类、类属性、类方法必须写 Javadoc（`/** */`），类上带 `@author`、`@date`。
- 抽象类以 `Abstract`/`Base` 开头，异常类以 `Exception` 结尾，枚举类以 `Enum` 结尾。

## 2. 常量与字面量

- 禁止魔法值，比较用的字面量必须提取为具名常量。
- long 字面量用大写 `L` 结尾（`2L`），不用小写 `l`。

## 3. 对象与集合

- 包装类型（Integer/Long 等）比较一律用 `equals`，禁用 `==`（缓存区间外结果不可预期）。
- `equals` 调用把常量放前面（`"abc".equals(s)`）防 NPE；或优先用 `Objects.equals()`。
- 浮点数比较用 `BigDecimal.compareTo`，金额计算禁止 float/double。
- 覆写 `equals` 必须同时覆写 `hashCode`。
- 禁止在 foreach 循环中 add/remove 元素，用 `removeIf` 或 Iterator。
- `Arrays.asList()` 返回的列表不可 add/remove。
- 集合初始化预估容量（HashMap: `(预期元素数 / 0.75 + 1)`）。
- 遍历 Map 用 `entrySet()`，不用 `keySet()` 后再 `get(key)`。
- `Collectors.toMap()` 必须显式指定 merge 函数（第三个参数），且注意 value 为 null 会抛 NPE。
- POJO 不设属性默认值；必须实现 `toString`（Lombok 除外）。

## 4. 并发

- **禁止** `Executors` 创建线程池，必须用 `ThreadPoolExecutor` 显式指定核心参数 + 有界队列 + 命名 ThreadFactory + 拒绝策略。
- **禁止** 直接 `new Thread`，线程资源必须由线程池提供。
- `SimpleDateFormat` 禁止 static 共享，用 `DateTimeFormatter`（线程安全）。
- ThreadLocal 用完必须在 finally 中 `remove()`；声明为 `private static final`。
- 共享可变状态：用 `ConcurrentHashMap`（不用 Hashtable/synchronizedMap）、`AtomicXxx` 或加锁；volatile 只保证可见性不保证原子性。
- 加锁必须与 `unlock()` 配对放在 try/finally 中。

## 5. 异常与日志

- 日志统一 SLF4J 门面：`private static final Logger LOGGER = LoggerFactory.getLogger(Xxx.class);`
- **禁止** `System.out.println`、`e.printStackTrace()`。
- 日志用 `{}` 占位符（`LOGGER.info("order {} paid", orderId)`），禁止字符串拼接。
- 异常打印必须带堆栈：`LOGGER.error("msg {}", param, e);`
- 不吞异常：捕获后必须处理或上抛；`finally` 中禁止 `return`。
- 外部资源（流、连接）必须用 try-with-resources。
- 用预检查规避 NPE/越界，而不是 catch RuntimeException；远程/数据库返回结果必须判空。
- 禁止直接 `throw new Exception/Throwable`，用有业务含义的自定义异常（如 `BusinessException`）。
- 生产日志不得输出密码、手机号等敏感信息（需脱敏）。

## 6. SQL 与安全

- SQL 一律参数化（MyBatis 用 `#{}`）；**禁止字符串拼接 SQL**；`${}` 仅限内部白名单的表名/排序字段。
- **禁止** 代码中硬编码密码、AK/SK、token。
- 数据库字段 `is_xxx` tinyint 表示是否；表必备 `id`/`gmt_create`/`gmt_modified`；禁止 float/double 存金额（用 decimal）。
- 禁止左模糊/全模糊查询 `like '%xx'`；`in` 元素控制在 1000 以内。

## 7. 方法与控制语句

- 单方法 ≤ 80 行，单行 ≤ 120 字符，4 空格缩进（禁 Tab）。
- 用卫语句提前 return 替代 3 层以上 if-else；复杂布尔表达式提取为有意义的 boolean 变量。
- switch 必须有 default，String 类型 switch 前必须判 null。
- if/for/while 即使单行也必须加大括号。

## 8. 事务与测试

- `@Transactional` 注意回滚场景（catch 后需手动 `setRollbackOnly()` 或重抛 RuntimeException）；不要滥用事务。
- 核心业务新增/修改代码必须补单元测试：AIR 原则（自动化/独立/可重复），不依赖数据库和网络（用 mock），写在 `src/test/java`。

---
*以上为编写代码时的执行底线。审查代码时按 AGENTS.md 中的审查流程，对照 `review/` 目录完整规约逐条检查。*
