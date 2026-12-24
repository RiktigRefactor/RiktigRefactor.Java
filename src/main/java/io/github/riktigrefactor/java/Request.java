package io.github.riktigrefactor.java;

import java.util.Map;

/**
 * A request of the specification's request-and-result-protocol.md.
 *
 * @param location the place to act on, or null when the caller gave none.
 * @param options the options by their names in the protocol. A flag is a Boolean, a list of names a List of Strings,
 *     and a further location a {@link Location}.
 */
public record Request(String refactoring, String workspace, Location location, Map<String, Object> options) {
    /** A 1-based line and column, where columns count Unicode scalar values. */
    public record Position(int line, int column) {}

    /** Each part may be null: a location may be given by a position, a selection pattern, or both. */
    public record Location(String file, Position start, Position end, String selectionPattern) {}
}
