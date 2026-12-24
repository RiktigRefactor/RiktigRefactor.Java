package io.github.riktigrefactor.java.analysis;

import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.TypeVariable;
import javax.lang.model.type.WildcardType;

/**
 * Java files of a workspace that its build does not compile, such as those of a module that only a Maven profile has.
 * How they are compiled is not known, so they are compiled with the program as far as that goes: a name that means
 * something is compared before and after the change, and one that means nothing counts as a use of what changes when its
 * file could have an object of the class that changes.
 */
public final class UncompiledCode {
    /** Where a file could notice the change, and how. */
    public record Problem(String file, int start, int end, String message) {}

    private record Source(
            String name, String text, List<Token> tokens, String root, String packageName, Set<String> types) {
        boolean isUnderstood() {
            return types != null;
        }

        boolean spellsOneOf(Set<String> names) {
            return firstOf(names) != null;
        }

        Token firstOf(Set<String> names) {
            return tokens.stream()
                    .filter(token -> token.kind() == Token.Kind.IDENTIFIER && names.contains(token.text()))
                    .findFirst()
                    .orElse(null);
        }
    }

    private final Program program;
    private final List<TextEdit> edits;
    /** Every name that the change takes away, adds, or gives another meaning. */
    private final Set<String> names = new LinkedHashSet<>();
    /** The types that have the changed members, and the changed types themselves, by their full names. */
    private final Set<String> owners = new LinkedHashSet<>();
    /** The simple names of the classes whose constructors change. */
    private final Set<String> constructed = new LinkedHashSet<>();

    private final Map<String, Source> sources = new TreeMap<>();
    private Set<String> waysToTheOwners;

    private UncompiledCode(Program program, List<TextEdit> edits, Collection<DeclaredNames> changed) {
        this.program = program;
        this.edits = edits;
        for (DeclaredNames declared : changed) {
            for (DeclaredNames.Type type : declared.types()) {
                names.add(type.simpleName());
                owners.add(type.qualifiedName());
            }
            for (DeclaredNames.Member member : declared.members()) {
                if (member.isPrivate()) {
                    continue;
                }
                owners.add(member.owner().qualifiedName());
                if ("<init>".equals(member.name())) {
                    constructed.add(member.owner().simpleName());
                } else {
                    names.add(member.name());
                }
            }
        }
    }

    /**
     * What a file could notice of the change, or null.
     *
     * @param changed what the change takes away, and what it adds
     * @param uncompiled the texts of the files, by name
     */
    public static Problem problem(
            Map<String, String> program,
            List<TextEdit> edits,
            Collection<DeclaredNames> changed,
            Map<String, String> uncompiled) {
        UncompiledCode code = new UncompiledCode(Program.of(program), edits, changed);
        return code.owners.isEmpty() ? null : code.problem(uncompiled);
    }

    private Problem problem(Map<String, String> texts) {
        Set<String> candidates = new LinkedHashSet<>();
        Map<String, List<Token>> tokens = new HashMap<>();
        texts.forEach((name, text) -> {
            if (name.endsWith("module-info.java")) {
                return;
            }
            tokens.put(name, Lexer.tokenize(text));
            boolean spellsAName = tokens.get(name).stream()
                    .anyMatch(token -> token.kind() == Token.Kind.IDENTIFIER
                                    && (names.contains(token.text()) || constructed.contains(token.text()))
                            || token.kind() == Token.Kind.LITERAL
                                    && names.stream().anyMatch(token.text()::contains));
            if (spellsAName || hasATypeWithSeveralSupertypes(tokens.get(name), null)) {
                candidates.add(name);
            }
        });
        if (candidates.isEmpty()) {
            return null;
        }
        Map<String, String> parsed = new LinkedHashMap<>(texts);
        parsed.keySet().retainAll(tokens.keySet());
        Map<String, CompilationUnitTree> units = Compilation.parseThoseWithoutErrors(parsed);
        tokens.forEach((name, found) -> sources.put(name, source(name, texts.get(name), found, units.get(name))));

        Set<String> apart = new HashSet<>();
        List<Set<String>> groups = groups(apart);
        for (Set<String> group : groups) {
            List<String> checked = group.stream().filter(candidates::contains).toList();
            if (checked.isEmpty()) {
                continue;
            }
            Problem problem;
            try {
                problem = problemIn(group, checked);
            } catch (IllegalStateException | AssertionError | NullPointerException compilerFailed) {
                // The compiler is not made to go on after every error.
                apart.addAll(checked);
                continue;
            }
            if (problem != null) {
                return problem;
            }
        }
        for (String file : candidates) {
            Problem problem = apart.contains(file) ? problemInText(sources.get(file)) : null;
            if (problem != null) {
                return problem;
            }
        }
        return null;
    }

