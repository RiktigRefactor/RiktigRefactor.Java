package io.github.riktigrefactor.java.rename;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.Warning;
import io.github.riktigrefactor.java.WarningCodes;
import io.github.riktigrefactor.java.analysis.Compilation;
import io.github.riktigrefactor.java.analysis.DocLinks;
import io.github.riktigrefactor.java.analysis.DynamicAccess;
import io.github.riktigrefactor.java.analysis.Hierarchy;
import io.github.riktigrefactor.java.analysis.NameLocator;
import io.github.riktigrefactor.java.analysis.NameReaders;
import io.github.riktigrefactor.java.analysis.Names;
import io.github.riktigrefactor.java.analysis.NewerPlatform;
import io.github.riktigrefactor.java.analysis.Occurrences;
import io.github.riktigrefactor.java.analysis.Occurrences.Occurrence;
import io.github.riktigrefactor.java.analysis.OutsideVisibility;
import io.github.riktigrefactor.java.analysis.Overriding;
import io.github.riktigrefactor.java.analysis.Prepared;
import io.github.riktigrefactor.java.analysis.Results;
import io.github.riktigrefactor.java.analysis.Roles;
import io.github.riktigrefactor.java.analysis.SerializedLambdas;
import io.github.riktigrefactor.java.analysis.SourceTypes;
import io.github.riktigrefactor.java.analysis.TextEdit;
import io.github.riktigrefactor.java.analysis.Token;
import io.github.riktigrefactor.java.analysis.Verification;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.Name;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;

/** Renames a symbol and every reference to it, then proves that every name still binds as before. */
public final class Rename {
    private static final Set<String> RESTRICTED_IDENTIFIERS =
            Set.of("var", "yield", "record", "sealed", "permits", "_");

    private final Compilation compilation;
    private final String newName;

    private Rename(Compilation compilation, String newName) {
        this.compilation = compilation;
        this.newName = newName;
    }

    public static Outcome run(Map<String, String> sources, String file, int cursor, String newName) {
        return run(sources, file, cursor, newName, false, false);
    }

    /**
     * @param allowDynamicAccess rename although reflection, or a string or file that spells the old or the new name, may
     *     find the declaration by its name, with a warning.
     */
    public static Outcome run(
            Map<String, String> sources, String file, int cursor, String newName, boolean allowDynamicAccess) {
        return run(sources, file, cursor, newName, false, allowDynamicAccess);
    }

    /** The deliberately naive rename: edits the references of the one symbol at the cursor, with no checks. */
    public static Outcome runNaive(Map<String, String> sources, String file, int cursor, String newName) {
        return run(sources, file, cursor, newName, true, true);
    }

    private static Outcome run(
            Map<String, String> sources,
            String file,
            int cursor,
            String newName,
            boolean naive,
            boolean allowDynamicAccess) {
        Prepared prepared = Prepared.analyze(sources);
        if (prepared.refusal() != null) {
            return prepared.refusal();
        }
        return new Rename(prepared.compilation(), newName).rename(file, cursor, naive, allowDynamicAccess);
    }

