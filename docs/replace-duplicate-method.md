# Replace Duplicate Method

Replace Duplicate Method points every reference to a duplicate method at an identical method of the same class, and deletes the duplicate.
The cursor (`--at`) is on the duplicate to delete, and `--keep-at` is a position inside the method to keep.
The method to keep is in the same file unless `--keep-file` says otherwise; both methods must be in the same class.

## Before

```java
static int sumOfSquares(int first, int second) { int a = first * first; int b = second * second; return a + b; }
static int squaresAdded(int left, int right) { int x = left * left; int y = right * right; return x + y; }
// ... squaresAdded(3, 4) ...
```

## After

```java
static int sumOfSquares(int first, int second) { int a = first * first; int b = second * second; return a + b; }
// ... sumOfSquares(3, 4) ...
```

The methods are identical when their signatures (types, return type, type parameters, thrown types) and modifiers are the same and their bodies have the same structure, with every name replaced by what it binds to.
Parameter and local names may differ, and a recursive call counts as a call of the method itself.
Calls, qualified calls, and method references in any file of the workspace are retargeted.

It refuses, for example, when:

- the methods are in different classes;
- a method is `main`, `abstract` or `native`, or overrides or is overridden by another method;
- the signatures, modifiers or `synchronized` differ, or the bodies differ, including when the same text binds to a different field or local;
- a body declares a class (local or anonymous), which is not compared;
- a method has an annotation of the workspace or the JDK that is not harmless, or another [role](https://github.com/RiktigRefactor/riktigrefactor.spec/blob/main/correctness-and-refusal-principles.md#members-with-a-role);
- a retargeted call would select a different overload, or would no longer have access to the kept method.

Comments inside the duplicate, and right above it, are deleted with it, with the warning `comment-lost`.

Not supported: duplicates in different classes, methods with different signatures or modifiers, and overridable methods.
After the change, the tool compiles the result and checks that every name binds as before, with the duplicate's references bound to the kept method.
