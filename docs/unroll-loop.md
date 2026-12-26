# Unroll Loop

Unroll Loop replaces a loop whose iterations are known from its header by one block per iteration.
The cursor is on the loop.

## Before

```java
for (int i = 0; i < 3; i++) {
    sum += i;
}
```

## After

```java
{
    int i = 0;
    sum += i;
}
{
    int i = 1;
    sum += i;
}
{
    int i = 2;
    sum += i;
}
```

It supports:

- a counting `for` loop that declares one `int` or `long` counter starting at a literal, compares it with a literal using `<`, `<=` (counting up) or `>`, `>=` (counting down), and updates it with `i++`, `++i`, `i--` or `--i`;
- an enhanced `for` over an array creation with an initializer whose elements are all literals, such as `new String[] {"a", "b"}`.

Each copy sits in its own block that declares a fresh loop variable, so locals declared in the body don't clash.

It refuses (`unsupported-loop`) when:

- the loop is a `while` or `do` loop, or its header has any other shape: a non-literal bound or start, a step other than one, several counters, an array that is not a creation with literal elements;
- the loop never runs, or its counter overflows before the condition is false.

It also refuses when:

- the loop runs more than 10 times (`loop-too-long`);
- the loop has a label (`loop-exit`), or its body has a `break` or `continue` that targets it (`loop-exit`);
- the body assigns the counter (`loop-variable-assigned`);
- the body has a lambda, a method reference, or a local or anonymous class, because each copy would be a different one (`separate-at-each-place`);
- the variable of an enhanced `for` is `final` and of a primitive type or `String`, because each copy's variable would be a compile-time constant (`constant-expression`);
- the array converts its elements to a type other than the loop variable's, as in `for (Object x : new long[] {1})` (`target-typed-expression`);
- the loop is not directly in a block or `case` group, or shares its line with other code (`no-statement-context`);
- the cursor is not on a loop (`not-a-loop`).

After unrolling, the tool compiles the result and checks that every name binds as before.

A comment that the change would delete is dropped, with the warning `comment-lost`.
