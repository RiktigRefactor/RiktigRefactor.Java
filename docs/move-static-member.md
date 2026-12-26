# Move Static Member

Move Static Member moves a static method or field to another class or record in the workspace, named by its qualified name (`--target shop.Pricing`, or `Program.Pricing` for a nested class), and rewrites every reference to name the target.
Names in the moved declaration that resolved through the source's scope are qualified with the source (`Pricing.RATE`), nested types are qualified, and the target's file gains imports the declaration needs.
Every file that names the target or the source gets an import for it too, or its full name where an import would take the name of another class.
The member's documentation comment moves along, and so do other comments directly above it or at the end of its last line; its lines are indented for their new place.
Warnings that the source class suppressed for it, with `@SuppressWarnings` or by being `@Deprecated`, and that the target does not, are suppressed on the member.
A reference in the documentation that no longer resolves there gets the warning `link-not-updated`.
Single-static-import declarations are updated; other unqualified uses are qualified with the target.

It refuses when using the member would initialize classes at a different time (the source's or target's static initialization, or that of a supertype, may have observable effects), for a field whose initializer is not a constant, when a reference goes through an expression with effects (`make().rate()`), when something would become inaccessible, for `main`, `synchronized` and `native` methods, fields declared together with others, and when the move would change which member any reference binds to.
Interfaces and enums as targets are not supported yet.