    // Which files can be compiled together

    /** @param unit null when the file has syntax errors */
    private static Source source(String name, String text, List<Token> tokens, CompilationUnitTree unit) {
        int end = name.lastIndexOf('/');
        String directory = end < 0 ? "" : name.substring(0, end);
        if (unit == null) {
            return new Source(name, text, tokens, directory, null, null);
        }
        String packageName =
                unit.getPackageName() == null ? "" : unit.getPackageName().toString();
        String packageDirectory = packageName.replace('.', '/');
        String root = directory;
        if (!packageName.isEmpty() && ("/" + directory).endsWith("/" + packageDirectory)) {
            root = directory.substring(0, directory.length() - packageDirectory.length());
        }
        Set<String> types = new LinkedHashSet<>();
        for (Tree declaration : unit.getTypeDecls()) {
            if (declaration instanceof ClassTree type) {
                types.add((packageName.isEmpty() ? "" : packageName + ".") + type.getSimpleName());
            }
        }
        return new Source(name, text, tokens, root, packageName, types);
    }

    /**
     * The files in groups that declare each class once. Files of one source directory stay together.
     *
     * @param apart gets the files that can't be compiled, or that name a class that there are several of
     */
    private List<Set<String>> groups(Set<String> apart) {
        Set<String> typesOfTheProgram = new HashSet<>();
        for (CompilationUnitTree unit : program.compilation().unitsByFile.values()) {
            String prefix = unit.getPackageName() == null ? "" : unit.getPackageName() + ".";
            for (Tree declaration : unit.getTypeDecls()) {
                if (declaration instanceof ClassTree type) {
                    typesOfTheProgram.add(prefix + type.getSimpleName());
                }
            }
        }
        Map<String, List<Source>> byRoot = new LinkedHashMap<>();
        Map<String, Set<String>> rootsOfType = new HashMap<>();
        for (Source source : sources.values()) {
            if (source.isUnderstood()) {
                byRoot.computeIfAbsent(source.root(), root -> new ArrayList<>()).add(source);
                source.types()
                        .forEach(type -> rootsOfType
                                .computeIfAbsent(type, name -> new LinkedHashSet<>())
                                .add(source.root()));
            } else {
                apart.add(source.name());
            }
        }
        List<Set<String>> groups = new ArrayList<>();
        List<Set<String>> typesOfGroups = new ArrayList<>();
        for (List<Source> files : byRoot.values()) {
            Set<String> types = new HashSet<>();
            boolean isRepeated = false;
            for (Source source : files) {
                for (String type : source.types()) {
                    isRepeated |= typesOfTheProgram.contains(type) || !types.add(type);
                }
            }
            if (isRepeated) {
                files.forEach(source -> apart.add(source.name()));
                continue;
            }
            int group = 0;
            while (group < groups.size() && typesOfGroups.get(group).stream().anyMatch(types::contains)) {
                group++;
            }
            if (group == groups.size()) {
                groups.add(new LinkedHashSet<>());
                typesOfGroups.add(new HashSet<>());
            }
            typesOfGroups.get(group).addAll(types);
            for (Source source : files) {
                groups.get(group).add(source.name());
            }
        }
        rootsOfType.forEach((type, roots) -> {
            if (roots.size() > 1 || typesOfTheProgram.contains(type)) {
                Set<String> simpleName = Set.of(type.substring(type.lastIndexOf('.') + 1));
                for (Source source : sources.values()) {
                    if (source.isUnderstood() && !roots.contains(source.root()) && source.spellsOneOf(simpleName)) {
                        apart.add(source.name());
                    }
                }
            }
        });
        return groups;
    }

    // Files that can be compiled

