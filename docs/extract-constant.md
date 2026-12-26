# Extract Constant

Extract Constant moves a selected number, character, boolean or string literal to a `static final` field at the top of the innermost class that contains it, and names the field in place of the literal:

## Before

```java
int total = qty * 25;
```

## After (in the class)

```java
static final int PRICE = 25;
// ...
int total = qty * PRICE;
```

Select exactly one literal, and pass the new name with `--new-name`.
A negative number written as `-5` is one literal, so select it with the minus sign.
The same value written elsewhere is left alone, unless you name it with `--also LINE:COLUMN-LINE:COLUMN` or `--also-selection-pattern REGEX`, which may be repeated.
Each such occurrence is a literal in the same file, written the same as the selection.
The constant is then declared in the innermost class that holds every occurrence.
A string constant is declared with the type `java.lang.String`.

It refuses, for example, when:

- the selection is not exactly one literal, or the literal is in an annotation;
- the literal is `null`, which has no type to give a constant;
- the literal is part of a larger expression made only of literals (`2 * 3`), which the compiler may compute once;
- the name is not a valid identifier, or any identifier with that name appears in the workspace;
- the innermost class is an enum, or has no member to put the constant before.

After the change, the tool compiles the result and checks that every name binds as before.
