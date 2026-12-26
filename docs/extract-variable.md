# Extract Variable

Extract Variable assigns a selected expression to a new local variable, declared in a statement inserted immediately before the statement that contains the expression, and uses the variable in the expression's place:

## Before

```java
return price * qty + shipping;
```

## After

```java
int subtotal = price * qty;
return subtotal + shipping;
```

The variable's type is the expression's type, written with simple names, such as `Set<String>`.
A type that is not imported gets an import, unless another class has that name in the file; then the full name is written, such as `java.util.Set<String>`.
The new statement evaluates the expression before everything else in its statement, so the tool accepts the selection only when that cannot be observed: nothing is evaluated before it in its statement, or everything evaluated before it has no effect and is not assigned in the statement, or the selection is a plain local, parameter or literal that nothing in the statement assigns.

It refuses, for example, when:

- the selection is not exactly one expression (such as `b + c` out of `a + b + c`), does not denote a value (a type name, the method name of a call, a call to a `void` method), or is assigned to;
- the expression is a constant expression, a lambda, a method reference, a `switch` expression, `null`, or an array initializer;
- something evaluated earlier in the statement may have an effect, such as a call before the selection, a call as the receiver or an earlier argument, or the left side of a compound assignment that the statement writes;
- the selection is the right operand of `&&` or `||`, or in a branch of `?:`, so it might not be evaluated;
- the selection is in a lambda body that is an expression, a loop condition, a loop body, or a `switch` arm, where it may be evaluated several times or not at all;
- no statement can go before it: the `else if` condition, a field initializer, the one-line body of an `if`, a statement that shares its line with other code, a constructor call, or one declarator of several in a declaration;
- the name is not a valid identifier, or already appears anywhere in the enclosing method (a conservative check that also catches a method or field with that name used there, and a field the new variable would shadow);
- the expression's type can't be written, such as an anonymous class type.

After the edit, the tool compiles the result and checks that every name binds as before.

`--also LINE:COLUMN-LINE:COLUMN` or `--also-selection-pattern REGEX`, which may be repeated, names another occurrence to replace with the variable.
It must be written the same as the selection, and be in the selection's statement or a later one of its block, outside lambdas and classes.
It must also give the same value there: the selection is the name of a local that is not assigned from the statement on, or a primitive expression of such locals, literals, constants and operators.

Not supported: `allowFewerEvaluations`.