    private Problem problemIn(Set<String> group, List<String> checked) {
        Map<String, String> before = new LinkedHashMap<>(program);
        Map<String, String> after = new LinkedHashMap<>(TextEdit.apply(program, edits));
        for (String file : group) {
            before.put(file, sources.get(file).text());
            after.put(file, sources.get(file).text());
        }
        CompilerSettings settings = new CompilerSettings(
                Compilation.withAllErrors(program.settings().options()),
                program.settings().fileOf());
        Compilation original = Program.of(before, settings).compilation();
        Compilation edited = Program.of(after, settings).compilation();
        Set<String> files = new LinkedHashSet<>(checked);
        Bindings bindings = Bindings.of(original, Map.of());
        Bindings editedBindings = Bindings.of(edited, TextEdit.byFile(edits));
        Map<String, Bindings.Binding> bound = bindings.record(false, files);
        Map<String, Bindings.Binding> boundAfter = editedBindings.record(false, files);
        Set<String> places = new LinkedHashSet<>(bound.keySet());
        places.addAll(boundAfter.keySet());
        for (String place : places) {
            Bindings.Binding one = bound.get(place);
            Bindings.Binding other = boundAfter.get(place);
            if (one == null || other == null || !one.binding().equals(other.binding())) {
                Bindings.Binding known = one == null ? other : one;
                return new Problem(
                        known.file(),
                        (int) known.start(),
                        (int) known.end(),
                        "This file uses '"
                                + shortened(sources.get(known.file()).text().substring((int) known.start(), (int)
                                        known.end()))
                                + "', which would mean something else after the change");
            }
        }
        List<String> errorsBefore = original.errors.stream()
                .map(error -> original.fileOf(error) + error.getMessage(null))
                .toList();
        for (var error : edited.errors) {
            String file = edited.fileOf(error);
            if (files.contains(file) && !errorsBefore.contains(file + error.getMessage(null))) {
                int at = (int) Math.max(0, error.getPosition());
                return new Problem(
                        file, at, at, "This file would not compile after the change: " + error.getMessage(null));
            }
        }
        if (!Overriding.in(original, bindings, files).equals(Overriding.in(edited, editedBindings, files))) {
            for (String file : checked) {
                if (!Overriding.in(original, bindings, Set.of(file))
                        .equals(Overriding.in(edited, editedBindings, Set.of(file)))) {
                    return atName(
                            sources.get(file),
                            "This file has a class whose methods would override others after"
                                    + " the change than before");
                }
            }
        }
        for (DynamicAccess.Use use : DynamicAccess.of(original, names)) {
            if (files.contains(use.file())) {
                return new Problem(
                        use.file(),
                        use.start(),
                        use.end(),
                        "This string may be used to look up '" + use.name()
                                + "' by name, which the change would affect");
            }
        }
        for (String file : checked) {
            Problem problem = unknownUse(original, sources.get(file));
            if (problem != null) {
                return problem;
            }
        }
        return null;
    }

    private static String shortened(String text) {
        return text.length() > 80 ? text.substring(0, 80) + "..." : text;
    }

