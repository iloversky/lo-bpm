# 并发处理规约

规则编号前缀：`CONCURRENT`。涉及线程、线程池、锁、并发容器、ThreadLocal 时加载本文档。

## 线程与线程池

- **CONCURRENT-1【强制】** 创建线程或线程池时请指定有意义的线程名称，方便出错时回溯。正例：`Thread t = new Thread(() -> {...}, "order-pay-thread");` 线程池建议自定义 `ThreadFactory` 设置名称。
- **CONCURRENT-2【强制】** 线程资源必须通过线程池提供，不允许在应用中自行显式创建线程。说明：显式创建线程缺乏统一管理，频繁创建销毁开销大。
- **CONCURRENT-3【强制】** 线程池不允许使用 `Executors` 去创建，而是通过 `ThreadPoolExecutor` 的方式，这样的处理方式能让写的同学更加明确线程池的运行规则，规避资源耗尽的风险。说明：
  - `FixedThreadPool` / `SingleThreadPool`：允许的请求队列长度为 `Integer.MAX_VALUE`，可能堆积大量请求，导致 OOM；
  - `CachedThreadPool` / `ScheduledThreadPool`：允许的创建线程数量为 `Integer.MAX_VALUE`，可能创建大量线程，导致 OOM。
  - 正例：
    ```java
    ThreadPoolExecutor executor = new ThreadPoolExecutor(
        corePoolSize, maximumPoolSize, keepAliveTime, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(queueSize),
        new ThreadFactoryBuilder().setNameFormat("biz-thread-%d").build(),
        new ThreadPoolExecutor.CallerRunsPolicy());
    ```
- **CONCURRENT-4【强制】** `SimpleDateFormat` 是线程不安全的类，一般不要定义为 static 变量；如果定义为 static，必须加锁，或者使用 `DateUtils` 工具类；JDK8+ 推荐使用 `DateTimeFormatter`（线程安全）。正例：`private static final DateTimeFormatter DF = DateTimeFormatter.ofPattern("yyyy-MM-dd");`
- **CONCURRENT-5【强制】** 必须回收自定义的 ThreadLocal 变量，尤其在线程池场景下，经常存在线程复用。尽量使用 `try-finally` 中 `ThreadLocal.remove()`。
- **CONCURRENT-6【强制】** 多线程并行处理定时任务时，`Timer` 运行多个 `TimeTask` 时只要其中之一没有捕获抛出的异常，其他任务会自动终止，使用 `ScheduledExecutorService` 代替。
- **CONCURRENT-7【推荐】** 使用 `CountDownLatch` 进行异步转同步操作时，每个线程退出前必须调用 `countDown()` 方法，注意线程执行代码可能抛异常时也要保证 countDown（放在 finally 中），避免主线程无法等待至 `countDown` 执行，直到超时。
- **CONCURRENT-8【推荐】** 避免 Random 实例被多线程使用，竞争会导致性能下降。JDK7+ 可直接使用 `ThreadLocalRandom`。正例：`ThreadLocalRandom.current().nextInt(...)`

## 锁与同步

- **CONCURRENT-9【强制】** 在并发场景下，通过双重检查锁（double-checked locking）实现延迟初始化时，需要一个 volatile 修饰的引用字段来防止指令重排序。正例：
  ```java
  private static volatile Singleton instance;
  public static Singleton getInstance() {
      if (instance == null) {
          synchronized (Singleton.class) {
              if (instance == null) { instance = new Singleton(); }
          }
      }
      return instance;
  }
  ```
- **CONCURRENT-10【强制】** 并发修改同一记录时，避免更新丢失，需要加锁。要么在应用层加锁，要么在缓存加锁，要么在数据库层使用乐观锁（version 字段），使用 `version` 作为更新依据。
- **CONCURRENT-11【强制】** 在使用阻塞等待获取锁的方式中，必须在 `try` 代码块之外，且在加锁方法与 `try` 代码块之间没有任何可能抛出异常的方法调用，避免加锁成功后异常导致无法解锁。另外，在 `unlock` 方法调用时，必须判断当前线程是否持有锁（Java 14 前的 ReentrantLock 建议在 finally 中 unlock 前判断 `isHeldByCurrentThread()`）。正例：
  ```java
  lock.lock();
  try { ... } finally { lock.unlock(); }
  ```
  反例：`lock.lock(); try { ... } catch { ... } finally { ... }` 中 lock 与 try 之间有调用。
- **CONCURRENT-12【强制】** 使用 `Lock` 的场景必须配对 `unlock()` 放在 `finally` 块中；`tryLock` 返回 false 时不要继续执行临界区逻辑。
- **CONCURRENT-13【强制】** 多线程有共享变量访问时，使用 `volatile` 保证可见性；但 volatile 不能保证原子性，复合操作（如计数）需使用 `AtomicInteger` 等原子类或加锁。
- **CONCURRENT-14【推荐】** `HashMap` 在多线程场景下可能形成环形链表导致死循环（JDK8 依然存在数据覆盖问题），多线程环境使用 `ConcurrentHashMap` 而不是 `Collections.synchronizedMap` 或 `Hashtable`。
- **CONCURRENT-15【推荐】** 尽量减少锁的作用范围，缩小临界区；避免在持锁期间执行 IO、远程调用等耗时操作。

## 线程安全细节

- **CONCURRENT-16【强制】** 使用 `ConcurrentHashMap` 时，禁止使用 `containsKey` + `get` 两步操作，并发下可能取错；使用 `putIfAbsent` / `computeIfAbsent`。
- **CONCURRENT-17【强制】** 不要在多线程间用共享可变 static 集合传递数据；确需共享时使用并发容器。
- **CONCURRENT-18【推荐】** `ThreadLocal` 建议 `private static final` 修饰；变量不回收可能导致内存泄漏（尤其在线程池中）。