    private Outcome rename(String file, int cursor, boolean naive, boolean allowDynamicAccess) {
        List<Occurrence> occurrences = Occurrences.find(compilation);
        Occurrence atCursor = null;
        for (Occurrence occurrence : occurrences) {
            if (occurrence.file().equals(file)
                    && occurrence.token().start() <= cursor
                    && cursor <= occurrence.token().end()) {
                atCursor = occurrence;
                break;
            }
        }
        if (atCursor == null) {
            return Outcome.refuse(
                    RefusalCodes.NO_SYMBOL,
                    "There is no renameable symbol at the cursor.",
                    file,
                    cursor,
                    cursor,
                    "Put the cursor on the name of a declaration or a reference to one.");
        }
        Element target = atCursor.element();
        if (target.getKind() == ElementKind.CONSTRUCTOR) {
            target = target.getEnclosingElement();
        }
        String oldName = target.getSimpleName().toString();
        Token at = atCursor.token();
        if (newName.equals(oldName)) {
            return new Outcome.Success(List.of(), List.of());
        }
        if (!naive && isNamedAfterItsFileAndUsedElsewhere(target, occurrences)) {
            return Outcome.refuse(
                    RefusalCodes.WOULD_RENAME_FILE,
                    "Other files use '" + oldName
                            + "', which a compiler can find by the name of its file, so the file would have to be renamed too, which is not supported yet.",
                    file,
                    at.start(),
                    at.end());
        }
        Set<Element> targets;
        if (naive) {
            targets = Set.of(target);
        } else {
            Outcome refusal = checkRenameable(target, oldName, file, at);
            if (refusal != null) {
                return refusal;
            }
            if (target instanceof ExecutableElement method) {
                var hierarchy = new Hierarchy(compilation).of(method);
                if (hierarchy.externalOverridden() != null) {
                    return Outcome.refuse(
                            RefusalCodes.OVERRIDES_EXTERNAL,
                            "'" + oldName + "' overrides or is overridden alongside " + hierarchy.externalOverridden()
                                    + ", which is not declared in the workspace.",
                            file,
                            at.start(),
                            at.end());
                }
                targets = new LinkedHashSet<>(hierarchy.methods());
            } else {
                targets = Set.of(target);
            }
        }

        Map<String, TextEdit> editsByPosition = new LinkedHashMap<>();
        for (Occurrence occurrence : occurrences) {
            Element element = occurrence.element();
            boolean isTarget = targets.contains(element)
                    || (element.getKind() == ElementKind.CONSTRUCTOR
                            && occurrence.path().getLeaf() instanceof MethodTree
                            && targets.contains(element.getEnclosingElement()));
            if (isTarget) {
                Token token = occurrence.token();
                editsByPosition.put(
                        occurrence.file() + ":" + token.start(),
                        new TextEdit(occurrence.file(), token.start(), token.end(), newName));
            }
        }
        Outcome staticImportRefusal = editStaticImports(oldName, targets, editsByPosition, naive);
        if (staticImportRefusal != null) {
            return staticImportRefusal;
        }
        List<Warning> warnings = stringsWithName(oldName, qualifiedNames(target, oldName));
        if (!naive) {
            DocLinks.Renamed links = new DocLinks(compilation).rename(targets, oldName, newName);
            links.edits().forEach(edit -> editsByPosition.put(edit.file() + ":" + edit.start(), edit));
            warnings.addAll(links.warnings());
        }
        List<TextEdit> edits = new ArrayList<>(editsByPosition.values());
        if (naive) {
            return new Outcome.Success(edits, warnings);
        }

        Verification verification = Verification.verify(compilation, edits, false, error -> {
            String code = error.getCode();
            return code != null && code.startsWith("compiler.err.already.defined")
                    ? RefusalCodes.CONFLICTING_DECLARATION
                    : RefusalCodes.WOULD_INTRODUCE_ERRORS;
        });
        if (verification.refusal != null) {
            return new Outcome.Refused(verification.refusal);
        }
        String changedOverriding = Overriding.change(compilation, verification);
        if (changedOverriding != null) {
            return Outcome.refuse(
                    RefusalCodes.OVERRIDING_WOULD_CHANGE,
                    "The rename would change which methods override which: " + changedOverriding,
                    file,
                    at.start(),
                    at.end());
        }
        for (String name : List.of(oldName, newName)) {
            String overridden = NewerPlatform.methodOverriddenBy(compilation, targets, name);
            if (overridden != null) {
                return Outcome.refuse(
                        RefusalCodes.OVERRIDING_WOULD_CHANGE,
                        "The code is compiled for an older Java, but on a newer one a method named '" + name
                                + "' overrides " + overridden + ", so the rename would change which method runs.",
                        file,
                        at.start(),
                        at.end());
            }
        }
        // A type gives its name to what is serialized anyway, as reflection does.
        String classOfLostLambdas =
                target instanceof TypeElement ? null : SerializedLambdas.lostIn(compilation, verification.edited);
        if (classOfLostLambdas != null) {
            String message = "Serialized lambdas and method references of " + classOfLostLambdas
                    + " are found by a name that the rename would change, so those serialized before it could no longer be read.";
            if (!allowDynamicAccess) {
                return Outcome.refuse(
                        RefusalCodes.DYNAMIC_ACCESS,
                        message,
                        file,
                        at.start(),
                        at.end(),
                        "If none are stored or sent to another version of the program, pass allowDynamicAccess (--allow-dynamic-access) to rename anyway.");
            }
            warnings.add(new Warning(WarningCodes.DYNAMIC_ACCESS, message, file, at.start(), at.end()));
        }
        if (!isLocal(target)) {
            for (DynamicAccess.Use use : DynamicAccess.of(compilation, spellings(target, oldName))) {
                if (!allowDynamicAccess) {
                    return Outcome.refuse(
                            RefusalCodes.DYNAMIC_ACCESS,
                            "This string may be used to look up '" + use.name()
                                    + "' by name, which the rename would affect.",
                            use.file(),
                            use.start(),
                            use.end(),
                            "Pass allowDynamicAccess (--allow-dynamic-access) to rename anyway.");
                }
                warnings.add(new Warning(
                        WarningCodes.DYNAMIC_ACCESS,
                        "This string may be used to look up '" + use.name() + "' by name, and is not updated.",
                        use.file(),
                        use.start(),
                        use.end()));
            }
        }
        NameReaders readers = NameReaders.of(compilation);
        NameReaders.Reader reader = readers.readerOf(targets);
        if (reader != null && !allowDynamicAccess) {
            return Outcome.refuse(
                    RefusalCodes.DYNAMIC_ACCESS,
                    "Reflection may find or read the name '" + oldName + "': " + reader.description() + ".",
                    reader.file(),
                    reader.start(),
                    reader.end(),
                    "If nothing depends on the name, pass allowDynamicAccess (--allow-dynamic-access) to rename anyway.");
        }
        NameReaders.Reader possible = reader == null ? readers.possibleReaderOf(targets) : reader;
        if (possible != null) {
            warnings.add(new Warning(
                    WarningCodes.DYNAMIC_ACCESS,
                    "Reflection here may read the name '" + oldName + "'.",
                    possible.file(),
                    possible.start(),
                    possible.end()));
        }
        warnings.addAll(OutsideVisibility.warningsOfRename(compilation, targets, newName));
        return Results.success(compilation, edits, warnings);
    }