    /** A use of one of the names that the compiler could not find the meaning of, and that could be of an owner. */
    private Problem unknownUse(Compilation compilation, Source source) {
        CompilationUnitTree unit = compilation.unitsByFile.get(source.name());
        Set<String> missingTypes = new HashSet<>();
        Set<String> missingMembers = new HashSet<>();
        for (ImportTree tree : unit.getImports()) {
            String imported = tree.getQualifiedIdentifier().toString();
            String type = tree.isStatic() ? imported.substring(0, imported.lastIndexOf('.')) : imported;
            if (!isInTheWorkspace(type)) {
                (tree.isStatic() ? missingMembers : missingTypes)
                        .add(imported.substring(imported.lastIndexOf('.') + 1));
            }
        }
        int[] unknown = {-1, -1};
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitImport(ImportTree tree, Void unused) {
                return null;
            }

            @Override
            public Void visitAnnotation(AnnotationTree tree, Void unused) {
                scan(tree.getAnnotationType(), null);
                for (var argument : tree.getArguments()) {
                    // The name of an element of the annotation is no use of anything else.
                    scan(argument instanceof AssignmentTree named ? named.getExpression() : argument, null);
                }
                return null;
            }

            @Override
            public Void visitClass(ClassTree tree, Void unused) {
                boolean isConstructed =
                        constructed.contains(tree.getSimpleName().toString());
                if (compilation.trees.getElement(getCurrentPath()) instanceof TypeElement type
                        && hasAnUnknownSupertype(type, new HashSet<>(), missingTypes)) {
                    for (Element member : type.getEnclosedElements()) {
                        if (names.contains(member.getSimpleName().toString()) || isConstructed) {
                            found(tree);
                        }
                    }
                }
                return super.visitClass(tree, null);
            }

            @Override
            public Void scan(Tree tree, Void unused) {
                if (tree != null && unknown[0] < 0) {
                    String name = NameLocator.spelledName(tree, null);
                    if (tree instanceof MemberReferenceTree
                            || tree instanceof MemberSelectTree
                            || tree instanceof com.sun.source.tree.IdentifierTree) {
                        TreePath path = new TreePath(getCurrentPath(), tree);
                        if (names.contains(name)
                                && isUnknown(compilation.trees.getElement(path))
                                && !isOfALibrary(path)) {
                            found(tree);
                        }
                    }
                    return super.scan(tree, null);
                }
                return null;
            }

            /** Whether the name is that of a member of a library that is missing, as its import tells. */
            private boolean isOfALibrary(TreePath path) {
                Tree qualifier = switch (path.getLeaf()) {
                    case MemberSelectTree select -> select.getExpression();
                    case MemberReferenceTree reference -> reference.getQualifierExpression();
                    default -> null;
                };
                if (qualifier == null) {
                    String name = path.getLeaf().toString();
                    return missingMembers.contains(name) || missingTypes.contains(name);
                }
                TypeMirror type = compilation.trees.getTypeMirror(new TreePath(path, qualifier));
                return isOfAMissingLibrary(type, missingTypes) || missingTypes.contains(qualifier.toString());
            }

            private void found(Tree tree) {
                if (unknown[0] < 0) {
                    unknown[0] = (int) compilation.start(unit, tree);
                    unknown[1] = (int) compilation.end(unit, tree);
                }
            }
        }.scan(new TreePath(unit), null);
        if (unknown[0] < 0 || !canReachAnOwner(source)) {
            return null;
        }
        return new Problem(
                source.name(),
                unknown[0],
                unknown[1],
                "The tool can't tell what this name means, which could be what the change is about");
    }

    private static boolean isUnknown(Element element) {
        return element == null || element.asType().getKind() == TypeKind.ERROR;
    }

    private boolean isInTheWorkspace(String type) {
        return program.compilation().elements.getTypeElement(type) != null
                || sources.values().stream()
                        .filter(Source::isUnderstood)
                        .flatMap(source -> source.types().stream())
                        .anyMatch(declared -> type.equals(declared) || type.startsWith(declared + "."));
    }

    private static boolean isOfAMissingLibrary(TypeMirror type, Set<String> missingTypes) {
        return type instanceof DeclaredType declared
                && type.getKind() == TypeKind.ERROR
                && missingTypes.contains(declared.asElement().getSimpleName().toString());
    }

    private static boolean hasAnUnknownSupertype(TypeElement type, Set<Element> visited, Set<String> missingTypes) {
        List<TypeMirror> supertypes = new ArrayList<>(type.getInterfaces());
        supertypes.add(type.getSuperclass());
        for (TypeMirror supertype : supertypes) {
            if (supertype.getKind() == TypeKind.ERROR) {
                if (!isOfAMissingLibrary(supertype, missingTypes)) {
                    return true;
                }
            } else if (supertype instanceof DeclaredType declared
                    && visited.add(declared.asElement())
                    && hasAnUnknownSupertype((TypeElement) declared.asElement(), visited, missingTypes)) {
                return true;
            }
        }
        return false;
    }

    // Files that can't be compiled

    private Problem problemInText(Source source) {
        boolean spellsAName = source.spellsOneOf(names) || spellsAConstructor(source);
        Set<String> ways = waysToTheOwners();
        boolean mattersAnyway = hasATypeWithSeveralSupertypes(source.tokens(), ways);
        if (!(spellsAName || mattersAnyway) || !canReachAnOwner(source)) {
            return null;
        }
        return atName(
                source,
                "The tool can't compile this file with the program, so it can't tell whether the change matters to it");
    }

    private boolean spellsAConstructor(Source source) {
        List<Token> tokens = source.tokens();
        for (int i = 0; i < tokens.size(); i++) {
            if (constructed.contains(tokens.get(i).text())) {
                return true;
            }
        }
        return false;
    }

    private Problem atName(Source source, String message) {
        Token token = source.firstOf(names);
        return new Problem(source.name(), token == null ? 0 : token.start(), token == null ? 0 : token.end(), message);
    }

    /** @param counted which supertypes count, or null for all */
    private static boolean hasATypeWithSeveralSupertypes(List<Token> tokens, Set<String> counted) {
        int supertypes = -1;
        for (Token token : tokens) {
            if ("extends".equals(token.text()) || "implements".equals(token.text())) {
                supertypes = Math.max(supertypes, 0);
            } else if ("{".equals(token.text()) || ";".equals(token.text()) || "class".equals(token.text())) {
                supertypes = -1;
            } else if (supertypes >= 0
                    && token.kind() == Token.Kind.IDENTIFIER
                    && (counted == null || counted.contains(token.text()))
                    && ++supertypes > 1) {
                return true;
            }
        }
        return false;
    }

    // Which files can have an object of an owner

    private boolean canReachAnOwner(Source source) {
        return source.spellsOneOf(waysToTheOwners()) || owners.stream().anyMatch(owner -> isInPackageOf(source, owner));
    }

    /** A new type is found by code in its package, whatever else that code names. */
    private boolean isInPackageOf(Source source, String owner) {
        String simpleName = owner.substring(owner.lastIndexOf('.') + 1);
        int end = owner.lastIndexOf('.');
        return names.contains(simpleName)
                && (source.packageName() == null
                        || source.packageName().equals(end < 0 ? "" : owner.substring(0, end))
                        || source.text().contains(end < 0 ? owner : owner.substring(0, end + 1) + "*"));
    }

    /**
     * The simple names of the owners, and of all types that lead to one: that inherit from it, or that have a member
     * with it in its type. Code that has an object of an owner names one of them.
     */
    private Set<String> waysToTheOwners() {
        if (waysToTheOwners != null) {
            return waysToTheOwners;
        }
        Set<String> ways = new HashSet<>();
        owners.forEach(owner -> ways.add(owner.substring(owner.lastIndexOf('.') + 1)));
        Set<Element> found = new HashSet<>();
        List<TypeElement> types = new SourceTypes(program.compilation()).all;
        types.stream()
                .filter(type -> owners.contains(type.getQualifiedName().toString()))
                .forEach(found::add);
        boolean grew = true;
        while (grew) {
            grew = false;
            for (TypeElement type : types) {
                if (!found.contains(type) && leadsTo(type, found)) {
                    found.add(type);
                    grew = true;
                }
            }
        }
        found.forEach(type -> ways.add(type.getSimpleName().toString()));
        ways.remove("");
        Set<Source> remaining = new LinkedHashSet<>(sources.values());
        while (remaining.removeIf(source -> {
            if (!source.spellsOneOf(ways)) {
                return false;
            }
            ways.addAll(declaredTypes(source));
            return true;
        })) {
            // Each file that is found can lead others to an owner.
        }
        waysToTheOwners = ways;
        return ways;
    }

    private static Set<String> declaredTypes(Source source) {
        Set<String> declared = new HashSet<>();
        for (int i = 0; i + 1 < source.tokens().size(); i++) {
            if (Set.of("class", "interface", "enum", "record")
                            .contains(source.tokens().get(i).text())
                    && source.tokens().get(i + 1).kind() == Token.Kind.IDENTIFIER) {
                declared.add(source.tokens().get(i + 1).text());
            }
        }
        return declared;
    }

    private static boolean leadsTo(TypeElement type, Set<Element> found) {
        List<TypeMirror> mentioned = new ArrayList<>(type.getInterfaces());
        mentioned.add(type.getSuperclass());
        for (Element member : type.getEnclosedElements()) {
            if (member.getModifiers().contains(Modifier.PRIVATE)) {
                continue;
            }
            if (member instanceof ExecutableElement method) {
                mentioned.add(method.getReturnType());
                method.getParameters().forEach(parameter -> mentioned.add(parameter.asType()));
                method.getTypeParameters().forEach(variable -> mentioned.addAll(variable.getBounds()));
            } else if (member.getKind().isField() || member.getKind() == ElementKind.RECORD_COMPONENT) {
                mentioned.add(member.asType());
            }
        }
        return mentioned.stream().anyMatch(mirror -> mentions(mirror, found, 0));
    }

    private static boolean mentions(TypeMirror type, Set<Element> found, int depth) {
        if (depth > 8) {
            return true;
        }
        return switch (type) {
            case null -> false;
            case DeclaredType declared ->
                found.contains(declared.asElement())
                        || declared.getTypeArguments().stream()
                                .anyMatch(argument -> mentions(argument, found, depth + 1));
            case ArrayType array -> mentions(array.getComponentType(), found, depth + 1);
            case WildcardType wildcard ->
                mentions(wildcard.getExtendsBound(), found, depth + 1)
                        || mentions(wildcard.getSuperBound(), found, depth + 1);
            // Its bound is looked at where it is declared, if it is not that of the type itself.
            case TypeVariable variable -> depth == 0 && mentions(variable.getUpperBound(), found, 7);
            default -> false;
        };
    }
}
