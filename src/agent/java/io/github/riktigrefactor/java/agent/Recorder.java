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
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Writes one file for each compilation: its time, the Java that ran it, its directory, its arguments, the locations
 * that were set apart from them, and its source files. It also lists the files that Maven looks up.
 */
public final class Recorder {
    /** The name of a complete recording ends in this. */
    public static final String EXTENSION = ".compilation";

    public static final String FAILURE_EXTENSION = ".failure";

    /** The name of a list of files that a build tool looked up ends in this. */
    public static final String LOOKUPS_EXTENSION = ".lookups";

    /** What a line of such a list starts with, before a path or whatever else says what was looked up. */
    public static final String READ = "read ";

    /** Says that the build asked which versions there are, so that the next one can use another. */
    public static final String ASKED_FOR_VERSIONS = "versions ";

    /** Starts a line that only says that the build tool is one whose lookups are known. */
    public static final String TELLS = "tells ";

    static volatile File directory;

    private static final Set<String> LOOKUPS = new HashSet<>();
    private static File lookups;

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

    /** Maven looked up an artifact, such as a library, a plugin or a parent POM, or metadata that lists versions. */
    public static void repositoryEvent(Object event) {
        try {
            String type = String.valueOf(publicMethod(event, "getType").invoke(event));
            File file = (File) publicMethod(event, "getFile").invoke(event);
            if (file == null) {
                return;
            }
            if ("ARTIFACT_RESOLVED".equals(type)) {
                addLookup(READ + file.getAbsolutePath());
                addFilesOfMaven();
            } else if ("METADATA_RESOLVED".equals(type)) {
                addLookup(ASKED_FOR_VERSIONS + file.getAbsolutePath());
            }
        } catch (Exception | LinkageError e) {
            failed(e);
        }
    }

    private static Method publicMethod(Object target, String name) throws NoSuchMethodException {
        return target.getClass().getMethod(name);
    }

    /** What the installation of Maven itself is set up with. */
    private static void addFilesOfMaven() throws IOException {
        String home = System.getProperty("maven.home");
        if (home == null) {
            return;
        }
        for (String place : new String[] {"conf/settings.xml", "conf/toolchains.xml", "conf/extensions.xml"}) {
            addLookup(READ + new File(home, place).getAbsolutePath());
        }
        File[] extensions = new File(home, "lib/ext").listFiles();
        for (File extension : extensions == null ? new File[0] : extensions) {
            if (extension.isFile()) {
                addLookup(READ + extension.getAbsolutePath());
            }
        }
    }

    private static void addLookup(String line) throws IOException {
        synchronized (LOOKUPS) {
            if (!LOOKUPS.add(line)) {
                return;
            }
            if (lookups == null) {
                lookups = new File(directory, UUID.randomUUID() + LOOKUPS_EXTENSION);
            }
            Files.write(
                    lookups.toPath(),
                    (line + "\n").getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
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
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(unfinished)))) {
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
        Files.move(unfinished.toPath(), new File(name.substring(0, name.lastIndexOf('.')) + EXTENSION).toPath());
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
