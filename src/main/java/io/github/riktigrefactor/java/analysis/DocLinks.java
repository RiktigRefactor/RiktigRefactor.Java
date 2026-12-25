package io.github.riktigrefactor.java.analysis;

import com.sun.source.doctree.DocCommentTree;
import com.sun.source.doctree.DocTree;
import com.sun.source.doctree.IdentifierTree;
import com.sun.source.doctree.ParamTree;
import com.sun.source.doctree.ReferenceTree;
import com.sun.source.doctree.SnippetTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ModuleTree;
import com.sun.source.tree.PackageTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.DocTreePath;
import com.sun.source.util.DocTreePathScanner;
import com.sun.source.util.DocTreeScanner;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import io.github.riktigrefactor.java.Warning;
import io.github.riktigrefactor.java.WarningCodes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;

/**
 * The names in documentation comments that the compiler's own reader of them resolves: those of {@code @link},
 * {@code @linkplain}, {@code @see}, {@code @throws}, {@code @value} and {@code @param}. They are not part of the
 * program, but a build can check them.
 */
public final class DocLinks {
    private static final String NAME = "\\p{javaJavaIdentifierStart}\\p{javaJavaIdentifierPart}*";
    /** Between two parts of a reference there can be the end of a line, and what begins the next one. */
    private static final String GAP = "(?:\\s|\\*)*";

    private static final Pattern TYPE_NAME = Pattern.compile(NAME + "(?:" + GAP + "\\." + GAP + NAME + ")*");
    private static final Pattern MEMBER_NAME = Pattern.compile("#(" + NAME + ")");
    private static final Pattern PARAMETER_TYPE = Pattern.compile("[(,]" + GAP + "(" + TYPE_NAME.pattern() + ")");
    private static final Pattern ONE_NAME = Pattern.compile(NAME);

    private final Compilation compilation;

    public DocLinks(Compilation compilation) {
        this.compilation = compilation;
    }

    /** A reference, and what it is to; null when that is not found. */
    private record Link(String file, int start, int end, DocTreePath path, Element element) {
        private String text(Compilation compilation) {
            return compilation.sources.get(file).substring(start, end);
        }
    }

    // Renaming

    /** What a rename does to the documentation comments. */
    public record Renamed(List<TextEdit> edits, List<Warning> warnings) {}

    /** The edits for every reference to the targets, and a warning for each that can't be edited. */
    public Renamed rename(Set<Element> targets, String oldName, String newName) {
        List<TextEdit> edits = new ArrayList<>();
        List<Warning> warnings = new ArrayList<>();
        BiConsumer<Link, int[]> edit = (link, place) ->
                edits.add(new TextEdit(link.file(), link.start() + place[0], link.start() + place[1], newName));
        for (Link link : linksThatMayName(oldName)) {
            if (link.path().getLeaf() instanceof IdentifierTree) {
                if (targets.contains(link.element())) {
                    edit.accept(link, new int[] {0, link.end() - link.start()});
                }
                continue;
            }
            String text = link.text(compilation);
            Matcher member = MEMBER_NAME.matcher(text);
            boolean namesAMember = member.find();
            if (namesAMember && member.group(1).equals(oldName)) {
                boolean isConstructor = link.element() != null
                        && link.element().getKind() == ElementKind.CONSTRUCTOR
                        && targets.contains(link.element().getEnclosingElement());
                if (isConstructor || targets.contains(link.element())) {
                    edit.accept(link, new int[] {member.start(1), member.end(1)});
                } else if (link.element() == null && canBeMeant(link, text.substring(0, member.start()), targets)) {
                    warnings.add(notUpdated(link, text));
                }
            }
            if (targets.stream().noneMatch(TypeElement.class::isInstance)) {
                continue;
            }
            int endOfType = namesAMember ? member.start() : text.length();
            Matcher type = TYPE_NAME.matcher(text).region(text.indexOf('/') + 1, endOfType);
            if (type.find()) {
                typeNames(link, type.start(), type.group(), targets, oldName)
                        .forEach(place -> edit.accept(link, place));
            }
            Matcher parameter = PARAMETER_TYPE.matcher(text).region(endOfType, text.length());
            while (parameter.find()) {
                typeNames(link, parameter.start(1), parameter.group(1), targets, oldName)
                        .forEach(place -> edit.accept(link, place));
            }
        }
        warnings.addAll(snippetsThatName(oldName, targets));
        return new Renamed(edits, warnings);
    }

