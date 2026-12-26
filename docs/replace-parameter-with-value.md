# Replace Parameter with Value

Replace Parameter with Value removes a parameter that every call of the method passes the same literal for.
The arguments are deleted from all calls, and the parameter becomes a local variable of the same name, assigned the literal at the start of the body.

## Before

```java
static String greet(String greeting, String name) {
    return greeting + ", " + name;
}
// ... greet("Hello", "Ann") ... greet("Hello", "Bo")
```

## After

```java
static String greet(String name) {
    String greeting = "Hello";
    return greeting + ", " + name;
}
// ... greet("Ann") ... greet("Bo")
```

Put the cursor on the parameter, in its declaration or in a use.
Calls in other files and recursive calls are updated too, and a body that assigns the parameter keeps working because the new local is not final.

It refuses, for example, when:

- the cursor is not on a parameter of a method, or the method has no body in the workspace;
- the method has a varargs parameter, or the parameter has an annotation of the workspace, or one of the JDK that is not harmless;
- the parameter is `final` and of a primitive type or `String`, because the new local would be a compile-time constant;
- the method overrides, or is overridden by, another method;
- the method is named `main` or has a name that the runtime looks up, such as `readResolve`;
- the method is used other than by calling it, such as through a method reference;
- the method has no calls;
- a call passes anything other than a literal (a leading `-` or `+` is fine), such as a variable or an expression;
- the calls pass different literals, or the same text with different types;
- the new signature would collide with an existing method, or the new local with an existing name;
- the new signature would override, or be overridden by, another method, such as `toString(int)` becoming `toString()`;

Not supported: constants, `static final` fields or other constant expressions as arguments, parameters of constructors, lambdas, and interface or abstract methods.

After editing, the tool compiles the result and checks that every name binds as before.

A comment that the change would delete is dropped, with the warning `comment-lost`.
