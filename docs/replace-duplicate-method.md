# Replace duplicate method

Replace duplicate method points every reference to a duplicate method at an identical method of the same class, and deletes the duplicate.
The cursor is on the method to keep, and `duplicateAt` (`--duplicate-at`) is a position inside the method to delete.
The duplicate is in the same file unless `duplicateFile` (`--duplicate-file`) says otherwise; both methods must be in the same class.

```java
// Before
static int sumOfSquares(int first, int second) { int a = first * first; int b = second * second; return a + b; }
static int squaresAdded(int left, int right) { int x = left * left; int y = right * right; return x + y; }
// ... squaresAdded(3, 4) ...

// After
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
- a comment, including a documentation comment, inside the duplicate or on the line before it would be deleted with it;
- a retargeted call would select a different overload, or would no longer have access to the kept method.

Not supported: duplicates in different classes, methods with different signatures or modifiers, and overridable methods.
After the change, the tool compiles the result and checks that every name binds as before, with the duplicate's references bound to the kept method.
