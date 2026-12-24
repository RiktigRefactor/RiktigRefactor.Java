package io.github.riktigrefactor.java.agent;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URI;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Writes one file for each compilation: its time, the Java that ran it, its directory, its arguments, the locations
 * that were set apart from them, and its source files.
 */
public final class Recorder {
    /** The name of a complete recording ends in this. */
    public static final String EXTENSION = ".compilation";

    public static final String FAILURE_EXTENSION = ".failure";

    static volatile File directory;

    private Recorder() {}

    /** A compiler gets a task from another program. */
    public static void task(Object fileManager, Object options, Object units) {
        try {
            if (units == null) {
                return;
            }
            List<String> files = new ArrayList<>();
            for (Object unit : (Iterable<?>) units) {
                URI place = (URI) call(unit, "javax.tools.FileObject", "toUri");
                files.add(
                        "file".equals(place.getScheme())
                                ? new File(place).getPath()
                                : (String) call(unit, "javax.tools.FileObject", "getName"));
            }
            List<String> arguments = new ArrayList<>();
            if (options != null) {
                for (Object option : (Iterable<?>) options) {
                    arguments.add((String) option);
                }
            }
            write(arguments, locations(fileManager), files);
        } catch (Exception | LinkageError e) {
            failed(e);
        }
    }

    /**
     * Calls a method of the compiler's interface. These classes are seen by every class loader, but see none of its
     * types: a build can bring a compiler of its own, with its own copy of them.
     */
    private static Object call(Object target, String interfaceName, String method, Object... arguments)
            throws ReflectiveOperationException {
        Class<?> type = interfaceNamed(interfaceName, target.getClass());
        if (type == null) {
            throw new NoSuchMethodException(target.getClass() + " is no " + interfaceName);
        }
        for (Method candidate : type.getMethods()) {
            if (candidate.getName().equals(method) && candidate.getParameterTypes().length == arguments.length) {
                return candidate.invoke(target, arguments);
            }
        }
        throw new NoSuchMethodException(interfaceName + "." + method);
    }

    private static Class<?> interfaceNamed(String name, Class<?> type) {
        if (type == null || type.getName().equals(name)) {
            return type;
        }
        for (Class<?> implemented : type.getInterfaces()) {
            Class<?> found = interfaceNamed(name, implemented);
            if (found != null) {
                return found;
            }
        }
        return interfaceNamed(name, type.getSuperclass());
    }

    private static List<List<String>> locations(Object fileManager) throws ReflectiveOperationException {
        List<List<String>> locations = new ArrayList<>();
        String standard = "javax.tools.StandardJavaFileManager";
        if (fileManager == null || interfaceNamed(standard, fileManager.getClass()) == null) {
            return locations;
        }
        Class<?> places = Class.forName(
                "javax.tools.StandardLocation",
                true,
                interfaceNamed(standard, fileManager.getClass()).getClassLoader());
        for (Object location : places.getEnumConstants()) {
            Iterable<?> files;
            try {
                files = (Iterable<?>) call(fileManager, standard, "getLocation", location);
            } catch (InvocationTargetException e) {
                // A location that is made of modules, such as the system's, has no list of paths.
                continue;
            }
            if (files == null) {
                continue;
            }
            List<String> paths = new ArrayList<>();
            paths.add(((Enum<?>) location).name());
            for (Object file : files) {
                paths.add(((File) file).getPath());
            }
            if (paths.size() > 1) {
                locations.add(paths);
            }
        }
        return locations;
    }

    /** The compiler is run as a command. */
    public static void commandLine(Object arguments) {
        try {
            List<String> options = new ArrayList<>();
            List<String> files = new ArrayList<>();
            for (String argument : ArgumentFiles.expand((String[]) arguments)) {
                (argument.endsWith(".java") ? files : options).add(argument);
            }
            if (!files.isEmpty()) {
                write(options, new ArrayList<List<String>>(), files);
            }
        } catch (Exception | LinkageError e) {
            failed(e);
        }
    }

    static void failed(Throwable failure) {
        try {
            File file = new File(directory, UUID.randomUUID() + FAILURE_EXTENSION);
            Files.write(file.toPath(), String.valueOf(failure).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            System.err.println("riktig-java could not record a compilation: " + failure);
        }
    }

    private static void write(List<String> arguments, List<List<String>> locations, List<String> files)
            throws IOException {
        File unfinished = new File(directory, UUID.randomUUID() + ".unfinished");
        try (DataOutputStream out =
                new DataOutputStream(new BufferedOutputStream(new FileOutputStream(unfinished)))) {
            out.writeLong(System.currentTimeMillis());
            write(out, System.getProperty("java.home"));
            write(out, System.getProperty("java.specification.version"));
            write(out, System.getProperty("user.dir"));
            write(out, Charset.defaultCharset().name());
            write(out, arguments);
            out.writeInt(locations.size());
            for (List<String> location : locations) {
                write(out, location);
            }
            write(out, files);
        }
        String name = unfinished.getPath();
        Files.move(
                unfinished.toPath(), new File(name.substring(0, name.lastIndexOf('.')) + EXTENSION).toPath());
    }

    private static void write(DataOutputStream out, List<String> texts) throws IOException {
        out.writeInt(texts.size());
        for (String text : texts) {
            write(out, text);
        }
    }

    /** Not writeUTF, which can't write a class path longer than 65535 bytes. */
    private static void write(DataOutputStream out, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);
        out.write(bytes);
    }
}