    /** The old and new names, and for a type also the longer names that reflection can find it by. */
    private DynamicAccess.Names spellings(Element target, String oldName) {
        Set<String> qualified = new LinkedHashSet<>(qualifiedNames(target, oldName));
        qualified.addAll(qualifiedNames(target, newName));
        return new DynamicAccess.Names(Set.of(oldName, newName), qualified, ownersOf(target));
    }

    /** The full names of the classes that have the member, for texts that name one along with it. */
    private Set<String> ownersOf(Element member) {
        Set<String> owners = new LinkedHashSet<>();
        if (!(member instanceof TypeElement) && member.getEnclosingElement() instanceof TypeElement) {
            SourceTypes sourceTypes = new SourceTypes(compilation);
            for (TypeElement type : sourceTypes.all) {
                if (!type.getSimpleName().isEmpty() && sourceTypes.isMemberOf(member, type)) {
                    owners.addAll(qualifiedNames(type, type.getSimpleName().toString()));
                }
            }
        }
        return owners;
    }

    /** The full names of a type, with dots and with {@code $}, when its own name is {@code name}. */
    private Set<String> qualifiedNames(Element target, String name) {
        Set<String> names = new LinkedHashSet<>();
        if (target instanceof TypeElement type) {
            String simple = type.getSimpleName().toString();
            for (Name full : List.of(compilation.elements.getBinaryName(type), type.getQualifiedName())) {
                // A local class has no name with dots.
                if (full.toString().endsWith(simple)) {
                    names.add(full.toString().substring(0, full.length() - simple.length()) + name);
                }
            }
        }
        return names;
    }

