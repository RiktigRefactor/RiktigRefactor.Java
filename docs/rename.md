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

Reflection can find a class or member by its name, or read the name and write it somewhere.
Rename refuses with `dynamic-access` where the code shows that it may:

- A string that is given to a lookup of the JDK spells the old or the new name, such as `getMethod("total")`.
- A string anywhere in the workspace has the full name of the class, such as `"app.Main$Handler"` in an array, a `Map.of` or a `switch`, wherever it goes from there.
  For a member, one string has the full name of its class, and the same or another one the name of the member.
  Excepted is a string that is written directly in a call that only shows or compares text, such as `println`, `equals`, a call of a logger and the message of an exception; [`Texts`](../src/main/java/io/github/riktigrefactor/java/analysis/Texts.java) lists them, one by one.
- Reflection gets the class, or an object of it: `Order.class.getDeclaredMethods()`, `Introspector.getBeanInfo(Order.class)`, or a class that extends a type of `java.beans`.
  Any method or type of the JDK counts, unless it is known to read no names; [`HarmlessPlatform`](../src/main/java/io/github/riktigrefactor/java/analysis/HarmlessPlatform.java) lists those, such as `List`, `String.valueOf` and `Thread`.
- An enum constant may be found by a name that is not spelled: `Color.valueOf(text)`.
- A file that is not Java names the declaration.

`--allow-dynamic-access` accepts these, with a warning.

Where reflection gets an object or class that the code does not tell, as in `object.getClass().getFields()` for a parameter of type `Object`, Rename only warns, if the object may be one of the renamed class.

A name that is put together at run time is a [limitation](https://github.com/RiktigRefactor/riktigrefactor.spec/blob/main/limitations.md#reflection-and-dynamic-access): no string in the code has it.
Rename accepts renaming `Handler` here, without the warning `string-matches-name`, and `forName` then throws `ClassNotFoundException`:

```java
String name = new StringBuilder("app.Main$").append("Hand").append("ler").toString();
Class.forName(name);
```

The same goes for `"xapp.Main$Handler".substring(1)` and `String.format("app.Main$%s", kind)`.

What libraries and frameworks do with names is a [limitation](https://github.com/RiktigRefactor/riktigrefactor.spec/blob/main/limitations.md#reflection-and-dynamic-access), and no reason to refuse.
A renamed declaration that has an annotation of a library gets the warning `framework-may-use`.

The kinds of declaration that can be renamed, and the types of the JDK that are known to read no names, are allow-lists.
The names that the language and the virtual machine look up themselves, such as `main` and `readObject`, are complete lists from their specifications.
The names of locals and type parameters can't be read, and those of parameters only when the build passes `-parameters`.
