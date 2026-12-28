# Convert Static Method to Instance Method

The inverse of Make Method Static: a static method becomes an instance method of the class of the parameter named by `--receiver`, which becomes `this`, and every call `Pricing.total(order, 3)` becomes `order.total(3)`.
The method moves to the end of that class; names that resolved through the old class's scope are qualified, and it is `final` when the class has subclasses.
A method whose class is already the receiver's stays where it is, so this undoes Make Method Static; members that the body reads through the receiver are written with `this`.
Warnings that the old class suppressed for a method that moves, with `@SuppressWarnings` or by being `@Deprecated`, and that the new class does not, are suppressed on the method.

It refuses when a receiver argument may be null (the instance call would throw before the body), when an argument written before the receiver may depend on it, when the class, a supertype or a subtype already has a method with that name (or the name is one of `Object`'s, `main`, or one the runtime looks up, such as `readResolve`), when the receiver is varargs, assigned, or used in a nested class, when the static initialization of the old class or the receiver's class may have observable effects, for `synchronized` methods, for method references whose receiver isn't the first parameter, and for static imports of the method.
Generic methods and generic target classes are not supported yet.
