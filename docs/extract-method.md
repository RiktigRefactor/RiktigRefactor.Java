# Extract Method

Extract Method moves a selected expression, or whole statements of one block, into a new private method, and replaces the selection with a call of it, in the specification's Java form:

**Before**:

```java
int total = price * qty + 1;
```

**After**:

```java
int total = subtotal(price, qty) + 1;
...
private static int subtotal(int price, int qty) {
    return price * qty;
}
```

It is [Extract Non-capturing Lambda / IIFE](extract-iife.md) with a name and a new home, and it shares that refactoring's analysis of the selection.
Every local the selection uses is passed in as a parameter with the local's own name, in the order the selection first uses them.
A local the statements assign is returned and assigned back; several are returned in a `private record` named after the method (`SubtotalResult`), declared after it.

A selection that is the tail of its method, constructor or lambda may contain `return`, as [in Extract IIFE](extract-iife.md#a-selection-that-returns).
The call is then `return total(price, qty);`, or `total(price, qty);` where the function returns no value, and the new method returns what the function returns:

**Before**:

```java
static int sign(int x) {
    if (x > 0) {
        return 1;
    }
    return -1;
}
```

**After**:

```java
static int sign(int x) {
    return signOf(x);
}

private static int signOf(int x) {
    if (x > 0) {
        return 1;
    }
    return -1;
}
```

The method is declared after the enclosing method, in the innermost class that contains the selection.
It is `private static`, or a `private` instance method when the selection uses `this`, `super`, an instance member (also one of an enclosing instance), or creates an inner class.
A selection in an instance method that declares an anonymous or local class becomes an instance method too, so the class keeps its enclosing instance.
Type variables of the enclosing method that the selection mentions become the new method's own, and so do those of the class when the method is static; the call then names them (`Order.<T>subtotal(...)`).
The `throws` clause lists the checked exceptions the selection can throw.
The method suppresses the warnings that the enclosing method, or a local declaration around the selection, suppresses with `@SuppressWarnings`, and the deprecation warnings when the enclosing method is `@Deprecated`, so a build that treats warnings as errors still compiles.
It also suppresses a warning of `-Xlint:all` that only the new signature brings, such as for a parameter of a deprecated or raw type, when the enclosing method gives none of that kind.
Types are written without their packages when those names mean the same types at the new place, and fully qualified otherwise.

It refuses, for example, when:

- the selection is not in the body of a method or constructor of a top-level or member class, enum or record: a field initializer, an initializer block, an explicit constructor call or a statement before it, an interface, an anonymous class or a local class;
- the new name is not an identifier, is one the runtime or the launcher looks up (`main`, `readObject`, `finalize`), or contains `$`;
- the new name, or the name of the result record, is written anywhere in the file, is a member that a class of the file or a subclass in the workspace declares or inherits, or comes from a static import;
- the enclosing method has an annotation of the JDK other than `@Override`, `@Deprecated`, `@SuppressWarnings` and `@SafeVarargs`;
- the selection assigns a `final` field, uses a class declared in the enclosing method, or uses `Outer.this`;
- the selection uses a local that is a constant variable (`final String s = "a";`), which a parameter would not be;
- anything Extract Non-capturing Lambda / IIFE refuses for the selection itself: a `return` that does not end the function, a `break` or `continue` that leaves it, a declaration used after it, an assignment inside a `try` that is read afterwards, a constant expression, a type that can't be written.

It warns (`framework-may-use`) when the new signature repeats a type annotation (`List<@NonNull String>`), except for those that only checking tools read.
An annotation on the enclosing method stays there and gives no warning, because the method's name and signature do not change.

It warns (`name-in-string`) when a string literal in the workspace spells the new name, because reflection could look the method up by it.

After the change, the tool compiles the result and checks that every name binds as before, that the call reaches the new method, that the new name is written nowhere else, and that the types in the new method's signature are the types the selection had, or, for its return type after a `return`, the function's.
See [hazards.md](hazards.md) for its answer to each hazard of the specification.