    /** Where a dotted name in a reference names one of the types: its last part, or one of those before it. */
    private List<int[]> typeNames(Link link, int start, String dotted, Set<Element> targets, String oldName) {
        List<int[]> places = new ArrayList<>();
        Matcher part = ONE_NAME.matcher(dotted);
        while (part.find()) {
            if (part.group().equals(oldName) && targets.contains(typeNamed(link, dotted.substring(0, part.end())))) {
                places.add(new int[] {start + part.start(), start + part.end()});
            }
        }
        return places;
    }

    private Element typeNamed(Link link, String dotted) {
        ReferenceTree reference =
                compilation.trees.getDocTreeFactory().newReferenceTree(dotted.replaceAll("[\\s*]", ""));
        return compilation.trees.getElement(new DocTreePath(link.path().getParentPath(), reference));
    }

    /** Whether a reference that is not found can be meant for a member of the class of one of the targets. */
    private boolean canBeMeant(Link link, String type, Set<Element> targets) {
        Element owner = type.isBlank() ? enclosingType(link.path().getTreePath()) : typeNamed(link, type);
        return owner instanceof TypeElement declaring
                && compilation.elements.getAllMembers(declaring).stream().anyMatch(targets::contains);
    }

    private Element enclosingType(TreePath path) {
        for (TreePath each = path; each != null; each = each.getParentPath()) {
            if (each.getLeaf() instanceof ClassTree) {
                return compilation.trees.getElement(each);
            }
        }
        return null;
    }

    /** The compiler reads the references in a snippet as text. */
    private List<Warning> snippetsThatName(String oldName, Set<Element> targets) {
        List<Warning> warnings = new ArrayList<>();
        if (targets.stream().allMatch(target -> target.getKind() == ElementKind.PARAMETER)) {
            return warnings;
        }
        Pattern target = Pattern.compile("target\\s*=\\s*[\"']?(?:[^\\s\"']*[#.])?" + Pattern.quote(oldName) + "\\b");
        forEachComment(oldName, (file, path) -> {
            DocCommentTree comment = path.getDocComment();
            new DocTreeScanner<Void, Void>() {
                @Override
                public Void visitSnippet(SnippetTree snippet, Void unused) {
                    CompilationUnitTree unit = path.getTreePath().getCompilationUnit();
                    int start = (int) position(unit, comment, snippet, true);
                    int end = (int) position(unit, comment, snippet, false);
                    if (start >= 0
                            && end >= start
                            && target.matcher(compilation.sources.get(file).substring(start, end))
                                    .find()) {
                        warnings.add(new Warning(
                                WarningCodes.LINK_NOT_UPDATED,
                                "This snippet in a documentation comment links to '" + oldName
                                        + "', and is not updated.",
                                file,
                                start,
                                end));
                    }
                    return null;
                }
            }.scan(comment, null);
        });
        return warnings;
    }

    private static Warning notUpdated(Link link, String text) {
        return new Warning(
                WarningCodes.LINK_NOT_UPDATED,
                "This reference in a documentation comment is not updated, because it does not resolve: '"
                        + text.replaceAll("[\\s*]+", " ") + "'.",
                link.file(),
                link.start(),
                link.end());
    }

    // Checking

