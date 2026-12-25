package io.github.riktigrefactor.java;

import io.github.riktigrefactor.java.analysis.DeclaredNames;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.analysis.UncompiledCode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Files of the workspace that are not Java and can name its declarations: providers in META-INF/services,
 * configuration, build files, and the sources of other languages for the virtual machine. The tool does not change
 * them, so what they name must stay. The same holds for Java code that the build compiles apart or not at all.
 */
final class OtherFiles {
    /** Files that hold the names of types, and with them those of members, such as an init-method of Spring. */
    private static final Set<String> CONFIGURATION = Set.of(
            "properties",
            "xml",
            "yml",
            "yaml",
            "json",
            "conf",
            "cfg",
            "ini",
            "toml",
            "fxml",
            "jsp",
            "jspx",
            "tag",
            "gradle",
            "kts",
            "sbt",
            "bnd",
            "pro");
    /** Files that hold only the names of types. */
    private static final Set<String> COMMANDS = Set.of("sh", "bat", "cmd", "mf");

    /** Java code is among them where the build does not compile it with what it could name. */
    private static final Set<String> OTHER_LANGUAGES = Set.of("kt", "groovy", "scala", "clj", "java");

    private static final String SERVICES = "META-INF/services/";

    private OtherFiles() {}

    /** Whether a file of this path is one of them. */
    static boolean canNameDeclarations(String path) {
        return ("/" + path).contains("/META-INF/")
                || CONFIGURATION.contains(extensionOf(path))
                || COMMANDS.contains(extensionOf(path))
                || OTHER_LANGUAGES.contains(extensionOf(path));
    }

    /** Whether the tool reads a file of this path: a .java file, or one that can name declarations. */
    static boolean isReadForARefactoring(String path) {
        return path.endsWith(".java") || canNameDeclarations(path);
    }

    /**
     * The outcome, or a refusal of it (warnings, if allowed) for what other files name and the edits take away, and for
     * what else Java code that the build does not compile could notice of them.
     *
     * @param uncompiled the texts of the .java files that the build does not compile at all
     */
    static Outcome check(
            Workspace workspace,
            Map<String, String> program,
            Map<String, String> uncompiled,
            Outcome outcome,
            Refactoring refactoring,
            boolean allowDynamicAccess) {
        if (!(outcome instanceof Outcome.Success success)) {
            return outcome;
        }
        Map<String, String> before = new HashMap<>(workspace.sources());
        before.keySet().retainAll(TextEdit.byFile(success.edits()).keySet());
        DeclaredNames declaredBefore = DeclaredNames.of(before);
        DeclaredNames declaredAfter = DeclaredNames.of(TextEdit.apply(before, success.edits()));
        DeclaredNames lost = declaredBefore.without(declaredAfter);
        List<DeclaredNames> changed = List.of(lost, declaredAfter.without(declaredBefore));
        Outcome otherVersion = OtherVersions.refusal(workspace, program, changed);
        if (otherVersion != null) {
            return otherVersion;
        }
        Outcome provider = refusalOfProvider(workspace, program, changed);
        if (provider != null) {
            return provider;
        }
        List<Warning> warnings = new ArrayList<>(success.warnings());
        for (String file : workspace.otherFiles()) {
            String text = workspace.textOf(file);
            Mention mention = mentionIn(file, text, uncompiled.containsKey(file) ? lost.withoutMembers() : lost);
            if (mention == null) {
                continue;
            }
            String message = "This file names '" + mention.name() + "', which the change would take away; ";
            if (!allowDynamicAccess) {
                return Outcome.refuse(
                        RefusalCodes.DYNAMIC_ACCESS,
                        message
                                + (file.endsWith(".java")
                                        ? "the build does not compile it with the code that changes."
                                        : "the tool does not change files that are not Java."),
                        file,
                        mention.start(),
                        mention.end(),
                        suggestion(refactoring));
            }
            warnings.add(new Warning(
                    WarningCodes.DYNAMIC_ACCESS, message + "it is not updated.", file, mention.start(), mention.end()));
        }
        UncompiledCode.Problem problem = UncompiledCode.problem(program, success.edits(), changed, uncompiled);
        if (problem != null) {
            String message = problem.message() + "; the build does not compile the file. ";
            if (!allowDynamicAccess) {
                return Outcome.refuse(
                        RefusalCodes.DYNAMIC_ACCESS,
                        message.strip(),
                        problem.file(),
                        problem.start(),
                        problem.end(),
                        suggestion(refactoring));
            }
            warnings.add(new Warning(
                    WarningCodes.DYNAMIC_ACCESS,
                    message + "It is not updated, and there can be more such places.",
                    problem.file(),
                    problem.start(),
                    problem.end()));
        }
        return new Outcome.Success(success.edits(), warnings);
    }

