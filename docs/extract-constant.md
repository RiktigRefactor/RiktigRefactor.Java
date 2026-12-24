# Extract Constant

Extract Constant moves a selected number, character, boolean or string literal to a `static final` field at the top of the innermost class that contains it, and names the field in place of the literal:

```java
// Before
int total = qty * 25;

// After (in the class)
static final int PRICE = 25;
// ...
int total = qty * PRICE;
```

Select exactly one literal, and pass the new name with `--new-name`.
A negative number written as `-5` is one literal, so select it with the minus sign.
Only the selected literal is replaced; the same value written elsewhere is left alone, because additional occurrences are not supported yet.
A string constant is declared with the type `java.lang.String`.

It refuses, for example, when:

- the selection is not exactly one literal, or the literal is in an annotation;
- the literal is `null`, which has no type to give a constant;
- the literal is part of a larger expression made only of literals (`2 * 3`), which the compiler may compute once;
- the name is not a valid identifier, or any identifier with that name appears in the workspace;
- the innermost class is an enum, or has no member to put the constant before.

After the change, the tool compiles the result and checks that every name binds as before.
