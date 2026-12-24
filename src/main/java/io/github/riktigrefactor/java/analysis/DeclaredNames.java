package io.github.riktigrefactor.java.analysis;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.lang.model.element.Modifier;

/** The types and members that some files declare, told from their syntax alone; not those inside methods. */
public record DeclaredNames(Set<Type> types, Set<Member> members) {
    /** @param qualifiedName with dots; {@code binaryName} has {@code $} before the name of a nested type */
    public record Type(String simpleName, String qualifiedName, String binaryName) {
        /** The names that text can have for it. */
        public List<String> names() {
            return binaryName.equals(qualifiedName) ? List.of(qualifiedName) : List.of(binaryName, qualifiedName);
        }
    }

    /** @param shape the parameters and what else decides whether a use of the member still works */
    public record Member(Type owner, String name, String shape, boolean isPrivate) {}

    public static DeclaredNames of(Map<String, String> sources) {
        DeclaredNames names = new DeclaredNames(new LinkedHashSet<>(), new LinkedHashSet<>());
        for (CompilationUnitTree unit : Compilation.parse(sources)) {
            String prefix = unit.getPackageName() == null ? "" : unit.getPackageName() + ".";
            for (Tree declaration : unit.getTypeDecls()) {
                if (declaration instanceof ClassTree type) {
                    names.add(type, prefix, prefix);
                }
            }
        }
        return names;
    }

    private void add(ClassTree tree, String qualifiedPrefix, String binaryPrefix) {
        String simpleName = tree.getSimpleName().toString();
        Type type = new Type(simpleName, qualifiedPrefix + simpleName, binaryPrefix + simpleName);
        types.add(type);
        for (Tree member : tree.getMembers()) {
            switch (member) {
                case ClassTree nested -> add(nested, type.qualifiedName() + ".", type.binaryName() + "$");
                case MethodTree method -> {
                    Set<Modifier> flags = method.getModifiers().getFlags();
                    String parameters = method.getParameters().stream()
                            .map(parameter -> String.valueOf(parameter.getType()))
                            .collect(Collectors.joining(",", "(", ")"));
                    String shape = parameters + (flags.contains(Modifier.STATIC) ? " static" : "");
                    members.add(new Member(type, method.getName().toString(), shape, flags.contains(Modifier.PRIVATE)));
                }
                case VariableTree field ->
                    members.add(new Member(
                            type,
                            field.getName().toString(),
                            "",
                            field.getModifiers().getFlags().contains(Modifier.PRIVATE)));
                default -> {}
            }
        }
    }

    /** What these declare and the others do not; a type that is gone stands for its members too. */
    public DeclaredNames without(DeclaredNames others) {
        Set<Type> lostTypes = new LinkedHashSet<>(types);
        lostTypes.removeAll(others.types);
        Set<Member> lostMembers = new LinkedHashSet<>(members);
        lostMembers.removeAll(others.members);
        lostMembers.removeIf(member -> lostTypes.contains(member.owner()));
        return new DeclaredNames(lostTypes, lostMembers);
    }

    public DeclaredNames withoutMembers() {
        return new DeclaredNames(types, Set.of());
    }
}
