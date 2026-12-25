package io.github.riktigrefactor.java;

import io.github.riktigrefactor.java.analysis.Lexer;
import io.github.riktigrefactor.java.analysis.Token;
import io.github.riktigrefactor.java.protocol.SourceText;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * The {@code selectionPattern} of a location (the specification's request-and-result-protocol.md
 * #checking-the-location and #locating-by-pattern). Offsets are into the file as it is; the pattern sees every line
 * break as {@code \n}.
 */
final class SelectionPatterns {
    /** A place in a file that a pattern found or accepted, or why it did not. */
    record Result(int start, int end, Outcome refused) {
        static Result refused(String code, String message, String file, int start, int end, String suggestion) {
            return new Result(start, end, Outcome.refuse(code, message, file, start, end, suggestion));
        }
    }

    private static final int MOST_PLACES_LISTED = 10;

    private final String file;
    private final String text;
    private final String normalized;
    private final int[] originalOffsets;

    private SelectionPatterns(String file, String text) {
        this.file = file;
        this.text = text;
        StringBuilder lines = new StringBuilder(text.length());
        int[] offsets = new int[text.length() + 1];
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            offsets[lines.length()] = i;
            if (c == '\r') {
                lines.append('\n');
                if (i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
            } else {
                lines.append(c);
            }
        }
        offsets[lines.length()] = text.length();
        this.normalized = lines.toString();
        this.originalOffsets = offsets;
    }

    /** Checks the pattern against a location that is given by positions; a cursor has {@code start == end}. */
    static Result check(String regex, String file, String text, int start, int end, boolean cursor) {
        SelectionPatterns patterns = new SelectionPatterns(file, text);
        try {
            Pattern pattern = compile(regex);
            int groups = pattern.matcher("").groupCount();
            if (groups > 1) {
                return patterns.invalid("has more than one capturing group", start, end);
            }
            int from = start;
            int to = end;
            if (cursor) {
                Token token = patterns.tokenAt(start);
                if (token == null || token.kind() != Token.Kind.IDENTIFIER) {
                    return patterns.mismatch(pattern, groups, start, start, cursor);
                }
                from = token.start();
                to = token.end();
            }
            return patterns.matchesExactly(pattern, groups, from, to)
                    ? new Result(start, end, null)
                    : patterns.mismatch(pattern, groups, from, to, cursor);
        } catch (PatternSyntaxException e) {
            return patterns.invalid("is not a valid regular expression: " + e.getDescription(), start, end);
        } catch (StackOverflowError e) {
            return patterns.invalid("is too complex to match against this file", start, end);
        }
    }

    /** Finds the location that the pattern's capturing group describes; a cursor is at its start. */
    static Result locate(String regex, String file, String text, boolean cursor) {
        SelectionPatterns patterns = new SelectionPatterns(file, text);
        try {
            Pattern pattern = compile(regex);
            if (pattern.matcher("").groupCount() != 1) {
                return patterns.invalid(
                        "needs exactly one capturing group when no position is given, around the thing to act on",
                        0,
                        0);
            }
            List<int[]> places = patterns.places(pattern, 1);
            if (places.isEmpty()) {
                return Result.refused(
                        RefusalCodes.PATTERN_NOT_FOUND,
                        "The selection pattern matches nowhere in " + file + ".",
                        file,
                        0,
                        0,
                        "Write the pattern for the code as it is in the file now.");
            }
            if (places.size() > 1) {
                return Result.refused(
                        RefusalCodes.PATTERN_AMBIGUOUS,
                        "The selection pattern matches " + places.size() + " places in " + file + ": "
                                + patterns.describe(places) + ".",
                        file,
                        places.getFirst()[0],
                        places.getFirst()[1],
                        "Add surrounding code to the pattern, outside its group, until it matches once.");
            }
            int start = places.getFirst()[0];
            int end = places.getFirst()[1];
            if (!cursor) {
                return new Result(start, end, null);
            }
            Token token = patterns.tokenAt(start);
            if (token == null
                    || token.kind() != Token.Kind.IDENTIFIER
                    || token.start() != start
                    || token.end() != end) {
                return Result.refused(
                        RefusalCodes.SELECTION_PATTERN_MISMATCH,
                        "The group of the selection pattern matches `" + text.substring(start, end)
                                + "`, which is not one whole identifier or keyword.",
                        file,
                        start,
                        end,
                        "Put the group around the whole identifier or keyword to act on.");
            }
            return new Result(start, start, null);
        } catch (PatternSyntaxException e) {
            return patterns.invalid("is not a valid regular expression: " + e.getDescription(), 0, 0);
        } catch (StackOverflowError e) {
            return patterns.invalid("is too complex to match against this file", 0, 0);
        }
    }

    private static Pattern compile(String regex) {
        return Pattern.compile(regex, Pattern.DOTALL | Pattern.MULTILINE | Pattern.UNIX_LINES);
    }

    private Token tokenAt(int offset) {
        return Lexer.tokenize(text).stream()
                .filter(token -> token.start() <= offset && offset < token.end())
                .findFirst()
                .orElse(null);
    }

    private boolean matchesExactly(Pattern pattern, int groups, int start, int end) {
        if (groups == 1) {
            return places(pattern, 1).stream().anyMatch(place -> place[0] == start && place[1] == end)
                    || overlappingPlaces(pattern).stream().anyMatch(place -> place[0] == start && place[1] == end);
        }
        Matcher matcher = pattern.matcher(normalized)
                .region(normalizedOffset(start), normalizedOffset(end))
                .useTransparentBounds(true)
                .useAnchoringBounds(false);
        return matcher.matches();
    }

    /** What a left-to-right scan finds, without overlaps: the whole match, or the group where it takes part. */
    private List<int[]> places(Pattern pattern, int group) {
        List<int[]> places = new ArrayList<>();
        Matcher matcher = pattern.matcher(normalized);
        while (matcher.find()) {
            if (matcher.start(group) >= 0) {
                places.add(new int[] {originalOffsets[matcher.start(group)], originalOffsets[matcher.end(group)]});
            }
        }
        return places;
    }

    /** The places of the group in the matches that start anywhere, so that one match does not hide another. */
    private List<int[]> overlappingPlaces(Pattern pattern) {
        List<int[]> places = new ArrayList<>();
        Matcher matcher = pattern.matcher(normalized);
        for (int from = 0; from <= normalized.length() && matcher.find(from); from = matcher.start() + 1) {
            if (matcher.start(1) >= 0) {
                places.add(new int[] {originalOffsets[matcher.start(1)], originalOffsets[matcher.end(1)]});
            }
        }
        return places;
    }

    private int normalizedOffset(int originalOffset) {
        int offset = 0;
        while (offset < normalized.length() && originalOffsets[offset] < originalOffset) {
            offset++;
        }
        return offset;
    }

    private Result mismatch(Pattern pattern, int groups, int start, int end, boolean cursor) {
        List<int[]> places = places(pattern, groups);
        String actual = start == end
                ? (cursor ? "no identifier or keyword" : "nothing")
                : "`" + text.substring(start, end) + "`";
        return Result.refused(
                RefusalCodes.SELECTION_PATTERN_MISMATCH,
                "The selection pattern does not match the location, which holds " + actual + ". "
                        + (places.isEmpty()
                                ? "It matches nowhere in the file."
                                : "It matches at " + describe(places) + "."),
                file,
                start,
                end,
                "Correct the line and column, or leave them out.");
    }

    private Result invalid(String problem, int start, int end) {
        return Result.refused(
                RefusalCodes.INVALID_SELECTION_PATTERN,
                "The selection pattern " + problem + ".",
                file,
                start,
                end,
                "Use one capturing group around the target, and (?:...) for any other group.");
    }

    private String describe(List<int[]> places) {
        List<String> described = places.stream()
                .limit(MOST_PLACES_LISTED)
                .map(place -> {
                    SourceText.Position position = SourceText.position(text, place[0]);
                    return position.line() + ":" + position.column();
                })
                .toList();
        return String.join(", ", described) + (places.size() > MOST_PLACES_LISTED ? " and more" : "");
    }
}
