# 异常与日志规约

规则编号前缀：`EXCEPT`（异常）、`LOG`（日志）。

## 异常 EXCEPT

- **EXCEPT-1【强制】** Java 类库中定义的一类 RuntimeException 可以通过预先检查进行规避，而不应该通过 catch 来处理，如：`IndexOutOfBoundsException`、`NullPointerException`、`ClassCastException` 等。正例：`if (obj != null)` 检查；反例：catch NPE。
- **EXCEPT-2【强制】** 异常不要用来做流程控制、条件控制，因为异常的处理效率比条件分支低。
- **EXCEPT-3【强制】** 进行防御性检查时，优先使用 JDK 提供的标准异常（`IllegalArgumentException`、`IllegalStateException` 等）。
- **EXCEPT-4【强制】** 捕获异常是为了处理它，不要捕获了却什么都不处理而抛弃之；如果不想处理它，请将该异常抛给它的调用者。最外层的业务使用者必须处理异常，将其转化为用户可以理解的内容。
- **EXCEPT-5【强制】** 有 try 块放到了事务代码中，catch 异常后如果需要回滚事务，一定要注意手动回滚事务（`TransactionAspectSupport.currentTransactionStatus().setRollbackOnly()` 或重新抛出 RuntimeException）。
- **EXCEPT-6【强制】** 不能在 finally 块中使用 return，finally 块中的 return 返回后方法直接结束，不会执行 try 块中的 return 语句，且会吞掉异常。
- **EXCEPT-7【强制】** 捕获异常与抛异常，必须是完全匹配，或者捕获异常是抛异常的父类。说明：如果预期对方抛的是绣球，实际抛出的是铅球，将产生幽默效果。
- **EXCEPT-8【强制】** 在调用 RPC、二方包、或动态生成类的相关方法时，捕捉异常必须使用 `Throwable` 类来进行拦截（防止 `Error`、`NoSuchMethodException` 等未知异常）。
- **EXCEPT-9【强制】** 方法的返回值可以为 null，不强制返回空集合或者空对象，但必须添加注释充分说明什么情况下会返回 null 值，调用方需要进行 null 判断。
- **EXCEPT-10【推荐】** 防止 NPE 是程序员的基本修养。产生 NPE 的常见场景：返回类型为基本数据类型，return 包装数据类型的对象时可能为 null（如数据库查询结果可能为 null 时拆箱）；数据库查询结果可能为 null；集合元素即使 isNotEmpty，取出的数据元素也可能为 null；远程调用返回对象一律要求进行空指针判断；对于 Session 中获取的数据进行 null 判断；级联调用 `obj.getA().getB().getC()` 易产生 NPE，用 JDK8 的 `Optional` 防止级联 NPE。
- **EXCEPT-11【推荐】** 定义时区分 unchecked / checked 异常，避免直接使用 `RuntimeException` 抛出，更不允许抛出 `Exception` 或者 `Throwable`，应使用有业务含义的自定义异常类（如 `BusinessException`）。
- **EXCEPT-12【推荐】** 避免重复的代码（DRY），不要复制粘贴代码。可用公共方法抽取、公共异常处理等手段避免重复代码。
- **EXCEPT-13【参考】** 异常信息要包含两类信息：案发现场信息和异常堆栈信息。如果不处理，那么通过关键字 `throws` 往上抛。
- **EXCEPT-14【强制】** 使用 `try-with-resources` 代替 `try-finally` 关闭资源（JDK7+），避免流、连接忘记关闭导致内存泄漏。正例：
  ```java
  try (InputStream in = new FileInputStream(file)) { ... }
  ```

## 日志 LOG

- **LOG-1【强制】** 应用中不可直接使用日志系统（Log4j、Logback）中的 API，而应依赖使用日志框架 SLF4J 中的 API，使用门面模式的日志框架，有利于维护和各个类的日志处理方式统一。正例：
  ```java
  private static final Logger LOGGER = LoggerFactory.getLogger(Xxx.class);
  ```
- **LOG-2【强制】** 日志至少保存 15 天，因为有些异常具有"周期性"。
- **LOG-3【强制】** 对 trace/debug/info 级别的日志输出，必须使用条件输出形式或者使用占位符的方式。正例：`LOGGER.debug("Processing trade with id: {} and symbol: {}", id, symbol);` 反例：字符串拼接 `"Processing trade with id: " + id`（即使级别不输出也会执行拼接）。
- **LOG-4【强制】** 不允许记录日志后又抛出异常，因为这样会多次打印日志，使得用户通过日志无法准确定位。不要出现"先打日志再抛 RuntimeException"的重复记录。
- **LOG-5【强制】** 谨慎地记录日志。生产环境禁止输出 debug 日志；有选择地输出 info 日志；如果使用 warn 来记录用户行为相关的信息，注意量的问题（warn 级别大量刷屏需升级处理策略）。
- **LOG-6【强制】** 可以使用 warn 日志级别来记录用户输入参数错误的情况，避免用户投诉时无所适从。如不需要，可在异常信息的 message 中描述。
- **LOG-7【推荐】** 系统日志建议打上 traceId 等链路信息，方便链路追踪（若有分布式追踪组件）。
- **LOG-8【强制】** 生产环境日志中不得输出用户的敏感信息（密码、手机号、身份证号、银行卡号等），需要脱敏处理。
- **LOG-9【强制】** 异常日志必须打印异常堆栈：`LOGGER.error("msg with param {}", param, e);`（e 作为最后一个参数传入），反例：`LOGGER.error(e.getMessage(), e);` 丢失上下文参数。
- **LOG-10【强制】** 禁止使用 `System.out.println()`、`e.printStackTrace()` 输出日志（不经日志框架，无法集中管控且影响性能）。
- **LOG-11【推荐】** 日志语言尽量使用英文，避免中文与编码问题导致解析困难（视团队规范，可放宽）。
