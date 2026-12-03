package io.github.riktigrefactor.java.analysis;

/** Edits that remove an item from a comma-separated list of parameters or arguments. */
public final class ListEdits {
    private ListEdits() {}

    /** An item's range [start, end) in the file. */
    public record Item(int start, int end) {}

    /** The range to delete to remove one item and one comma, or null when a comment lies in it. */
    public static TextEdit remove(String file, String text, java.util.List<Item> items, int index) {
        int start;
        int end;
        if (items.size() == 1) {
            start = items.get(0).start();
            end = items.get(0).end();
        } else if (index + 1 < items.size()) {
            start = items.get(index).start();
            end = items.get(index + 1).start();
        } else {
            start = items.get(index - 1).end();
            end = items.get(index).end();
        }
        String removed = text.substring(start, end);
        if (removed.contains("//") || removed.contains("/*")) {
            return null;
        }
        return new TextEdit(file, start, end, "");
    }
}