    /** A warning for each reference that finds what it is to before the edits, and nothing or something else after. */
    static List<Warning> thatWouldChange(Compilation original, List<TextEdit> edits) {
        Compilation edited = Compilation.analyze(TextEdit.apply(original.sources, edits));
        if (edited == original || !edited.errors.isEmpty()) {
            return List.of();
        }
        Map<String, List<TextEdit>> editsByFile = TextEdit.byFile(edits);
        Bindings before = Bindings.of(original, Map.of());
        Bindings after = Bindings.of(edited, editsByFile);
        Map<Range, Element> elementsAfter = new HashMap<>();
        for (Link link : new DocLinks(edited).linksThatMayName("")) {
            EditMap.Span span = EditMap.of(link.file(), editsByFile).map(link.start(), link.end());
            if (span != null) {
                elementsAfter.put(new Range(span.file(), span.start(), span.end()), link.element());
            }
        }
        List<Warning> warnings = new ArrayList<>();
        for (Link link : new DocLinks(original).linksThatMayName("")) {
            Range range = new Range(link.file(), link.start(), link.end());
            if (link.element() == null || !elementsAfter.containsKey(range)) {
                // It does not resolve as it is, or goes with its comment.
                continue;
            }
            Element now = elementsAfter.get(range);
            if (now == null || !before.elementKey(link.element()).equals(after.elementKey(now))) {
                warnings.add(new Warning(
                        WarningCodes.LINK_NOT_UPDATED,
                        "This reference in a documentation comment would "
                                + (now == null ? "no longer resolve" : "refer to another declaration") + ": '"
                                + link.text(original).replaceAll("[\\s*]+", " ") + "'.",
                        link.file(),
                        link.start(),
                        link.end()));
            }
        }
        return warnings;
    }

    private record Range(String file, long start, long end) {}

    // Reading

    private List<Link> linksThatMayName(String name) {
        List<Link> links = new ArrayList<>();
        forEachComment(name, (file, comment) -> links.addAll(linksIn(file, comment)));
        return links;
    }

    private List<Link> linksIn(String file, DocTreePath comment) {
        List<Link> links = new ArrayList<>();
        CompilationUnitTree unit = comment.getTreePath().getCompilationUnit();
        new DocTreePathScanner<Void, Void>() {
            @Override
            public Void visitReference(ReferenceTree reference, Void unused) {
                add(reference);
                return null;
            }

            @Override
            public Void visitIdentifier(IdentifierTree identifier, Void unused) {
                if (getCurrentPath().getParentPath().getLeaf() instanceof ParamTree) {
                    add(identifier);
                }
                return null;
            }

            private void add(DocTree tree) {
                long start = position(unit, comment.getDocComment(), tree, true);
                long end = position(unit, comment.getDocComment(), tree, false);
                if (start >= 0 && end > start) {
                    links.add(new Link(
                            file,
                            (int) start,
                            (int) end,
                            getCurrentPath(),
                            compilation.trees.getElement(getCurrentPath())));
                }
            }
        }.scan(comment, null);
        return links;
    }

    private long position(CompilationUnitTree unit, DocCommentTree comment, DocTree tree, boolean isStart) {
        var positions = compilation.trees.getSourcePositions();
        return isStart
                ? positions.getStartPosition(unit, comment, tree)
                : positions.getEndPosition(unit, comment, tree);
    }

    private interface OfComment {
        void accept(String file, DocTreePath comment);
    }

    /** The documentation comments of the files that have the name. */
    private void forEachComment(String name, OfComment action) {
        Map<String, CompilationUnitTree> units = new HashMap<>(compilation.unitsByFile);
        units.keySet().removeIf(file -> !compilation.sources.get(file).contains(name));
        units.forEach((file, unit) -> new TreePathScanner<Void, Void>() {
            @Override
            public Void scan(Tree tree, Void unused) {
                if (tree instanceof ClassTree
                        || tree instanceof MethodTree
                        || tree instanceof VariableTree
                        || tree instanceof PackageTree
                        || tree instanceof ModuleTree) {
                    TreePath path = new TreePath(getCurrentPath(), tree);
                    DocCommentTree comment = compilation.trees.getDocCommentTree(path);
                    if (comment != null) {
                        action.accept(file, new DocTreePath(path, comment));
                    }
                }
                return super.scan(tree, unused);
            }
        }.scan(new TreePath(unit), null));
    }
}
