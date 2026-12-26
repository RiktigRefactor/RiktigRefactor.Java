# Extract Non-capturing Lambda / IIFE

Extract Non-capturing Lambda / IIFE wraps a selected expression, or whole statements of one block, in an immediately-invoked lambda, in the specification's Java form:

## Before

```java
int total = price * qty + 1;
```

## After

```java
int total = ((java.util.function.IntBinaryOperator) (priceArg, qtyArg) -> priceArg * qtyArg).applyAsInt(price, qty) + 1;
```

Every local the selection uses is passed in as a parameter, and so is `this` (as `self`) when it uses instance members.
A Java lambda parameter can't have the name of a local in scope, so parameters are named after the local with an `Arg` suffix.
The functional interface is a `java.util.function` type when one matches the exact parameter and return types without boxing; otherwise, and when the selection throws checked exceptions, a local interface is declared before the enclosing statement, with the method's type variables as its own and a `throws` clause.
A local the statements assign is returned and assigned back; several are returned in a local record.
When the lambda's type brings a warning of `-Xlint:all` of a kind that the code around it does not give, such as for a deprecated or raw type, the declaration of the local around it, or else the enclosing method or field, gets a `@SuppressWarnings` for it, so a build that treats warnings as errors still compiles.

## A selection that returns

A selection may contain `return` when it is the tail of its function: statements directly in the body of a method, constructor or lambda, up to and including the last one.
The function then returns what the lambda returns:

### Before

```java
static int sign(int x) {
    if (x > 0) {
        return 1;
    }
    return -1;
}
```

### After

```java
static int sign(int x) {
    return ((java.util.function.IntUnaryOperator) (xArg) -> { if (xArg > 0) {
        return 1;
    }
    return -1; }).applyAsInt(x);
}
```

In a constructor, or a method or lambda that returns `void`, the call is a statement of its own, the last one.
The lambda's return type is the function's, not one worked out from the returned expressions.
Locals the selection writes are not passed back, because nothing runs after it.
Every path through such a selection returns or throws, because the input compiles: a function that returns a value can't complete normally, and in a `void` function falling off the end of the lambda is the same as falling off the end of the function.

It refuses, for example, when:

- the selection contains `return` and is not the tail of its function, or contains `break`, `continue` or `yield` whose target is outside it;
- the selection returns from a lambda whose return type can't be written, such as an intersection, or can't be told, because its interface inherits abstract methods that return different types;
- it uses `super`, `Outer.this`, or a member of an enclosing instance;
- it assigns an outer local inside a `try`, or the selected expression (not statements) assigns one;
- the expression is a constant expression, a lambda, a method reference, `null`, or an array initializer, or is assigned to;
- a type can't be written, such as an anonymous class type;
- it declares a variable used after it;
- it needs a local interface or record where no statement can hold one, such as a field initializer.

After wrapping, the tool compiles the result and checks that every name binds as before and every expression keeps its type.