    /** The kinds of declaration whose every use the checks of names, overriding and readers know. */
    private static boolean isOfASupportedKind(Element element) {
        return isLocal(element)
                || switch (element.getKind()) {
                    case FIELD,
                            ENUM_CONSTANT,
                            METHOD,
                            CLASS,
                            INTERFACE,
                            ENUM,
                            RECORD,
                            ANNOTATION_TYPE,
                            RECORD_COMPONENT -> true;
                    default -> false;
                };
    }

    private static boolean isLocal(Element element) {
        return switch (element.getKind()) {
            case LOCAL_VARIABLE, PARAMETER, EXCEPTION_PARAMETER, RESOURCE_VARIABLE, BINDING_VARIABLE, TYPE_PARAMETER ->
                true;
            default -> false;
        };
    }

    private boolean isNamedAfterItsFileAndUsedElsewhere(Element target, List<Occurrence> occurrences) {
        TreePath declaration = compilation.trees.getPath(target);
        if (declaration == null
                || !(target instanceof TypeElement)
                || target.getEnclosingElement().getKind() != ElementKind.PACKAGE) {
            return false;
        }
        String file = compilation.fileOfUnit.get(declaration.getCompilationUnit());
        String fileName = file.substring(file.lastIndexOf('/') + 1);
        return fileName.equals(target.getSimpleName() + ".java")
                && occurrences.stream()
                        .anyMatch(occurrence -> !occurrence.file().equals(file)
                                && (target.equals(occurrence.element())
                                        || (occurrence.element().getKind() == ElementKind.CONSTRUCTOR
                                                && target.equals(
                                                        occurrence.element().getEnclosingElement()))));
    }

