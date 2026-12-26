# Inline Variable

Inline Variable replaces every use of a local variable with its initializer and deletes the declaration.
The cursor is on the variable's name, at its declaration or at a use.

## Before

```java
int base = 2 + 3;
int scaled = base * 4;
```

## After

```java
int scaled = (2 + 3) * 4;
```

The initializer must be a literal, or an expression of literals and locals that are never reassigned, combined with operators that cannot throw (arithmetic other than `/` and `%`, comparison, logical and bitwise operators, parentheses).
Evaluating such an expression at each use gives the same value as evaluating it once.
An initializer that is not a plain literal or name is wrapped in parentheses at each use.

It refuses, for example, when:

- the variable is assigned more than once, or has no initializer;
- the initializer is a method call, object creation, field access, array access, cast, conditional, lambda, `null`, or any expression with an effect or that can throw, including `/` and `%`;
- the initializer is a string concatenation that is not a constant, because each evaluation creates another object;
- the variable's type differs from the initializer's type (`byte b = 1;`), because uses would convert differently;
- with the value in its place, a string expression or the initializer of a `final` variable would become a compile-time constant (`int one = 1; String s = "a" + one;`), which changes the identity of strings;
- the variable is never used;
- the declaration declares several variables, is not directly in a block (such as a `for` initializer);
- the cursor is on something that is not a local variable (fields and parameters are not supported).

Not supported: inlining a field or a parameter, inlining only some uses, and inlining a variable whose initializer has effects when it is used exactly once.

After inlining, the tool compiles the result and checks that every name binds as before and every expression keeps its type.

A comment that the change would delete is dropped, with the warning `comment-lost`.
