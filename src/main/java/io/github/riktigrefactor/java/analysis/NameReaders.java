package io.github.riktigrefactor.java.analysis;

import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ConditionalExpressionTree;
import com.sun.source.tree.EnhancedForLoopTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.NewArrayTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.ParameterizedTypeTree;
import com.sun.source.tree.ReturnTree;
import com.sun.source.tree.SwitchExpressionTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TypeCastTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.tree.YieldTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.ExecutableType;
import javax.lang.model.type.IntersectionType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.TypeVariable;
import javax.lang.model.type.WildcardType;
import javax.lang.model.util.ElementFilter;

/**
 * Which declarations code that is not in the workspace may find by name, or whose names it may read. It can do so only
 * for a class that it gets hold of, and it gets hold of one in these ways:
 *
 * <ul>
 *   <li>the class, or a member of it, has an annotation that is kept until run time;
 *   <li>the class extends or implements one of the code's types;
 *   <li>the code is given an object of the class, the class itself, or something with a type that has the class in it;
 *   <li>it gets hold of a class that has fields or methods of that type.
 * </ul>
 *
 * Code of the JDK that is known to read no names ({@link HarmlessPlatform}) does not count, and neither do annotations
 * that only checking tools read. An object whose type is lost, such as in a variable of type {@code Object}, may be
 * given to anything after that.
 */
public final class NameReaders {
    /** The construct that lets the names be read. */
    public enum Kind {
        ANNOTATION,
        LIBRARY
    }

    /** What may read the names of a class, and where the code says so. */
    public record Reader(Kind kind, String description, String file, int start, int end) {}

    private record Read(TypeElement type, Kind by) {}

    private final Compilation compilation;
    private final SourceTypes sourceTypes;
    /** One of each kind for a class, because each kind is allowed on its own. */
    private final Map<Read, Reader> readers = new LinkedHashMap<>();

    private final Deque<Read> toFollow = new ArrayDeque<>();

    /** The classes of objects that code of the workspace treats as something else, such as an Object. */
    private final Set<TypeElement> treatedAsAnotherType = new HashSet<>();

    /** The types, not those of the workspace, of what is given to code that may read names. */
    private final Map<String, Given> givenTypes = new LinkedHashMap<>();

    private record Given(TypeMirror type, Reader reader) {}

    private NameReaders(Compilation compilation) {
        this.compilation = compilation;
        this.sourceTypes = new SourceTypes(compilation);
        for (TypeElement type : sourceTypes.all) {
            addThoseOfTheDeclaration(type);
        }
        compilation.unitsByFile.forEach((file, unit) -> new Scanner(file, unit).scan(new TreePath(unit), null));
        for (TypeElement type : treatedAsAnotherType) {
            givenTypes.values().stream()
                    .filter(given -> canBe(type, given.type()))
                    .forEach(given -> add(type, given.reader()));
        }
        follow();
    }

    public static NameReaders of(Compilation compilation) {
        return new NameReaders(compilation);
    }

    /** What may read the name of one of the declarations by such a construct, or null when nothing can. */
    public Reader readerOf(Collection<? extends Element> declarations, Kind by) {
        for (Element declaration : declarations) {
            Reader reader = readerOf(declaration, by);
            if (reader != null) {
                return reader;
            }
        }
        return null;
    }

