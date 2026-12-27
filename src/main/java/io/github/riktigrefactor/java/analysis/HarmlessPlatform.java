package io.github.riktigrefactor.java.analysis;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;

/**
 * The types of the JDK whose code does nothing with an object that it gets but keep it, hand it on, and call the
 * methods of interfaces and of Object, as their documentation says. So it reads no names of the object's class or of its
 * members. What ServiceLoader reads is in files that the tool reads too, the members of java.lang.reflect act on what is
 * found already, and the names that serialization writes are a limitation (limitations.md). A type of the JDK that is not here may read names.
 */
final class HarmlessPlatform {
    private static final Map<String, String> TYPES = Map.ofEntries(
            Map.entry("java.lang", """
                    Appendable AutoCloseable Boolean Byte CharSequence Character Cloneable Comparable Double Enum Float
                    InheritableThreadLocal Integer Iterable Long Math Number Object Readable Record Runnable Runtime
                    ScopedValue Short StrictMath String StringBuffer StringBuilder System Thread ThreadGroup ThreadLocal
                    Void"""),
            Map.entry("java.lang.annotation", "Annotation"),
            Map.entry("java.lang.constant", "Constable ConstantDesc"),
            Map.entry("java.lang.ref", "Cleaner PhantomReference Reference ReferenceQueue SoftReference WeakReference"),
            Map.entry("java.lang.reflect", """
                    AccessibleObject AnnotatedElement Array Constructor Executable Field GenericArrayType Member Method
                    Modifier Parameter ParameterizedType Type TypeVariable WildcardType"""),
            Map.entry("java.util", """
                    AbstractCollection AbstractList AbstractMap AbstractQueue AbstractSequentialList AbstractSet ArrayDeque
                    ArrayList Arrays Base64 BitSet Calendar Collection Collections Comparator Currency Date Deque
                    Dictionary DoubleSummaryStatistics EnumMap EnumSet Enumeration EventListener EventObject Formatter GregorianCalendar HashMap
                    HashSet Hashtable HexFormat IdentityHashMap IntSummaryStatistics Iterator LinkedHashMap LinkedHashSet
                    LinkedList List ListIterator Locale LongSummaryStatistics Map NavigableMap NavigableSet Objects
                    Optional OptionalDouble OptionalInt OptionalLong PrimitiveIterator PriorityQueue Properties Queue
                    Random RandomAccess Scanner SequencedCollection SequencedMap SequencedSet ServiceLoader Set SortedMap SortedSet
                    Spliterator Spliterators SplittableRandom Stack StringJoiner StringTokenizer TimeZone Timer TimerTask
                    TreeMap TreeSet UUID Vector WeakHashMap"""),
            Map.entry("java.util.function", "*"),
            Map.entry("java.util.stream", """
                    BaseStream Collector Collectors DoubleStream Gatherer Gatherers IntStream LongStream Stream
                    StreamSupport"""),
            Map.entry("java.util.regex", "MatchResult Matcher Pattern"),
            Map.entry("java.util.concurrent", """
                    AbstractExecutorService ArrayBlockingQueue BlockingDeque BlockingQueue Callable CompletableFuture
                    CompletionService CompletionStage ConcurrentHashMap ConcurrentLinkedDeque ConcurrentLinkedQueue
                    ConcurrentMap ConcurrentNavigableMap ConcurrentSkipListMap ConcurrentSkipListSet CopyOnWriteArrayList
                    CopyOnWriteArraySet CountDownLatch CountedCompleter CyclicBarrier DelayQueue Delayed Exchanger
                    Executor ExecutorCompletionService ExecutorService Executors Flow ForkJoinPool ForkJoinTask Future
                    FutureTask LinkedBlockingDeque LinkedBlockingQueue LinkedTransferQueue Phaser PriorityBlockingQueue
                    RecursiveAction RecursiveTask RunnableFuture ScheduledExecutorService ScheduledFuture
                    ScheduledThreadPoolExecutor Semaphore SubmissionPublisher SynchronousQueue ThreadFactory
                    ThreadLocalRandom ThreadPoolExecutor TimeUnit TransferQueue"""),
            Map.entry("java.util.concurrent.atomic", """
                    AtomicBoolean AtomicInteger AtomicIntegerArray AtomicLong AtomicLongArray AtomicMarkableReference
                    AtomicReference AtomicReferenceArray AtomicStampedReference DoubleAccumulator DoubleAdder
                    LongAccumulator LongAdder"""),
            Map.entry("java.util.concurrent.locks", """
                    AbstractQueuedLongSynchronizer AbstractQueuedSynchronizer Condition Lock LockSupport ReadWriteLock
                    ReentrantLock ReentrantReadWriteLock StampedLock"""),
            Map.entry("java.io", """
                    BufferedInputStream BufferedOutputStream BufferedReader BufferedWriter ByteArrayInputStream
                    ByteArrayOutputStream CharArrayReader CharArrayWriter Closeable Console DataInput DataInputStream
                    DataOutput DataOutputStream File FileFilter FileInputStream FileOutputStream FileReader FileWriter
                    FilenameFilter FilterInputStream FilterOutputStream FilterReader FilterWriter Flushable InputStream
                    InputStreamReader LineNumberReader ObjectInput
                    ObjectInputStream ObjectOutput ObjectOutputStream OutputStream OutputStreamWriter PipedInputStream PipedOutputStream
                    PipedReader PipedWriter PrintStream PrintWriter PushbackInputStream PushbackReader RandomAccessFile
                    Reader SequenceInputStream Serializable StringReader StringWriter Writer"""),
            Map.entry("java.math", "BigDecimal BigInteger MathContext RoundingMode"),
            Map.entry("java.nio.file", "FileVisitor Files Path Paths PathMatcher SimpleFileVisitor"),
            Map.entry("java.awt", "*"),
            Map.entry("java.awt.event", "*"),
            Map.entry("java.awt.geom", "*"),
            Map.entry("java.awt.image", "*"),
            Map.entry("java.net", "*"),
            Map.entry("java.net.http", "*"),
            Map.entry("java.nio", "*"),
            Map.entry("java.nio.channels", "*"),
            Map.entry("java.nio.charset", "*"),
            Map.entry("java.nio.file.attribute", "*"),
            Map.entry("java.security", "*"),
            Map.entry("java.sql", "*"),
            Map.entry("java.time.chrono", "*"),
            Map.entry("java.time.format", "*"),
            Map.entry("java.time.temporal", "*"),
            Map.entry("java.util.jar", "*"),
            Map.entry("java.util.logging", "*"),
            Map.entry("java.util.zip", "*"),
            Map.entry("javax.crypto", "*"),
            Map.entry("javax.net.ssl", "*"),
            Map.entry("javax.sql", "*"),
            Map.entry("javax.swing", "*"),
            Map.entry("javax.swing.border", "*"),
            Map.entry("javax.swing.event", "*"),
            Map.entry("javax.swing.table", "*"),
            Map.entry("javax.swing.text", "*"),
            Map.entry("javax.swing.tree", "*"),
            Map.entry("org.w3c.dom", "*"),
            Map.entry("org.xml.sax", "*"),
            Map.entry("org.xml.sax.helpers", "*"),
            Map.entry("java.text", """
                    BreakIterator ChoiceFormat CollationKey Collator DateFormat DecimalFormat Format MessageFormat
                    NumberFormat SimpleDateFormat"""),
            Map.entry("java.time", """
                    Clock Duration Instant InstantSource LocalDate LocalDateTime LocalTime OffsetDateTime Period Year
                    YearMonth ZoneId ZoneOffset ZonedDateTime"""));

