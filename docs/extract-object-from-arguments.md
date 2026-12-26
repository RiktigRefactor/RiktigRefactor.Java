# Extract Object from Arguments

Extract Object from Arguments groups some parameters of a method into a new nested record.
The cursor is on the method's name, and the options name the parameters to group, the record type, and the new parameter.

## Before

```java
static int area(int scale, int width, int height) {
    return scale * width * height;
}
// call: area(2, 3, 4)
```

## After

```java
static int area(int scale, Size size) {
    int width = size.width();
    int height = size.height();
    return scale * width * height;
}

record Size(int width, int height) {}
// call: area(2, new Size(3, 4))
```

The record is declared right after the method, with the method's access modifier, and the record parameter takes the place of the first grouped parameter.
The method's body starts by assigning each component to a local of the old parameter's name, so the body, including assignments to a grouped parameter and lambdas capturing it, is unchanged.
Every call, in any file of the workspace, builds the record from its grouped arguments; a call outside the declaring class names the record as `Outer.Size`.
Grouped parameters need not be next to each other, as long as each argument between them cannot depend on a later grouped argument (see below).

`--parameter-name` is optional; by default the parameter is named after the type, with a lowercase first letter.

It refuses, for example, when:

- the method is overridden, overrides another method, or has no body;
- the method is named `main` or has a name that the runtime looks up, such as `readResolve`;
- the method is used other than by calling it, such as through a method reference;
- the method has a varargs parameter, or a grouped parameter has an annotation of the workspace, or one of the JDK that is not harmless; those of libraries move to the record;
- a grouped parameter's type uses a type variable;
- the record name is already used anywhere in the workspace, or the parameter name is already used in the method;
- in a call, an argument between non-adjacent grouped ones may depend on a later grouped argument (such as an effectful call), because building the record moves that argument's evaluation after it;
- the first statement of the body shares its line with the opening brace.

Not supported: records with a different layout (such as a class), generic records, grouping into an existing type, and choosing where the record is declared.
After the change, the tool compiles the result and checks that every name binds as before.
