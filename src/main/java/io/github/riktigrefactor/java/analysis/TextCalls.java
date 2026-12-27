package io.github.riktigrefactor.java.analysis;

import java.util.Map;
import java.util.Set;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;

/**
 * The calls of the JDK that only show a text to people, compare it, or keep it for code of the workspace. Any other call
 * may take the name of a class in a text and look the class up, at once or later, as System.setProperty does. A call is
 * added here only after its documentation was read.
 */
final class TextCalls {
    private static final String NEW = "<init>";

    private static final Set<String> KEEPING = Set.of(
            NEW,
            "add",
            "addAll",
            "addFirst",
            "addLast",
            "asList",
            "contains",
            "containsAll",
            "containsKey",
            "containsValue",
            "copyOf",
            "empty",
            "entry",
            "equals",
            "fill",
            "get",
            "getOrDefault",
            "indexOf",
            "lastIndexOf",
            "offer",
            "of",
            "ofEntries",
            "ofNullable",
            "orElse",
            "push",
            "put",
            "putIfAbsent",
            "remove",
            "removeAll",
            "replace",
            "retainAll",
            "set",
            "singleton",
            "singletonList",
            "singletonMap");

    private static final Set<String> BUILDING = Set.of(
            NEW, "append", "compareTo", "contentEquals", "equals", "indexOf", "insert", "lastIndexOf", "replace");

    private static final Set<String> PRINTING = Set.of("append", "format", "print", "printf", "println", "write");

    private static final Map<String, Set<String>> CALLS = Map.ofEntries(
            Map.entry(
                    "java.lang.String",
                    Set.of(
                            NEW,
                            "compareTo",
                            "compareToIgnoreCase",
                            "concat",
                            "contains",
                            "contentEquals",
                            "copyValueOf",
                            "endsWith",
                            "equals",
                            "equalsIgnoreCase",
                            "format",
                            "formatted",
                            "indexOf",
                            "join",
                            "lastIndexOf",
                            "matches",
                            "replace",
                            "replaceAll",
                            "replaceFirst",
                            "split",
                            "startsWith",
                            "valueOf")),
            Map.entry("java.lang.StringBuilder", BUILDING),
            Map.entry("java.lang.StringBuffer", BUILDING),
            Map.entry("java.lang.AbstractStringBuilder", BUILDING),
            Map.entry("java.lang.Object", Set.of("equals")),
            Map.entry("java.lang.Comparable", Set.of("compareTo")),
            Map.entry("java.lang.System", Set.of("getLogger")),
            Map.entry("java.lang.System.Logger", Set.of("log")),
            Map.entry("java.lang.Thread", Set.of(NEW, "setName")),
            Map.entry("java.io.PrintStream", PRINTING),
            Map.entry("java.io.PrintWriter", PRINTING),
            Map.entry("java.io.Writer", PRINTING),
            Map.entry("java.io.StringWriter", PRINTING),
            Map.entry("java.io.Console", Set.of("format", "printf")),
            Map.entry("java.text.MessageFormat", Set.of(NEW, "format")),
            Map.entry("java.util.Formatter", Set.of("format")),
            Map.entry("java.util.StringJoiner", Set.of(NEW, "add", "setEmptyValue")),
            Map.entry(
                    "java.util.Objects",
                    Set.of("equals", "hash", "hashCode", "requireNonNull", "requireNonNullElse", "toString")),
            Map.entry(
                    "java.util.logging.Logger",
                    Set.of(
                            "config",
                            "entering",
                            "exiting",
                            "fine",
                            "finer",
                            "finest",
                            "getLogger",
                            "info",
                            "log",
                            "logp",
                            "severe",
                            "throwing",
                            "warning")));

    /** Their methods in {@link #KEEPING}; Properties and Provider are not among them, because the JDK reads those. */
    private static final Set<String> COLLECTIONS = Set.of(
            "java.util.ArrayDeque",
            "java.util.ArrayList",
            "java.util.Arrays",
            "java.util.Collection",
            "java.util.Collections",
            "java.util.Deque",
            "java.util.HashMap",
            "java.util.HashSet",
            "java.util.LinkedHashMap",
            "java.util.LinkedHashSet",
            "java.util.LinkedList",
            "java.util.List",
            "java.util.Map",
            "java.util.Optional",
            "java.util.Queue",
            "java.util.SequencedCollection",
            "java.util.Set",
            "java.util.TreeMap",
            "java.util.TreeSet",
            "java.util.concurrent.ConcurrentHashMap",
            "java.util.stream.Stream");

    private TextCalls() {}

    /** Whether it is a method or constructor of the JDK that may look up a class or member that a text names. */
    static boolean mayLookUpWhatItGets(Compilation compilation, Element called) {
        if (!(called.getEnclosingElement() instanceof TypeElement owner)) {
            return false;
        }
        TypeElement declaring = owner;
        // The arguments of an anonymous class go to the constructor of its superclass.
        if (called.getKind() == ElementKind.CONSTRUCTOR
                && owner.getSimpleName().isEmpty()
                && owner.getSuperclass() instanceof DeclaredType superclass) {
            declaring = (TypeElement) superclass.asElement();
        }
        if (!Libraries.isOfThePlatform(compilation, declaring)) {
            return false;
        }
        String type = declaring.getQualifiedName().toString();
        String name = called.getSimpleName().toString();
        boolean isTheMessageOfAnException =
                called.getKind() == ElementKind.CONSTRUCTOR && HarmlessPlatform.isThrowable(compilation, declaring);
        return !isTheMessageOfAnException
                && !CALLS.getOrDefault(type, Set.of()).contains(name)
                && !(COLLECTIONS.contains(type) && KEEPING.contains(name));
    }
}
