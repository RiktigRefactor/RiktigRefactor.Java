package io.github.riktigrefactor.java.changecomment;

import java.util.ArrayList;
import java.util.List;

/** The lines of a text, counted from 0. The last one has no line break, and can be empty. */
record SourceLines(String text, List<Line> all) {
    /** @param end where its line break starts, and {@code next} where the next line does */
    record Line(int start, int end, int next) {}

    static SourceLines of(String text) {
        List<Line> lines = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n' || c == '\r') {
                int next = text.startsWith("\r\n", i) ? i + 2 : i + 1;
                lines.add(new Line(start, i, next));
                start = next;
                i = next - 1;
            }
        }
        lines.add(new Line(start, text.length(), text.length()));
        return new SourceLines(text, lines);
    }

    Line get(int number) {
        return all.get(number);
    }

    int last() {
        return all.size() - 1;
    }

    /** The number of the line that holds the offset. */
    int at(int offset) {
        int low = 0;
        int high = last();
        while (low < high) {
            int middle = (low + high + 1) / 2;
            if (all.get(middle).start() <= offset) {
                low = middle;
            } else {
                high = middle - 1;
            }
        }
        return low;
    }

    String textOf(int number) {
        return text.substring(get(number).start(), get(number).end());
    }

    boolean isBlank(int number) {
        return textOf(number).isBlank();
    }

    boolean isBlank(int start, int end) {
        return text.substring(start, end).isBlank();
    }

    /** The line break of the line, or that of the file when it has none. */
    String breakOf(int number) {
        Line line = get(number).next() > get(number).end() ? get(number) : get(0);
        return line.next() == line.end() ? "\n" : text.substring(line.end(), line.next());
    }
}
