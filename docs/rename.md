# Rename

Rename renames a symbol and every reference to it across the workspace: locals, parameters, fields, methods, classes, interfaces, enums and their constants, and type parameters.
Renaming a method renames every method it must stay in step with: those it overrides, those that override it, and those that implement the same interface method through a common subclass.
Renaming a class renames its constructors.
A single-static-import declaration is renamed when every static member it imports is renamed.

After editing, the tool compiles the result and checks that every name binds to the same declaration as before, and that no method starts or stops overriding another.
It refuses when, for example:

- the new name is not a valid identifier, or is a keyword or restricted identifier such as `var`;
- the method overrides a method outside the workspace, such as `toString`;
- a reference would be captured by another declaration (a local, a lambda parameter, a field of an inner or anonymous class, an inherited member) or a call would pick a different overload;
- the result would not compile, for example because of a conflicting declaration;
- the symbol is a `main` or `native` method, a record component, an annotation element, a public top-level type, or a top-level type that is named after its file and used in another file (the file would need renaming), or a name the runtime looks up, such as `serialVersionUID`;
- the launcher finds the class, or one nested in it, by its name, because it has or inherits a `main` method;
- the JDK finds the class or method by a naming convention: `HelloMBean`, `OrderBeanInfo`, `OrderEditor`, the class of a resource bundle, Swing's `createUI`, and `from(CompositeData)` of an MXBean type;
- the method overrides, or would override, a method that only a newer Java than the project's has, such as `List.getFirst`;
- a serializable lambda or method reference would get another name in its serialized form, so that one serialized before could not be read (`--allow-dynamic-access` accepts this);
- the new name of a member or class contains `$`, which the compiler uses in names it generates, such as `$assertionsDisabled`.

Rename warns when a string literal equals the old name.
