# Return from Each Branch

Return from Each Branch replaces `x = value;` at the end of each branch of an `if` / `else if` / `else` chain with `return value;`, when `return x;` follows the chain, and deletes that final `return x;`.
The cursor is on the `if` statement.

## Before

```java
int result = 0;
if (flag) {
    result = 1;
} else {
    result = 2;
}
return result;
```

## After

```java
int result = 0;
if (flag) {
    return 1;
} else {
    return 2;
}
```

A branch that ends with `return` or `throw` is left alone.
Earlier assignments stay, including ones a branch still reads; follow up with Inline Variable or Remove Dead Assignment to remove them.

It refuses when:

- the cursor is not on an `if` directly followed by `return name;` where `name` is a local variable;
- any `if` in the chain has no `else`;
- a branch does not end with a plain assignment to the variable (a compound assignment such as `+=` does not count), a `return`, or a `throw`;
- the variable's type is not the method's return type, because the conversion of the value could change;
- the `if` is inside a `try` with a `finally` block, which could read the variable.

After rewriting, the tool compiles the result and checks that every name binds as before.
