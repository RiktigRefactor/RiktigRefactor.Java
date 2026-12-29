package io.github.riktigrefactor.java;

import io.github.riktigrefactor.java.changecomment.ChangeComment;
import io.github.riktigrefactor.java.converttoinstance.ConvertToInstanceMethod;
import io.github.riktigrefactor.java.extractconstant.ExtractConstant;
import io.github.riktigrefactor.java.extractiife.ExtractIife;
import io.github.riktigrefactor.java.extractmethod.ExtractMethod;
import io.github.riktigrefactor.java.extractobject.ExtractObjectFromArguments;
import io.github.riktigrefactor.java.extractvariable.ExtractVariable;
import io.github.riktigrefactor.java.inlinefunction.InlineFunction;
import io.github.riktigrefactor.java.inlinevariable.InlineVariable;
import io.github.riktigrefactor.java.introduceguardclause.IntroduceGuardClause;
import io.github.riktigrefactor.java.makestatic.MakeMethodStatic;
import io.github.riktigrefactor.java.movestatic.MoveStaticMember;
import io.github.riktigrefactor.java.removedeadassignment.RemoveDeadAssignment;
import io.github.riktigrefactor.java.removeunusedimport.RemoveUnusedImport;
import io.github.riktigrefactor.java.rename.Rename;
import io.github.riktigrefactor.java.replaceduplicate.ReplaceDuplicateMethod;
import io.github.riktigrefactor.java.replaceparameter.ReplaceParameterWithValue;
import io.github.riktigrefactor.java.returnfromeachbranch.ReturnFromEachBranch;
import io.github.riktigrefactor.java.unrollloop.UnrollLoop;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** The one list of the refactorings of this tool, with what a request for each of them takes. */
public enum Refactoring {
    RENAME(
            "rename",
            LocationKind.CURSOR,
            "Renames a symbol and every reference to it across the workspace.",
            "Use it when a name is wrong, vague or abbreviated; a search and replace also changes strings and other"
                    + " symbols, and misses overrides.",
            "The location is the identifier of the symbol: its declaration or a reference.",
            "The workspace compiles, the symbol is declared in it, and the new name changes no binding or overriding.",
            List.of("conflicting-declaration", "binding-would-change", "overrides-external", "dynamic-access"),
            List.of(
                    Option.newName("The new name."),
                    Option.flag(
                            "allowDynamicAccess",
                            "Rename although reflection, or a string or file that spells the name, may find the"
                                    + " declaration by its name; ask the user first."))),
    EXTRACT_IIFE(
            "extract-iife",
            LocationKind.RANGE,
            "Wraps an expression or whole statements in an immediately-invoked lambda.",
            "Use it to see what a block of a long method reads and writes before deciding where it belongs.",
            "The range is exactly one expression, or whole statements of one block.",
            "No jump leaves the selection, and no declaration in it is used after it.",
            List.of("invalid-selection", "non-local-control-flow", "declaration-escapes", "constant-expression"),
            List.of()),
    EXTRACT_METHOD(
            "extract-method",
            LocationKind.RANGE,
            "Moves an expression or whole statements into a new private method, and calls it there.",
            "Use it when a part of a method does one thing that you can name.",
            "The range is exactly one expression, or whole statements of one block.",
            "No jump leaves the selection, its types can be written, and the new name is unused.",
            List.of("invalid-selection", "non-local-control-flow", "declaration-escapes", "conflicting-declaration"),
            List.of(Option.newName("The name of the new method."))),
    MOVE_STATIC_MEMBER(
            "move-static-member",
            LocationKind.CURSOR,
            "Moves a static method or field to another class or record, and rewrites every reference.",
            "Use it when a member is used more by another type than by its own.",
            "The location is the name of the member.",
            "The member is static, the target is in the workspace, and static initialization is not moved.",
            List.of("not-static", "target-not-found", "inaccessible", "static-initialization"),
            List.of(Option.text("target", "The qualified name of the class or record to move to.", true))),
    CONVERT_TO_INSTANCE_METHOD(
            "convert-to-instance-method",
            LocationKind.CURSOR,
            "Makes a static method an instance method of the class of one of its parameters.",
            "Use it when a static method works mostly on one of its parameters.",
            "The location is the name of the method.",
            "The receiver parameter's class is in the workspace, and every call passes a non-null receiver.",
            List.of("receiver-may-be-null", "invalid-receiver", "name-in-hierarchy", "evaluation-order"),
            List.of(Option.text("receiver", "The parameter that becomes this.", true))),
    MAKE_METHOD_STATIC(
            "make-method-static",
            LocationKind.CURSOR,
            "Makes an instance method static, taking its receiver as the first parameter.",
            "Use it when a method is to move, or is hard to test because its object is hard to create.",
            "The location is the method's name, in the declaration or in a call.",
            "The method is not dispatched dynamically, and every call has a non-null receiver.",
            List.of("dynamic-dispatch", "receiver-may-be-null", "bound-method-reference", "already-static"),
            List.of(Option.text("receiverName", "The name of the new receiver parameter.", false))),
    EXTRACT_CONSTANT(
            "extract-constant",
            LocationKind.RANGE,
            "Moves a literal to a new static final field.",
            "Use it when a literal has a meaning that its value does not tell. Only the copies that you name are"
                    + " replaced too.",
            "The range is exactly one number, character, boolean or string literal.",
            "The new name is used nowhere in the workspace.",
            List.of("invalid-selection", "constant-expression", "conflicting-declaration", "target-not-supported"),
            List.of(
                    Option.newName("The name of the new constant."),
                    Option.additionalOccurrences(
                            "More occurrences of the same literal to replace with the constant."))),
    REMOVE_UNUSED_IMPORT(
            "remove-unused-import",
            LocationKind.CURSOR,
            "Deletes an import that nothing depends on.",
            "Use it to clean up after other changes.",
            "The location is on the import's line, such as its import keyword.",
            "Without the import, the program compiles and every name means the same.",
            List.of("import-in-use", "import-used-in-documentation"),
            List.of()),
    RETURN_FROM_EACH_BRANCH(
            "return-from-each-branch",
            LocationKind.CURSOR,
            "Replaces an assignment at the end of each branch with a return.",
            "Use it when each branch only sets a variable that is returned right after.",
            "The location is the if keyword of the chain.",
            "Every if has an else, return x; follows, and each branch ends by assigning x.",
            List.of("invalid-selection", "target-typed-expression", "evaluation-order"),
            List.of()),
    EXTRACT_VARIABLE(
            "extract-variable",
            LocationKind.RANGE,
            "Assigns an expression to a new local before its statement, and uses the local in its place.",
            "Use it when an expression takes thought to read. Only the copies that you name are replaced too.",
            "The range is exactly one expression.",
            "Evaluating the expression first cannot be observed.",
            List.of("evaluation-order", "constant-expression", "no-statement-context", "conflicting-declaration"),
            List.of(
                    Option.newName("The name of the new variable."),
                    Option.additionalOccurrences(
                            "More places that are written like the selection, and have the same value, to replace with"
                                    + " the variable."))),
    INLINE_VARIABLE(
            "inline-variable",
            LocationKind.CURSOR,
            "Replaces the uses of a local with its initializer.",
            "Use it when the name says no more than the expression.",
            "The location is the variable's name, in its declaration or in a use.",
            "The initializer is made of literals and never-reassigned locals, and cannot throw.",
            List.of("evaluation-order", "not-effectively-final", "constant-expression", "no-uses"),
            List.of()),
    REMOVE_DEAD_ASSIGNMENT(
            "remove-dead-assignment",
            LocationKind.CURSOR,
            "Deletes an assignment or declaration of a local that is never read.",
            "Use it to remove code that does nothing.",
            "The location is the variable's name in the statement to delete.",
            "The local is never read, and the assigned value has no effect and cannot throw.",
            List.of("variable-is-read", "evaluation-order", "invalid-selection"),
            List.of()),
    INTRODUCE_GUARD_CLAUSE(
            "introduce-guard-clause",
            LocationKind.CURSOR,
            "Un-nests an if that ends a void method, constructor or loop body by leaving early.",
            "Use it to flatten nested conditions.",
            "The location is the if keyword.",
            "The if has no else, and no statement follows it.",
            List.of("invalid-selection", "no-statement-context", "text-block-would-change"),
            List.of()),
    UNROLL_LOOP(
            "unroll-loop",
            LocationKind.CURSOR,
            "Replaces a loop over literals with one block for each iteration.",
            "Use it when a few passes of a loop are treated differently.",
            "The location is the for keyword of the loop.",
            "The loop runs 1 to 10 times over literals, and its body has no break or continue for it.",
            List.of("unsupported-loop", "loop-too-long", "loop-exit", "separate-at-each-place"),
            List.of()),
    REPLACE_PARAMETER_WITH_VALUE(
            "replace-parameter-with-value",
            LocationKind.CURSOR,
            "Removes a parameter that every call passes the same literal, and makes it a local.",
            "Use it when the parameter offers a choice that nobody makes.",
            "The location is the name of the parameter.",
            "Every call is in the workspace and passes the same literal.",
            List.of("different-values", "not-a-literal", "no-calls", "dynamic-dispatch"),
            List.of()),
    REPLACE_DUPLICATE_METHOD(
            "replace-duplicate-method",
            LocationKind.CURSOR,
            "Deletes a duplicate method, and makes its references use an identical one.",
            "Use it when two methods are the same but for names, comments and layout.",
            "The location is the name of the duplicate, which is deleted; keep is the name of the method to keep.",
            "Both methods are in one class, and their bodies are the same once names are bound.",
            List.of("not-equivalent", "binding-would-change", "target-not-supported"),
            List.of(new Option("keep", OptionType.LOCATION, "The method to keep.", true))),
    INLINE_FUNCTION(
            "inline-function",
            LocationKind.CURSOR,
            "Replaces a call of a static method with its body.",
            "Use it when the body says as much as the name, or one call needs its own version of the code.",
            "The location is the method's name in the call.",
            "The method is static and simple, and its names mean the same at the call.",
            List.of("not-static", "not-simple-body", "no-statement-context", "conflicting-declaration"),
            List.of()),
    EXTRACT_OBJECT_FROM_ARGUMENTS(
            "extract-object-from-arguments",
            LocationKind.CURSOR,
            "Groups parameters of a method into a new nested record, and updates every call.",
            "Use it when the same parameters travel together.",
            "The location is the name of the method.",
            "Every use of the method is a call in the workspace, and it overrides nothing.",
            List.of("unfollowable-reference", "dynamic-dispatch", "evaluation-order", "conflicting-declaration"),
            List.of(
                    new Option("parameters", OptionType.NAMES, "The parameters to group.", true),
                    Option.text("typeName", "The name of the new record.", true),
                    Option.text(
                            "parameterName", "The name of the new parameter; by default typeName as a local.", false))),
    CHANGE_COMMENT(
            "change-comment",
            LocationKind.RANGE,
            "Replaces a comment with another one, and proves that the program stays the same.",
            "Use it when a comment is wrong, stale or unclear. The tool does not check that the new text is true.",
            "The range is exactly one block comment, or all the line comments on consecutive lines in one column.",
            "The compiler reads the same code before and after, and neither comment is one that it reads itself.",
            List.of("not-one-whole-comment", "new-text-not-one-comment", "comment-read-by-language"),
            List.of(Option.text(
                    "newText",
                    "The new comment with its delimiters, such as `// Sorted by date.`, on one line or several.",
                    true))),
    REMOVE_COMMENT(
            "remove-comment",
            LocationKind.RANGE,
            "Deletes a comment, and proves that the program stays the same.",
            "Use it when a comment says only what the code says. To keep a part of it, use change-comment.",
            "The range is exactly one block comment, or all the line comments on consecutive lines in one column.",
            "The compiler reads the same code before and after, and the comment is not one that it reads itself.",
            List.of("not-one-whole-comment", "comment-read-by-language"),
            List.of());

