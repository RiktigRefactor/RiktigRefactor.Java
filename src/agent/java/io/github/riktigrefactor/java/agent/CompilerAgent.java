package io.github.riktigrefactor.java.agent;

import java.io.File;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;

/**
 * A Java agent that every virtual machine of a project's build is started with. It makes the JDK's compiler tell the
 * {@link Recorder} what it is asked to compile, and Maven tell it which files it looks up, and changes nothing else.
 *
 * <p>These classes run in the build's own Java, so they are compiled for Java 8 and use nothing but the JDK.
 */
public final class CompilerAgent {
    private CompilerAgent() {}

    /** @param directory where the recordings go */
    public static void premain(String directory, Instrumentation instrumentation) {
        Recorder.directory = new File(directory);
        instrumentation.addTransformer(new Transformer());
    }

    private static final class Transformer implements ClassFileTransformer {
        @Override
        public byte[] transform(
                ClassLoader loader,
                String className,
                Class<?> redefined,
                ProtectionDomain protectionDomain,
                byte[] classFile) {
            MethodHook hook = null;
            if ("com/sun/tools/javac/api/JavacTool".equals(className)) {
                hook = MethodHook.ON_TASK;
            } else if ("com/sun/tools/javac/main/Main".equals(className)) {
                hook = MethodHook.ON_COMMAND_LINE;
            } else if ("org/eclipse/aether/internal/impl/DefaultRepositoryEventDispatcher".equals(className)) {
                hook = MethodHook.ON_REPOSITORY_EVENT;
            }
            if (hook == null) {
                return null;
            }
            try {
                return hook.addTo(classFile);
            } catch (Exception | LinkageError e) {
                // The build goes on, and the tool sees that this compiler could not be watched.
                Recorder.failed(e);
                return null;
            }
        }
    }
}
