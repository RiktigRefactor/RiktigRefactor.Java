# Remove dead assignment

Remove dead assignment deletes `x = value;` or `T x = value;` when the local variable `x` is never read anywhere and evaluating the value has no effect.
The cursor goes on the statement.

```java
// Before
int used = 2;
int unused = used + 40;

// After
int used = 2;
```

A value counts as having no effect when it is made only of literals, locals, parentheses, and operators that cannot throw (not `/` or `%`), on primitives or strings.

It refuses, for example, when:

- the cursor is not on an assignment or a variable declaration with an initializer;
- the assigned name is not a local variable (a field, an array element, or a member access);
- the variable is read anywhere, including by `+=` or `++`;
- the statement is a declaration and the variable is assigned elsewhere;
- the value is a method call, object creation, increment, or anything else that may have an effect or throw;
- the statement is not directly in a block or `case` group, such as the body of an `if` without braces;
- the statement contains a comment, which would be deleted.

It does not remove assignments that are dead only because a later assignment overwrites them, and it does not remove the variable's other assignments; run it once per statement.
After deleting, the tool compiles the result and checks that every name binds as before.