    /** What a location of a refactoring marks. */
    public enum LocationKind {
        CURSOR,
        RANGE
    }

    /** The type of the value of an option in a request. */
    public enum OptionType {
        TEXT,
        FLAG,
        NAMES,
        LOCATION,
        LOCATIONS
    }

    /** An option in a request, by its name in the protocol. */
    public record Option(String name, OptionType type, String description, boolean required) {
        static Option text(String name, String description, boolean required) {
            return new Option(name, OptionType.TEXT, description, required);
        }

        static Option newName(String description) {
            return text("newName", description, true);
        }

        static Option additionalOccurrences(String description) {
            return new Option(ADDITIONAL_OCCURRENCES, OptionType.LOCATIONS, description, false);
        }

        static Option flag(String name, String description) {
            return new Option(name, OptionType.FLAG, description, false);
        }
    }

    public static final String EXPERIMENTAL = "experimental";
    public static final String ADDITIONAL_OCCURRENCES = "additionalOccurrences";

    private final String commandName;
    private final LocationKind locationKind;
    private final String summary;
    private final String whenToUse;
    private final String location;
    private final String preconditions;
    private final List<String> commonRefusals;
    private final List<Option> options;

    Refactoring(
            String commandName,
            LocationKind locationKind,
            String summary,
            String whenToUse,
            String location,
            String preconditions,
            List<String> commonRefusals,
            List<Option> ownOptions) {
        this.commandName = commandName;
        this.locationKind = locationKind;
        this.summary = summary;
        this.whenToUse = whenToUse;
        this.location = location;
        this.preconditions = preconditions;
        this.commonRefusals = commonRefusals;
        List<Option> all = new ArrayList<>(ownOptions);
        all.add(Option.flag(EXPERIMENTAL, "Run a refactoring that is experimental, as every one here is."));
        // Rename changes names by design, so it has no such option.
        if (!"rename".equals(commandName)) {
            all.add(Option.flag("allowCallerInfoChanges", "Changes nothing: Java has no caller information."));
        }
        this.options = List.copyOf(all);
    }