    /** Methods of a class object that tell nothing of its members, and of its name only the text (limitations.md). */
    private static final Set<String> METHODS_OF_CLASS = Set.of(
            "asSubclass",
            "cast",
            "componentType",
            "desiredAssertionStatus",
            "equals",
            // The name is in a string, which DynamicAccess checks.
            "forName",
            "getCanonicalName",
            "getClassLoader",
            "getComponentType",
            "getConstructor",
            "getDeclaredConstructor",
            "getEnumConstants",
            "getAnnotation",
            "getAnnotations",
            "getDeclaringClass",
            "getEnclosingClass",
            "getGenericInterfaces",
            "getGenericSuperclass",
            "getInterfaces",
            "getModifiers",
            "getModule",
            "getName",
            "getPackage",
            "getPackageName",
            "getResource",
            "getResourceAsStream",
            "getSimpleName",
            "getSuperclass",
            "getTypeParameters",
            "getTypeName",
            "hashCode",
            "isAnnotation",
            "isAnnotationPresent",
            "isAnonymousClass",
            "isArray",
            "isAssignableFrom",
            "isEnum",
            "isInstance",
            "isInterface",
            "isLocalClass",
            "isMemberClass",
            "isPrimitive",
            "isRecord",
            "toString");

    private static final Set<String> NAMES = TYPES.entrySet().stream()
            .flatMap(entry -> Arrays.stream(entry.getValue().split("\\s+")).map(name -> entry.getKey() + "." + name))
            .collect(Collectors.toCollection(HashSet::new));

    private HarmlessPlatform() {}

    /** Whether code of the type, or a type that extends it, is known to read no names. */
    static boolean isHarmless(Compilation compilation, TypeElement type) {
        if (!Libraries.isOfThePlatform(compilation, type)) {
            return false;
        }
        Element outermost = type;
        while (outermost.getEnclosingElement() instanceof TypeElement outer) {
            outermost = outer;
        }
        return NAMES.contains(Support.packageOf(type) + ".*")
                || NAMES.contains(outermost.toString())
                || isThrowable(compilation, type);
    }

    /** Whether the type is one of the JDK that is not known to be harmless. */
    static boolean mayReadNames(Compilation compilation, TypeElement type) {
        return Libraries.isOfThePlatform(compilation, type) && !isHarmless(compilation, type);
    }

    /** An exception keeps its message and cause. */
    private static boolean isThrowable(Compilation compilation, TypeElement type) {
        TypeElement throwable = compilation.elements.getTypeElement("java.lang.Throwable");
        return compilation.types.isSubtype(
                compilation.types.erasure(type.asType()), compilation.types.erasure(throwable.asType()));
    }

    /** Whether a method or constructor of the JDK is known to read no names of what it gets. */
    static boolean isHarmlessCall(Compilation compilation, Element called) {
        if (!(called.getEnclosingElement() instanceof TypeElement owner)) {
            return false;
        }
        String name = called.getSimpleName().toString();
        if (owner.getQualifiedName().contentEquals("java.lang.Class")) {
            return METHODS_OF_CLASS.contains(name);
        }
        // Finds a constant by its name.
        boolean findsAConstant = owner.getQualifiedName().contentEquals("java.lang.Enum")
                && called.getKind() == ElementKind.METHOD
                && name.equals("valueOf");
        return isHarmless(compilation, owner) && !findsAConstant;
    }
}
