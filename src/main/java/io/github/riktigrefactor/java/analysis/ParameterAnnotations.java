package io.github.riktigrefactor.java.analysis;

import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import io.github.riktigrefactor.java.Outcome;
import io.github.riktigrefactor.java.RefusalCodes;
import io.github.riktigrefactor.java.Warning;
import io.github.riktigrefactor.java.WarningCodes;
import java.lang.annotation.ElementType;
import java.lang.annotation.Target;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.lang.model.element.Element;

/** The annotations of a parameter that a refactoring turns into something else. */
public final class ParameterAnnotations {
    private final Compilation compilation;
    private final CompilationUnitTree unit;
    private final String file;
    private final TreePath method;
    private final VariableTree parameter;

    /** @param method the path of the method that declares the parameter */
    public ParameterAnnotations(Compilation compilation, TreePath method, VariableTree parameter) {
        this.compilation = compilation;
        this.unit = method.getCompilationUnit();
        this.file = compilation.fileOfUnit.get(unit);
        this.method = method;
        this.parameter = parameter;
    }

    private Element typeOf(AnnotationTree annotation) {
        return compilation.trees.getElement(TreePath.getPath(method, annotation.getAnnotationType()));
    }

    private List<? extends AnnotationTree> all() {
        return parameter.getModifiers().getAnnotations();
    }

    /** The refusal when code of the program or the JDK may read one of them, or null. */
    public Outcome refusal() {
        for (AnnotationTree annotation : all()) {
            Element type = typeOf(annotation);
            if (type == null || !Roles.isHarmless(type) && !Libraries.isOfALibrary(compilation, type)) {
                return Outcome.refuse(
                        RefusalCodes.UNKNOWN_ANNOTATION,
                        "The parameter '" + parameter.getName() + "' is annotated with "
                                + textOf(annotation).lines().findFirst().orElse("")
                                + ", which code of the program or the JDK may read.",
                        file,
                        (int) compilation.start(unit, annotation),
                        (int) compilation.end(unit, annotation));
            }
        }
        return null;
    }

    /** A warning for each that a framework could read. */
    public List<Warning> warnings() {
        List<Warning> warnings = new ArrayList<>();
        for (AnnotationTree annotation : all()) {
            Element type = typeOf(annotation);
            if (!Roles.isHarmless(type) && Libraries.isForAFramework(compilation, type)) {
                warnings.add(new Warning(
                        WarningCodes.FRAMEWORK_MAY_USE,
                        "The framework that reads the annotation @" + type.getSimpleName()
                                + " could be using the parameter '" + parameter.getName()
                                + "', which the method no longer has.",
                        file,
                        (int) compilation.start(unit, parameter),
                        (int) compilation.end(unit, parameter)));
            }
        }
        return warnings;
    }

    private String textOf(AnnotationTree annotation) {
        return text((int) compilation.start(unit, annotation), (int) compilation.end(unit, annotation));
    }

    private String text(int start, int end) {
        return compilation.sources.get(file).substring(start, end);
    }

    /** All of them, each with a space after it: a record component can have what a parameter can. */
    public String forARecordComponent() {
        return all().stream().map(annotation -> textOf(annotation) + " ").collect(Collectors.joining());
    }

    /** The declaration of a local in place of the parameter, without the annotations that a local can't have. */
    public String declarationOfALocal() {
        StringBuilder declaration = new StringBuilder();
        int copied = (int) compilation.start(unit, parameter);
        for (AnnotationTree annotation : all()) {
            if (!canBeOnALocal(typeOf(annotation))) {
                declaration.append(text(copied, (int) compilation.start(unit, annotation)));
                copied = (int) compilation.end(unit, annotation);
                while (Character.isWhitespace(compilation.sources.get(file).charAt(copied))) {
                    copied++;
                }
            }
        }
        return declaration
                .append(text(copied, (int) compilation.end(unit, parameter)))
                .toString();
    }

    private static boolean canBeOnALocal(Element annotation) {
        Target target = annotation.getAnnotation(Target.class);
        return target == null
                || Stream.of(target.value())
                        .anyMatch(place -> place == ElementType.LOCAL_VARIABLE || place == ElementType.TYPE_USE);
    }
}