    /** The name in the specification's list, such as {@code extract-method}. */
    public String commandName() {
        return commandName;
    }

    public LocationKind locationKind() {
        return locationKind;
    }

    public String summary() {
        return summary;
    }

    /** What an agent needs to choose and call the refactoring. */
    public String description() {
        return "Experimental, needs options.experimental: true. " + summary + " " + whenToUse + " " + location + " "
                + preconditions + " Common refusal codes: " + String.join(", ", commonRefusals) + ".";
    }

    /** Every option that a request for this refactoring takes. */
    public List<Option> options() {
        return options;
    }

    /** The refactoring with this name, or null. */
    public static Refactoring named(String commandName) {
        return Stream.of(values())
                .filter(refactoring -> refactoring.commandName.equals(commandName))
                .findFirst()
                .orElse(null);
    }

    /** Runs on options that are checked against {@link #options()}. */
    @SuppressWarnings("unchecked")
    Outcome run(
            Map<String, String> sources,
            String file,
            int start,
            int end,
            Map<String, Object> options,
            String keepFile,
            int keepStart,
            List<Place> additionalOccurrences) {
        String newName = (String) options.get("newName");
        return switch (this) {
            case RENAME ->
                Rename.run(sources, file, start, newName, Boolean.TRUE.equals(options.get("allowDynamicAccess")));
            case EXTRACT_IIFE -> ExtractIife.run(sources, file, start, end);
            case EXTRACT_METHOD -> ExtractMethod.run(sources, file, start, end, newName);
            case MOVE_STATIC_MEMBER -> MoveStaticMember.run(sources, file, start, (String) options.get("target"));
            case CONVERT_TO_INSTANCE_METHOD ->
                ConvertToInstanceMethod.run(sources, file, start, (String) options.get("receiver"));
            case MAKE_METHOD_STATIC -> MakeMethodStatic.run(sources, file, start, (String) options.get("receiverName"));
            case EXTRACT_CONSTANT -> ExtractConstant.run(sources, file, start, end, newName, additionalOccurrences);
            case REMOVE_UNUSED_IMPORT -> RemoveUnusedImport.run(sources, file, start);
            case RETURN_FROM_EACH_BRANCH -> ReturnFromEachBranch.run(sources, file, start);
            case EXTRACT_VARIABLE -> ExtractVariable.run(sources, file, start, end, newName, additionalOccurrences);
            case INLINE_VARIABLE -> InlineVariable.run(sources, file, start);
            case REMOVE_DEAD_ASSIGNMENT -> RemoveDeadAssignment.run(sources, file, start);
            case INTRODUCE_GUARD_CLAUSE -> IntroduceGuardClause.run(sources, file, start);
            case UNROLL_LOOP -> UnrollLoop.run(sources, file, start);
            case REPLACE_PARAMETER_WITH_VALUE -> ReplaceParameterWithValue.run(sources, file, start);
            // The method that stays comes first, and the one that is deleted second.
            case REPLACE_DUPLICATE_METHOD -> ReplaceDuplicateMethod.run(sources, keepFile, keepStart, file, start);
            case INLINE_FUNCTION -> InlineFunction.run(sources, file, start);
            case EXTRACT_OBJECT_FROM_ARGUMENTS ->
                ExtractObjectFromArguments.run(
                        sources,
                        file,
                        start,
                        (List<String>) options.get("parameters"),
                        (String) options.get("typeName"),
                        (String) options.get("parameterName"));
            case CHANGE_COMMENT -> ChangeComment.run(sources, file, start, end, (String) options.get("newText"));
            case REMOVE_COMMENT -> ChangeComment.run(sources, file, start, end, null);
        };
    }
}
