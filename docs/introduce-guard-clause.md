# Introduce Guard Clause

Introduce Guard Clause turns an `if` that ends a void method, constructor or loop body into an early exit followed by the old body:

## Before

```java
if (polite) {
    greet();
    welcome();
}
```

## After

```java
if (!polite) {
    return;
}
greet();
welcome();
```

In a loop body, the early exit is `continue;` instead of `return;`.
The cursor goes on the `if`.
A compound condition is wrapped in parentheses when negated, such as `!(a > 0 && b > 0)`, and the negation is not simplified further.
A pattern variable from `instanceof` stays in scope after a negated `if` that exits, so its uses in the body keep working.

It refuses when:

- the `if` has an `else` branch, or its body is empty;
- statements follow the `if` in its block, because leaving early would skip them;
- the block is not the body of a void method, a constructor, or a `for`, enhanced `for`, `while` or `do` loop (for example a non-void method, a lambda, or a nested block);
- the `if` is not directly in a block (such as the braceless body of a loop or an `else if`), or shares its line with other code;
- the body contains a text block, because re-indenting could change it;
- the result would not compile or a name would bind differently.

Not supported: converting an `if` that is followed by other statements, one with an `else`, one in a non-void method or lambda, one inside a `switch` case or `try`, and the opposite direction.
A comment between the parts of the `if` is dropped, with the warning `comment-lost`.

After the change, the tool compiles the result and checks that every name binds as before.