    private Outcome checkRenameable(Element target, String oldName, String file, Token at) {
        if (!SourceVersion.isIdentifier(newName)
                || SourceVersion.isKeyword(newName)
                || RESTRICTED_IDENTIFIERS.contains(newName)) {
            return Outcome.refuse(
                    RefusalCodes.INVALID_IDENTIFIER,
                    "'" + newName + "' is not a valid Java identifier, or is a keyword or restricted identifier.",
                    file,
                    at.start(),
                    at.end());
        }
        TreePath declaration = compilation.trees.getPath(target);
        if (!isOfASupportedKind(target)
                || declaration == null
                || !compilation.fileOfUnit.containsKey(declaration.getCompilationUnit())
                || compilation.positions.getEndPosition(declaration.getCompilationUnit(), declaration.getLeaf()) < 0) {
            return Outcome.refuse(
                    RefusalCodes.NOT_RENAMEABLE,
                    "'" + oldName
                            + "' is not declared in the workspace source (or is implicitly declared), so it can't be renamed.",
                    file,
                    at.start(),
                    at.end());
        }
        Element owner = target.getEnclosingElement();
        if (target.getKind() == ElementKind.METHOD && owner.getKind() == ElementKind.ANNOTATION_TYPE) {
            return Outcome.refuse(
                    RefusalCodes.ANNOTATION_MEMBER,
                    "'" + oldName
                            + "' is an annotation element; its name is read by reflection and by the `value` shorthand.",
                    file,
                    at.start(),
                    at.end());
        }
        if (isRecordComponentOrItsParts(target)) {
            return Outcome.refuse(
                    RefusalCodes.RECORD_COMPONENT,
                    "'" + oldName
                            + "' is a record component (or its field, accessor or canonical constructor parameter); renaming it is not supported yet.",
                    file,
                    at.start(),
                    at.end());
        }
        if (target instanceof ExecutableElement method
                && (isMainMethod(method) || method.getModifiers().contains(Modifier.NATIVE))) {
            return Outcome.refuse(
                    RefusalCodes.ENTRY_POINT,
                    "'" + oldName + "' is found by name from outside Java (a main method or a native method).",
                    file,
                    at.start(),
                    at.end());
        }
        if (target instanceof ExecutableElement method
                && (isMainSignature(method, newName) || isLauncherName(newName) || isLauncherName(oldName))) {
            return Outcome.refuse(
                    RefusalCodes.ENTRY_POINT,
                    "The java launcher finds 'main', 'premain' and 'agentmain' by name, so the rename would add or remove an entry point.",
                    file,
                    at.start(),
                    at.end());
        }
        String generatedAlike = memberNamedAsTheCompilerCouldFor(newName);
        if (generatedAlike != null) {
            return Outcome.refuse(
                    RefusalCodes.CONFLICTING_DECLARATION,
                    "The compiler can generate a member for '" + newName + "' with the name of the existing '"
                            + generatedAlike + "'.",
                    file,
                    at.start(),
                    at.end());
        }
        if (!isLocal(target) && Names.mayClashWithGeneratedName(newName)) {
            return Outcome.refuse(
                    RefusalCodes.NAME_USED_BY_RUNTIME,
                    "The compiler uses `$` in the names it generates, which '" + newName + "' could clash with.",
                    file,
                    at.start(),
                    at.end());
        }
        boolean isMember = target.getKind() == ElementKind.FIELD || target.getKind() == ElementKind.METHOD;
        if (isMember
                && (Names.LOOKED_UP_BY_THE_RUNTIME.contains(oldName)
                        || Names.LOOKED_UP_BY_THE_RUNTIME.contains(newName))) {
            return Outcome.refuse(
                    RefusalCodes.NAME_USED_BY_RUNTIME,
                    "The Java runtime looks up members named '"
                            + (Names.LOOKED_UP_BY_THE_RUNTIME.contains(oldName) ? oldName : newName)
                            + "' by name (serialization or finalization).",
                    file,
                    at.start(),
                    at.end());
        }
        String role = Roles.roleOfName(target, oldName);
        role = role == null ? Roles.roleOfName(target, newName) : role;
        if (role == null && target instanceof TypeElement type) {
            role = Roles.roleOfTypeName(compilation, type, newName);
        }
        if (role != null) {
            return Outcome.refuse(RefusalCodes.NAME_USED_BY_RUNTIME, role, file, at.start(), at.end());
        }
        if (target instanceof TypeElement type
                && owner.getKind() == ElementKind.PACKAGE
                && type.getModifiers().contains(Modifier.PUBLIC)) {
            return Outcome.refuse(
                    RefusalCodes.WOULD_RENAME_FILE,
                    "'" + oldName
                            + "' is a public top-level type, so its file would have to be renamed too, which is not supported yet.",
                    file,
                    at.start(),
                    at.end());
        }
        if (target instanceof TypeElement launched && Roles.canBeLaunched(compilation, launched)) {
            return Outcome.refuse(
                    RefusalCodes.ENTRY_POINT,
                    "The java launcher finds '" + oldName
                            + "', or a class in it, by its name, because it has a main method.",
                    file,
                    at.start(),
                    at.end());
        }
        return null;
    }

    /**
     * A member such as {@code val$total}, which is what the compiler names the field that keeps a captured local
     * {@code total}, or {@code lambda$total$0}. It finds such a clash only when it writes class files.
     */
    private String memberNamedAsTheCompilerCouldFor(String name) {
        return new SourceTypes(compilation)
                .all.stream()
                        .flatMap(type -> type.getEnclosedElements().stream())
                        .filter(member -> member.getKind().isField() || member.getKind() == ElementKind.METHOD)
                        .map(member -> member.getSimpleName().toString())
                        .filter(existing -> existing.contains("$")
                                && List.of(existing.split("\\$")).contains(name))
                        .findFirst()
                        .orElse(null);
    }

    private boolean isRecordComponentOrItsParts(Element target) {
        if (target.getKind() == ElementKind.RECORD_COMPONENT) {
            return true;
        }
        Element owner = target.getEnclosingElement();
        if (target.getKind() == ElementKind.PARAMETER && owner.getKind() == ElementKind.CONSTRUCTOR) {
            owner = owner.getEnclosingElement();
        }
        if (owner == null || owner.getKind() != ElementKind.RECORD) {
            return false;
        }
        for (var component : ((TypeElement) owner).getRecordComponents()) {
            if (component.getSimpleName().contentEquals(target.getSimpleName())) {
                return true;
            }
        }
        return false;
    }

    private static boolean isLauncherName(String name) {
        return "premain".equals(name) || "agentmain".equals(name);
    }

