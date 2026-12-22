# OOP 与集合处理规约

规则编号前缀：`OOP`（面向对象）、`COLLECT`（集合处理）。

## OOP

- **OOP-1【强制】** 不要使用过时的类或方法。反例：`new Date().getYear()`、`new SimpleDateFormat("yyyy-MM-dd")` 被弃用场景。使用 `java.time` 系列。
- **OOP-2【强制】** 所有的覆写方法必须加 `@Override` 注解。
- **OOP-3【强制】** 相同参数类型、相同业务含义的函数才能使用可变参数，可变参数必须放在参数列表的最后。正例：`public List<User> listUsers(String type, Long... ids)`。
- **OOP-4【强制】** 对外部正在调用或者二方库依赖的接口，不允许修改方法签名，避免对接口调用方产生影响；接口过时必须加 `@Deprecated` 并清晰说明新接口。
- **OOP-5【强制】** 不能使用过时的类或方法的前提下，禁止使用 `Object` 的方法重新实现功能。
- **OOP-6【强制】** Object 的 `equals` 方法容易抛空指针异常，应使用常量或确定有值的对象来调用 equals。正例：`"test".equals(object)`；反例：`object.equals("test")`。
- **OOP-7【强制】** 所有整型包装类对象之间值的比较，全部使用 `equals` 方法比较。说明：`Integer` 缓存区间 -128~127 之外 `==` 结果不可预期。同理 `Double`、`Long` 等包装类型比较。
- **OOP-8【强制】** 浮点数之间的等值判断，基本数据类型不能用 `==` 比较；包装数据类型不能用 `equals` 判断。推荐使用误差范围判断或 `BigDecimal`。正例：`BigDecimal.valueOf(0.1).compareTo(BigDecimal.valueOf(0.1)) == 0`。
- **OOP-9【强制】** 定义 DO/DTO/VO 等 POJO 类时，不要设定任何属性默认值。反例：某业务字段的默认值为 `null` 被查库后又覆盖，导致问题难排查。
- **OOP-10【强制】** 序列化类新增属性时，请不要修改 `serialVersionUID` 字段；如果完全不兼容升级，需修改 `serialVersionUID` 值。
- **OOP-11【强制】** 构造方法里禁止加入任何业务逻辑，如果有初始化逻辑，请放在 `init` 方法中。
- **OOP-12【强制】** POJO 类必须写 `toString` 方法（继承 `Lombok` 的除外），便于排查问题时查看属性值；如果继承另一个 POJO 类，注意手动加上 `super.toString()`。
- **OOP-13【强制】** POJO 类中不要使用 `clone` 方法，可使用拷贝构造函数或拷贝工厂完成浅拷贝。
- **OOP-14【强制】** 禁止在 POJO 类中同时存在对应属性 `xxx` 的 `isXxx()` 和 `getXxx()` 方法（框架反射调用时取值歧义）。
- **OOP-15【推荐】** 类成员与方法访问控制从严：如果不允许外部直接通过 new 创建对象，构造方法必须是 private；工具类不允许有 public 或 default 构造方法；类非 static 成员变量并且与子类共享时必须是 protected；仅仅与类本身使用时必须是 private；static 成员变量仅类本身使用时必须 private；static 变量若考虑被继承使用，protected 优于 default。
- **OOP-16【强制】** `equals` 方法被覆盖后，必须同时覆盖 `hashCode`。规则：equals 相等则 hashCode 必须相等；hashCode 不变时重写 equals 不影响。
- **OOP-17【推荐】** 使用索引访问用 String 的 split 方法得到的数组时，需做最后一个分隔符后内容的检查。
- **OOP-18【强制】** 使用工具类 `Arrays.asList()` 把数组转换成集合时，不能使用其修改集合相关的方法（`add/remove/clear`），它会抛 `UnsupportedOperationException`；且 `asList` 返回的是数组的视图，修改数组元素集合也会变。
- **OOP-19【强制】** 不要在 foreach 循环里进行元素的 `remove/add` 操作，`remove` 元素请使用 `Iterator` 方式；并发场景需要对 Iterator 加锁。正例：`iterator.remove();`（Java 8+ 可用 `list.removeIf(...)`）。
- **OOP-20【强制】** 在 JDK7 及以上版本，`ExecutorService` 能用 `try-with-resources` 管理的资源必须在 finally 中关闭（此处指通用资源关闭规则），尤其是流、连接。

## 集合 COLLECT

- **COLLECT-1【强制】** 关于 `hashCode` 和 `equals` 的处理：
  - 只要重写 `equals`，就必须重写 `hashCode`；
  - 因为 Set 存储的是不重复的对象，依据 `hashCode` 和 `equals` 进行判断，所以 Set 存储的对象必须重写这两个方法；
  - 如果自定义对象作为 Map 的 key，必须重写 `hashCode` 和 `equals`。
- **COLLECT-2【强制】** ArrayList 的 `subList` 结果不可强转成 ArrayList，否则抛 `ClassCastException`（返回的是内部类 SubList）。且 `subList` 修改会影响原列表。
- **COLLECT-3【强制】** 使用 Map 的方法 `keySet()/values()/entrySet()` 返回集合对象时，不可以对其进行添加元素操作，否则抛 `UnsupportedOperationException`。
- **COLLECT-4【强制】** `Collections` 类中的对象返回的空集合对象（如 `emptyList()`）不可添加/删除元素。
- **COLLECT-5【强制】** 在集合类中把 `size` 转换成数值时注意 `size() == 0` 而不是 `size() > 0` 判空；判断所有集合内部的元素是否为空，使用 `isEmpty()` 方法，而不是 `size() == 0` 的方式（某些集合 `size()` 需要遍历）。
- **COLLECT-6【强制】** 使用 `java.util.stream.Collectors.toMap()` 时，当 value 为 null 会抛 NPE；且 key 相同冲突时必须指定 merge function（第三个参数），否则抛 `IllegalStateException`。
- **COLLECT-7【强制】** `ArrayList` 指定初始容量时 `Arrays.asList()` 得到的列表不可变；集合初始化时，指定集合初始值大小（估算容量），减少扩容开销。正例：`new HashMap<>(expectedSize / 0.75 + 1)`，推荐用 `initialCapacity = (元素个数 / 0.75 + 1)`。
- **COLLECT-8【强制】** 遍历 Map 时使用 `entrySet()`，而不是 `keySet()` 后再 `get(key)`（后者多一次查找）。仅需要 key 或 value 时用 `keySet()`/`values()`。
- **COLLECT-9【强制】** 高度注意 Map 类集合 K/V 能否存储 null 值的情况：HashMap 允许 null K/V；Hashtable 不允许；TreeMap 的 key 不允许 null（需 Comparable），value 可为 null；ConcurrentHashMap 的 K/V 均不允许 null。
- **COLLECT-10【强制】** 在无泛型限制的情况下优先使用泛型集合（JDK7+ 使用菱形语法）；集合泛型定义时使用通配符 `<? extends T>`（读）、`<? super T>`（写）遵循 PECS 原则。
- **COLLECT-11【推荐】** 不要在多线程下共享一个 `SimpleDateFormat`（另见 concurrency），也不要在并发环境把 ArrayList 换成 Vector（性能差）。
- **COLLECT-12【推荐】** `CountDownLatch`、并发修改检测 `ConcurrentModificationException`：迭代器遍历时修改集合必须使用 Iterator 的 remove。