    /**
     * ServiceLoader calls a public static method {@code provider()} of a class that a module provides. A program of
     * several modules has no module declarations, so the refactoring did not see that.
     */
    private static Outcome refusalOfProvider(
            Workspace workspace, Map<String, String> program, List<DeclaredNames> changed) {
        for (var source : workspace.sources().entrySet()) {
            if (!source.getKey().endsWith("module-info.java") || program.containsKey(source.getKey())) {
                continue;
            }
            for (DeclaredNames names : changed) {
                for (DeclaredNames.Member member : names.members()) {
                    boolean isProvider = "provider".equals(member.name()) && "() static".equals(member.shape());
                    if (isProvider
                            && Pattern.compile("\\bwith\\b[^;]*\\b"
                                            + Pattern.quote(member.owner().simpleName()) + "\\b")
                                    .matcher(source.getValue())
                                    .find()) {
                        return Outcome.refuse(
                                RefusalCodes.NAME_USED_BY_RUNTIME,
                                "ServiceLoader calls a method named 'provider' of a class that the module provides.",
                                source.getKey(),
                                0,
                                0);
                    }
                }
            }
        }
        return null;
    }

    private static String suggestion(Refactoring refactoring) {
        return refactoring == Refactoring.RENAME
                ? "Pass allowDynamicAccess (--allow-dynamic-access) to rename anyway, and change the file too."
                : null;
    }

    private record Mention(String name, int start, int end) {}

    private static Mention mentionIn(String file, String text, DeclaredNames lost) {
        boolean isOtherLanguage = OTHER_LANGUAGES.contains(extensionOf(file));
        int services = ("/" + file).lastIndexOf("/" + SERVICES);
        String service = services < 0 ? "" : file.substring(services + SERVICES.length());
        for (DeclaredNames.Type type : lost.types()) {
            for (String name : type.names()) {
                if (service.equals(name) || service.startsWith(name + "$")) {
                    return new Mention(name, 0, 0);
                }
            }
            Mention mention = mentionOf(type, text, isOtherLanguage);
            if (mention != null) {
                return mention;
            }
        }
        if (services >= 0 || COMMANDS.contains(extensionOf(file))) {
            return null;
        }
        for (DeclaredNames.Member member : lost.members()) {
            if (!(isOtherLanguage && member.isPrivate()) && mentionOf(member.owner(), text, isOtherLanguage) != null) {
                // The name of an XML element is not that of a member.
                Mention mention = find("(?<![\\w$])(?<!</?)", member.name(), text);
                if (mention != null) {
                    return mention;
                }
            }
        }
        return null;
    }

    /** Code can use a type by its simple name, and other files name it in full. */
    private static Mention mentionOf(DeclaredNames.Type type, String text, boolean isOtherLanguage) {
        if (isOtherLanguage) {
            return find("(?<![\\w$])", type.simpleName(), text);
        }
        for (String name : type.names()) {
            Mention mention = find("(?<![\\w$.])", name, text);
            if (mention != null) {
                return mention;
            }
        }
        return null;
    }

    private static Mention find(String notAfter, String name, String text) {
        if (!text.contains(name)) {
            return null;
        }
        Matcher matcher =
                Pattern.compile(notAfter + Pattern.quote(name) + "(?!\\w)").matcher(text);
        return matcher.find() ? new Mention(name, matcher.start(), matcher.end()) : null;
    }

    private static String extensionOf(String path) {
        return path.substring(path.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }
}