    private static boolean isMainMethod(ExecutableElement method) {
        return isMainSignature(method, method.getSimpleName().toString());
    }

    private static boolean isMainSignature(ExecutableElement method, String name) {
        if (!"main".equals(name) || method.getParameters().size() > 1) {
            return false;
        }
        if (method.getParameters().isEmpty()) {
            return true;
        }
        TypeMirror type = method.getParameters().getFirst().asType();
        return type instanceof ArrayType array
                && array.getComponentType().getKind() == TypeKind.DECLARED
                && "java.lang.String".equals(array.getComponentType().toString());
    }

    /**
     * {@code import static p.T.name;} imports every static member of T called name. Its name is edited only when
     * every such member is renamed; otherwise the import would have to be split, which is not supported yet.
     */
    private Outcome editStaticImports(
            String oldName, Set<Element> targets, Map<String, TextEdit> edits, boolean naive) {
        NameLocator locator = new NameLocator(compilation);
        for (var entry : compilation.unitsByFile.entrySet()) {
            CompilationUnitTree unit = entry.getValue();
            for (ImportTree importTree : unit.getImports()) {
                if (!importTree.isStatic()
                        || !(importTree.getQualifiedIdentifier() instanceof MemberSelectTree select)
                        || !select.getIdentifier().contentEquals(oldName)) {
                    continue;
                }
                TreePath qualifier = new TreePath(
                        new TreePath(new TreePath(new TreePath(unit), importTree), select), select.getExpression());
                if (!(compilation.trees.getElement(qualifier) instanceof TypeElement type)) {
                    continue;
                }
                List<Element> imported = new ArrayList<>();
                for (Element member : compilation.elements.getAllMembers(type)) {
                    if (member.getModifiers().contains(Modifier.STATIC)
                            && member.getSimpleName().contentEquals(oldName)) {
                        imported.add(member);
                    }
                }
                if (imported.stream().noneMatch(targets::contains)) {
                    continue;
                }
                Token token = locator.nameToken(unit, select, oldName);
                if (!naive && (!targets.containsAll(imported) || token == null)) {
                    return Outcome.refuse(
                            RefusalCodes.STATIC_IMPORT_SHARED,
                            "This static import also imports other members named '" + oldName
                                    + "', which are not renamed.",
                            entry.getKey(),
                            (int) compilation.start(unit, importTree),
                            (int) compilation.end(unit, importTree),
                            "Split the import into one per member, or import the type and qualify the uses.");
                }
                if (token != null) {
                    edits.put(
                            entry.getKey() + ":" + token.start(),
                            new TextEdit(entry.getKey(), token.start(), token.end(), newName));
                }
            }
        }
        return null;
    }

    private List<Warning> stringsWithName(String oldName, Set<String> oldQualifiedNames) {
        DynamicAccess.Names names = new DynamicAccess.Names(Set.of(), oldQualifiedNames);
        List<Warning> warnings = new ArrayList<>();
        for (var entry : compilation.unitsByFile.entrySet()) {
            CompilationUnitTree unit = entry.getValue();
            new TreePathScanner<Void, Void>() {
                @Override
                public Void visitLiteral(LiteralTree literal, Void unused) {
                    String qualified = literal.getValue() instanceof String text ? names.qualifiedNameIn(text) : null;
                    // Without a package, a text such as "Order: 3" has the name by accident.
                    boolean isOldQualifiedName = qualified != null && !qualified.equals(oldName);
                    if (isOldQualifiedName || oldName.equals(literal.getValue())) {
                        int start = (int) compilation.start(unit, literal);
                        warnings.add(new Warning(
                                WarningCodes.STRING_MATCHES_NAME,
                                (isOldQualifiedName
                                                ? "This string has the old name '" + qualified
                                                : "This string equals the old name '" + oldName)
                                        + "' and is not updated; check whether it is used to look the symbol up by name.",
                                entry.getKey(),
                                start,
                                (int) compilation.end(unit, literal)));
                    }
                    return null;
                }
            }.scan(new TreePath(unit), null);
        }
        return warnings;
    }
}
