# Remove Unused Import

Remove Unused Import deletes the import declaration at the cursor when nothing depends on it:

## Before

```java
import java.util.ArrayList;
import lib.Util;
```

## After

```java
import java.util.ArrayList;
```

The cursor goes anywhere on the import line.
It works for single-type imports, on-demand (wildcard) imports and static imports, and removes the whole line when nothing else is on it.

It refuses when:

- the cursor is not on an import declaration;
- a documentation comment may refer to what the import names, such as a `{@link Util}`, because the link would stop resolving;
- the import is in use: after removing it, the program does not compile, or a name would bind to a different declaration or have a different type, as when the import picks one of two classes of the same name made available by wildcard imports.

After deleting, the tool compiles the result and checks that every name binds as before.