    private Reader readerOf(Element declaration, Kind by) {
        ElementKind kind = declaration.getKind();
        boolean isParameterOfAMethod =
                kind == ElementKind.PARAMETER && declaration.getEnclosingElement() instanceof ExecutableElement;
        if (!isParameterOfAMethod && !kind.isDeclaredType() && !kind.isField() && kind != ElementKind.METHOD) {
            // The name of a local or a type parameter is not in the class, but for debuggers.
            return null;
        }
        Reader annotation = by == Kind.ANNOTATION ? annotationThatCanBeRead(declaration) : null;
        if (annotation != null) {
            return annotation;
        }
        if (isParameterOfAMethod) {
            boolean isNameKept = compilation.program.settings().options().contains("-parameters");
            return isNameKept ? readerOf(declaration.getEnclosingElement(), by) : null;
        }
        for (var entry : readers.entrySet()) {
            if (entry.getKey().by() != by) {
                continue;
            }
            TypeElement read = entry.getKey().type();
            boolean isRead = declaration instanceof TypeElement type
                    ? isInOrIs(read, type)
                    : sourceTypes.isMemberOf(declaration, read);
            if (isRead) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static boolean isInOrIs(Element inner, TypeElement outer) {
        for (Element e = inner; e != null; e = e.getEnclosingElement()) {
            if (e.equals(outer)) {
                return true;
            }
        }
        return false;
    }

    private void add(TypeElement type, Reader reader) {
        Read read = new Read(type, reader.kind());
        if (readers.putIfAbsent(read, reader) == null) {
            toFollow.add(read);
        }
    }

    private void addAll(TypeMirror type, Reader reader) {
        otherTypesIn(type)
                .forEach(other -> givenTypes.putIfAbsent(reader.kind() + " " + other, new Given(other, reader)));
        typesIn(type).forEach(mentioned -> add(mentioned, reader));
    }

    /** Whether an object of the class, or of a subclass, can be what has this type. */
    private boolean canBe(TypeElement type, TypeMirror another) {
        return sourceTypes.all.stream()
                .filter(subclass -> subclass.equals(type)
                        || sourceTypes.supertypes(subclass).contains(type))
                .anyMatch(subclass -> compilation.types.isSubtype(
                        compilation.types.erasure(subclass.asType()), compilation.types.erasure(another)));
    }

    /** From a class, its subclasses and the types of its members can be reached. */
    private void follow() {
        while (!toFollow.isEmpty()) {
            Reader reader = readers.get(toFollow.peek());
            TypeElement read = toFollow.remove().type();
            for (TypeElement type : sourceTypes.all) {
                if (sourceTypes.supertypes(type).contains(read)) {
                    add(type, reader);
                }
            }
            Set<TypeElement> withMembers = new HashSet<>(sourceTypes.supertypes(read));
            withMembers.removeIf(type -> !sourceTypes.isInSource(type));
            withMembers.add(read);
            for (TypeElement type : withMembers) {
                for (Element member : type.getEnclosedElements()) {
                    if (member.getKind().isField()) {
                        typesIn(member.asType()).forEach(mentioned -> add(mentioned, reader));
                    } else if (member instanceof ExecutableElement method) {
                        typesIn(method.getReturnType()).forEach(mentioned -> add(mentioned, reader));
                        method.getParameters()
                                .forEach(parameter ->
                                        typesIn(parameter.asType()).forEach(mentioned -> add(mentioned, reader)));
                    }
                }
            }
        }
    }

    // ---- What a declaration shows ----

    private void addThoseOfTheDeclaration(TypeElement type) {
        Reader annotation = annotationThatCanBeRead(type);
        for (Element member : type.getEnclosedElements()) {
            if (annotation == null) {
                annotation = annotationThatCanBeRead(member);
            }
            if (annotation == null && member instanceof ExecutableElement method) {
                annotation = method.getParameters().stream()
                        .map(this::annotationThatCanBeRead)
                        .filter(found -> found != null)
                        .findFirst()
                        .orElse(null);
            }
        }
        if (annotation != null) {
            add(type, annotation);
        }
        for (TypeMirror supertype : allSupertypes(type)) {
            TypeElement declared = (TypeElement) ((DeclaredType) supertype).asElement();
            if (!sourceTypes.isInSource(declared) && !HarmlessPlatform.isHarmless(compilation, declared)) {
                Reader reader = at(
                        Kind.LIBRARY,
                        "'" + nameOf(type) + "' extends or implements '" + declared.getQualifiedName() + "'",
                        type);
                add(type, reader);
                addAll(supertype, reader);
            }
        }
    }

    private Set<TypeMirror> allSupertypes(TypeElement type) {
        Set<TypeMirror> all = new HashSet<>();
        Deque<TypeMirror> remaining = new ArrayDeque<>(List.of(type.asType()));
        Set<String> seen = new HashSet<>();
        while (!remaining.isEmpty()) {
            for (TypeMirror supertype : compilation.types.directSupertypes(remaining.remove())) {
                if (seen.add(supertype.toString()) && supertype.getKind() == TypeKind.DECLARED) {
                    all.add(supertype);
                    remaining.add(supertype);
                }
            }
        }
        return all;
    }

    /** An annotation of the declaration that code can read when the program runs, unless only checking tools do. */
    private Reader annotationThatCanBeRead(Element declaration) {
        for (AnnotationMirror annotation : declaration.getAnnotationMirrors()) {
            if (canBeRead(annotation)) {
                return at(
                        Kind.ANNOTATION,
                        "'" + nameOf(declaration) + "' has the annotation @"
                                + annotation.getAnnotationType().asElement().getSimpleName(),
                        declaration);
            }
        }
        return null;
    }

    private boolean canBeRead(AnnotationMirror annotation) {
        Element type = annotation.getAnnotationType().asElement();
        Retention retention = type.getAnnotation(Retention.class);
        return retention != null
                && retention.value() == RetentionPolicy.RUNTIME
                && !Roles.isHarmless(type)
                // About annotations themselves, such as @Documented.
                && !type.toString().startsWith("java.lang.annotation.")
                && !Libraries.isReadByCheckingToolsAlone(type.toString());
    }

    private static String nameOf(Element element) {
        return element.getSimpleName().isEmpty()
                ? "an anonymous class"
                : element.getSimpleName().contentEquals("<init>")
                        ? nameOf(element.getEnclosingElement())
                        : element.getSimpleName().toString();
    }

    private Reader at(Kind kind, String description, Element declaration) {
        TreePath path = compilation.pathTo(declaration);
        if (path == null) {
            return declaration.getEnclosingElement() == null
                    ? new Reader(kind, description, null, 0, 0)
                    : at(kind, description, declaration.getEnclosingElement());
        }
        CompilationUnitTree unit = path.getCompilationUnit();
        int start = (int) compilation.start(unit, path.getLeaf());
        return new Reader(kind, description, compilation.fileOfUnit.get(unit), start, start);
    }

    // ---- The types in a type ----

    /** The classes of the workspace that a type has in it: itself, type arguments, bounds, elements of an array. */
    private Set<TypeElement> typesIn(TypeMirror type) {
        Set<TypeElement> found = new HashSet<>();
        collect(type, found, new HashSet<>());
        return found;
    }

    private void collect(TypeMirror type, Set<TypeElement> found, Set<Element> variables) {
        switch (type) {
            case null -> {}
            case DeclaredType declared -> {
                if (declared.asElement() instanceof TypeElement element && sourceTypes.isInSource(element)) {
                    found.add(element);
                }
                declared.getTypeArguments().forEach(argument -> collect(argument, found, variables));
                collect(declared.getEnclosingType(), found, variables);
            }
            case ArrayType array -> collect(array.getComponentType(), found, variables);
            case WildcardType wildcard -> {
                collect(wildcard.getExtendsBound(), found, variables);
                collect(wildcard.getSuperBound(), found, variables);
            }
            case IntersectionType intersection ->
                intersection.getBounds().forEach(bound -> collect(bound, found, variables));
            case TypeVariable variable -> {
                if (variables.add(variable.asElement())) {
                    collect(variable.getUpperBound(), found, variables);
                }
            }
            default -> {}
        }
    }

    /** The types that are not of the workspace and that a type has in it; a type variable or wildcard is its bound. */
    private List<TypeMirror> otherTypesIn(TypeMirror type) {
        List<TypeMirror> found = new ArrayList<>();
        collectOthers(type, found, new HashSet<>());
        return found;
    }

    private void collectOthers(TypeMirror type, List<TypeMirror> found, Set<Element> variables) {
        switch (type) {
            case null -> {}
            case DeclaredType declared -> {
                if (!sourceTypes.isInSource(declared.asElement())) {
                    found.add(declared);
                }
                boolean isRaw = declared.getTypeArguments().isEmpty()
                        && !((TypeElement) declared.asElement())
                                .getTypeParameters()
                                .isEmpty();
                if (isRaw) {
                    found.add(object());
                }
                declared.getTypeArguments().forEach(argument -> collectOthers(argument, found, variables));
            }
            case ArrayType array -> collectOthers(array.getComponentType(), found, variables);
            case WildcardType wildcard ->
                collectOthers(
                        wildcard.getExtendsBound() == null ? object() : wildcard.getExtendsBound(), found, variables);
            case IntersectionType intersection ->
                intersection.getBounds().forEach(bound -> collectOthers(bound, found, variables));
            case TypeVariable variable -> {
                if (variables.add(variable.asElement())) {
                    collectOthers(variable.getUpperBound(), found, variables);
                }
            }
            default -> {}
        }
    }

    private static boolean isGeneric(TypeMirror type) {
        return switch (type) {
            case TypeVariable variable -> true;
            case ArrayType array -> isGeneric(array.getComponentType());
            case DeclaredType declared -> declared.getTypeArguments().stream().anyMatch(NameReaders::isGeneric);
            case WildcardType wildcard ->
                wildcard.getExtendsBound() != null && isGeneric(wildcard.getExtendsBound())
                        || wildcard.getSuperBound() != null && isGeneric(wildcard.getSuperBound());
            default -> false;
        };
    }

    private TypeMirror object() {
        return compilation.elements.getTypeElement("java.lang.Object").asType();
    }

    // ---- What the code hands out ----

    private final class Scanner extends TreePathScanner<Void, Void> {
        private final String file;
        private final CompilationUnitTree unit;

        Scanner(String file, CompilationUnitTree unit) {
            this.file = file;
            this.unit = unit;
        }

        private TypeMirror typeOf(Tree tree) {
            return compilation.trees.getTypeMirror(TreePath.getPath(getCurrentPath(), tree));
        }

        private Reader reader(String description, Tree place) {
            return new Reader(Kind.LIBRARY, description, file, (int) compilation.start(unit, place), (int)
                    compilation.end(unit, place));
        }

        /** An object that goes where its type does not tell its class any more can be given to code from there. */
        private void convert(ExpressionTree value, TypeMirror target) {
            TypeMirror type = value == null ? null : typeOf(value);
            if (type == null || target == null || target.getKind().isPrimitive()) {
                return;
            }
            Set<TypeElement> lost = typesIn(type);
            // An object of a subclass is found from the class that the target still tells.
            Set<TypeElement> told = typesIn(target);
            lost.removeIf(known -> told.contains(known) || !Collections.disjoint(sourceTypes.supertypes(known), told));
            treatedAsAnotherType.addAll(lost);
        }

        private void give(Element called, TypeMirror calledType, List<? extends ExpressionTree> arguments, Tree place) {
            if (!(called instanceof ExecutableElement method)) {
                return;
            }
            boolean isInSource = sourceTypes.isInSource(called) || sourceTypes.isInSource(called.getEnclosingElement());
            boolean isHarmless = isInSource || HarmlessPlatform.isHarmlessCall(compilation, called);
            List<? extends TypeMirror> given =
                    calledType instanceof ExecutableType executable ? executable.getParameterTypes() : List.of();
            for (int i = 0; i < arguments.size(); i++) {
                TypeMirror type = typeOf(arguments.get(i));
                if (type == null) {
                    continue;
                }
                if (!isHarmless) {
                    addAll(
                            type,
                            reader(
                                    "'" + method.getEnclosingElement() + "' gets '" + withoutPackages(type) + "'",
                                    arguments.get(i)));
                    continue;
                }
                int last = method.getParameters().size() - 1;
                VariableElement parameter =
                        last < 0 ? null : method.getParameters().get(Math.min(i, last));
                boolean isStored = parameter != null && isGeneric(parameter.asType());
                if (isInSource && isStored) {
                    // In the method, the object has the type of the type variable.
                    treatedAsAnotherType.addAll(typesIn(type));
                }
                // Code of the JDK that is harmless does not keep what it takes as a plain Object.
                if ((isInSource || isStored) && !given.isEmpty()) {
                    TypeMirror target = given.get(Math.min(i, given.size() - 1));
                    boolean isOneOfSeveral = method.isVarArgs()
                            && i >= last
                            && target instanceof ArrayType array
                            && !compilation.types.isAssignable(type, array);
                    convert(arguments.get(i), isOneOfSeveral ? ((ArrayType) target).getComponentType() : target);
                }
            }
        }

        @Override
        public Void visitMethodInvocation(MethodInvocationTree call, Void unused) {
            Element called = compilation.trees.getElement(getCurrentPath());
            TypeMirror type = typeOf(call.getMethodSelect());
            give(called, type, call.getArguments(), call);
            boolean isOfAClassObject = called != null
                    && called.getEnclosingElement() instanceof TypeElement owner
                    && owner.getQualifiedName().contentEquals("java.lang.Class");
            if (isOfAClassObject
                    && !HarmlessPlatform.isHarmlessCall(compilation, called)
                    && call.getMethodSelect() instanceof MemberSelectTree select) {
                addAll(
                        typeOf(select.getExpression()),
                        reader("'Class." + called.getSimpleName() + "' is called", call));
            }
            if (called != null
                    && called.getEnclosingElement() instanceof TypeElement owner
                    && owner.getKind() == ElementKind.ENUM
                    && called.getSimpleName().contentEquals("valueOf")
                    && !(call.getArguments().getFirst() instanceof LiteralTree)) {
                addAll(owner.asType(), reader("'" + nameOf(owner) + ".valueOf' finds a constant by its name", call));
            }
            return super.visitMethodInvocation(call, unused);
        }

        @Override
        public Void visitNewClass(NewClassTree creation, Void unused) {
            Element constructor = compilation.trees.getElement(getCurrentPath());
            addTypeArguments(typeOf(creation));
            if (constructor != null) {
                TypeMirror created = typeOf(creation);
                TypeMirror type = created instanceof DeclaredType declared
                                && sourceTypes.isInSource(constructor) == sourceTypes.isInSource(declared.asElement())
                                && declared.asElement().equals(constructor.getEnclosingElement())
                        ? compilation.types.asMemberOf(declared, constructor)
                        : constructor.asType();
                give(constructor, type, creation.getArguments(), creation);
            }
            return super.visitNewClass(creation, unused);
        }

        @Override
        public Void visitAnnotation(AnnotationTree annotation, Void unused) {
            Element type = compilation.trees.getElement(new TreePath(getCurrentPath(), annotation.getAnnotationType()));
            Retention retention = type == null ? null : type.getAnnotation(Retention.class);
            if (retention != null && retention.value() == RetentionPolicy.RUNTIME && !Roles.isHarmless(type)) {
                for (ExpressionTree argument : annotation.getArguments()) {
                    new TreePathScanner<Void, Void>() {
                        @Override
                        public Void visitMemberSelect(MemberSelectTree select, Void none) {
                            TypeMirror literal = compilation.trees.getTypeMirror(getCurrentPath());
                            if (select.getIdentifier().contentEquals("class")) {
                                addAll(
                                        literal,
                                        new Reader(
                                                Kind.ANNOTATION,
                                                "the annotation @" + type.getSimpleName() + " names '"
                                                        + withoutPackages(literal) + "'",
                                                file,
                                                (int) compilation.start(unit, select),
                                                (int) compilation.end(unit, select)));
                            }
                            return super.visitMemberSelect(select, none);
                        }
                    }.scan(new TreePath(getCurrentPath(), argument), null);
                }
            }
            return super.visitAnnotation(annotation, unused);
        }

        /** In a generic class of the workspace, an object of a type argument has the type of the type variable. */
        private void addTypeArguments(TypeMirror type) {
            if (type instanceof DeclaredType declared && sourceTypes.isInSource(declared.asElement())) {
                declared.getTypeArguments().forEach(argument -> treatedAsAnotherType.addAll(typesIn(argument)));
            }
        }

        @Override
        public Void visitParameterizedType(ParameterizedTypeTree type, Void unused) {
            addTypeArguments(compilation.trees.getTypeMirror(getCurrentPath()));
            return super.visitParameterizedType(type, unused);
        }

        @Override
        public Void visitVariable(VariableTree variable, Void unused) {
            Element element = compilation.trees.getElement(getCurrentPath());
            if (element != null) {
                convert(variable.getInitializer(), element.asType());
            }
            return super.visitVariable(variable, unused);
        }

        @Override
        public Void visitAssignment(AssignmentTree assignment, Void unused) {
            if (!(getCurrentPath().getParentPath().getLeaf() instanceof AnnotationTree)) {
                convert(assignment.getExpression(), typeOf(assignment.getVariable()));
            }
            return super.visitAssignment(assignment, unused);
        }

        @Override
        public Void visitTypeCast(TypeCastTree cast, Void unused) {
            convert(cast.getExpression(), typeOf(cast));
            return super.visitTypeCast(cast, unused);
        }

        @Override
        public Void visitNewArray(NewArrayTree array, Void unused) {
            if (array.getInitializers() != null && typeOf(array) instanceof ArrayType type) {
                array.getInitializers().forEach(value -> convert(value, type.getComponentType()));
            }
            return super.visitNewArray(array, unused);
        }

        @Override
        public Void visitConditionalExpression(ConditionalExpressionTree conditional, Void unused) {
            TypeMirror type = typeOf(conditional);
            convert(conditional.getTrueExpression(), type);
            convert(conditional.getFalseExpression(), type);
            return super.visitConditionalExpression(conditional, unused);
        }

        @Override
        public Void visitYield(YieldTree yield, Void unused) {
            for (TreePath path = getCurrentPath(); path != null; path = path.getParentPath()) {
                if (path.getLeaf() instanceof SwitchExpressionTree) {
                    convert(yield.getValue(), compilation.trees.getTypeMirror(path));
                    break;
                }
            }
            return super.visitYield(yield, unused);
        }

        @Override
        public Void visitEnhancedForLoop(EnhancedForLoopTree loop, Void unused) {
            convert(loop.getExpression(), typeOf(loop.getVariable()));
            return super.visitEnhancedForLoop(loop, unused);
        }

        @Override
        public Void visitReturn(ReturnTree statement, Void unused) {
            for (TreePath path = getCurrentPath(); path != null; path = path.getParentPath()) {
                if (path.getLeaf() instanceof LambdaExpressionTree) {
                    convert(statement.getExpression(), resultOfLambda(path));
                    break;
                }
                if (path.getLeaf() instanceof MethodTree) {
                    if (compilation.trees.getElement(path) instanceof ExecutableElement method) {
                        convert(statement.getExpression(), method.getReturnType());
                    }
                    break;
                }
                if (path.getLeaf() instanceof ClassTree) {
                    break;
                }
            }
            return super.visitReturn(statement, unused);
        }

        @Override
        public Void visitLambdaExpression(LambdaExpressionTree lambda, Void unused) {
            if (lambda.getBody() instanceof ExpressionTree value) {
                convert(value, resultOfLambda(getCurrentPath()));
            }
            return super.visitLambdaExpression(lambda, unused);
        }

        private TypeMirror resultOfLambda(TreePath lambda) {
            if (!(compilation.trees.getTypeMirror(lambda) instanceof DeclaredType type)) {
                return null;
            }
            for (ExecutableElement method :
                    ElementFilter.methodsIn(compilation.elements.getAllMembers((TypeElement) type.asElement()))) {
                boolean isOfObject =
                        compilation.elements.getTypeElement("java.lang.Object").getEnclosedElements().stream()
                                .anyMatch(member -> member.getSimpleName().contentEquals(method.getSimpleName()));
                if (method.getModifiers().contains(Modifier.ABSTRACT) && !isOfObject) {
                    return compilation.types.asMemberOf(type, method) instanceof ExecutableType executable
                            ? executable.getReturnType()
                            : null;
                }
            }
            return null;
        }
    }

    private static String withoutPackages(TypeMirror type) {
        return TypeText.withoutPackages(type);
    }
}
