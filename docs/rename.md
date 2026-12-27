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

## What may read a name

Code that is not in the workspace can find a class or member by its name, or read the name and write it somewhere, such as into JSON.
The tool does not know libraries or frameworks.
Instead it refuses with `name-may-be-read` whenever such code may get hold of the class, unless it is known to read no names:

- The declaration, its class, or a member of its class has an annotation that is kept until run time.
  Known to be harmless are those of `java.lang`, such as `@Override`, and those that only checking tools read, such as `@Nullable`.
- Its class extends or implements a type of a library, or of the JDK.
  Known to be harmless are the types in [`HarmlessPlatform`](../src/main/java/io/github/riktigrefactor/java/analysis/HarmlessPlatform.java), such as `Comparable`, `Runnable`, `List` and exceptions.
- A library gets the class or an object of it, as an argument or in a type such as `List<Order>`.
  The same types of the JDK are harmless here, so `List.add`, `String.valueOf` and `stream()` don't count.
  An object that code uses as an `Object`, or through a type variable, counts as given to any library that gets one.
- Such a class has fields or methods with the type of the declaration's class, or extends it.

The names of locals and type parameters can't be read, and those of parameters only when the build passes `-parameters`.

Two options accept this, each with the warning `framework-may-use`:

- `--allow-annotation-access`: annotations are no reason to refuse.
- `--allow-library-access`: libraries that get the class are no reason to refuse.

`--allow-dynamic-access` is both, and also accepts strings and files that spell the name.

The preconditions, in short, are allow-lists: the kinds of declaration that can be renamed, the annotations and the types of the JDK that are known to read no names, and nothing else.
The names that the language and the virtual machine look up themselves, such as `main` and `readObject`, are complete lists from their specifications.

What the tool does not see: a library that finds classes by searching the class path; an exception that a library catches; and names made at run time (`Class.forName(prefix + kind)`), which are a [limitation](https://github.com/RiktigRefactor/riktigrefactor.spec/blob/main/limitations.md#reflection-and-dynamic-access).
