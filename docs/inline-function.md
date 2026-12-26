# Inline Function

Inline Function replaces a call of a static method with the method's body.
The arguments are assigned to new locals named after the parameters, the statements before the final `return` run before the call's statement, and the returned expression takes the call's place.
An argument that is a local of the caller with the name and type of the parameter needs no new local, when neither the body nor another argument assigns it.
The method's definition stays, and other calls are not changed.

## Before

```java
static int sum(int a, int b) { return a + b; }
// ...
int result = sum(3, 4) * 2;
```

## After

```java
int a = 3;
int b = 4;
int result = (a + b) * 2;
```

A call of a `void` method must be a statement of its own; the body is put in a block in its place.
The cursor goes on the name of the call.

It refuses, for example, when:

- the method is not static, is generic, is `synchronized`, has varargs, or has no body in the workspace;
- the body returns before its end, creates a lambda, a method reference, or a class, declares a class, or contains a text block;
- the returned expression's type differs from the method's return type, or it is a lambda, a method reference, a conditional, or a `switch` expression;
- with the returned value in the call's place, a string expression or the initializer of a `final` variable would become a compile-time constant;
- a parameter or local of the body has a name that the calling method already uses for something else;
- the body uses a name of its own class that is not visible, or might mean something else, at the call (such as a private field when the call is in another class);
- the call would initialize the method's class, or a supertype, and that may have observable effects;
- the call is qualified by an expression rather than a type;
- evaluating the body before the call's statement could be observed: something with an effect is evaluated earlier in the statement, or the call is in a loop condition, on the right of `&&` or `||`, or in a branch of a conditional;
- the call is not in a block, or a void call is not a statement of its own.

Not supported: inlining every call at once (`inlineAll`), and choosing other names for the new locals (`newLocalNames`).

After the change, the tool compiles the result and checks that every name binds as before and every expression keeps its type.
