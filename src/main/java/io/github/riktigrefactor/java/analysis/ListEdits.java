package io.github.riktigrefactor.java.analysis;

/** Edits that remove an item from a comma-separated list of parameters or arguments. */
public final class ListEdits {
    private ListEdits() {}

    /** An item's range [start, end) in the file. */
    public record Item(int start, int end) {}

    /** The range to delete to remove one item and one comma. */
    public static TextEdit remove(String file, java.util.List<Item> items, int index) {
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
        return new TextEdit(file, start, end, "");
    }
}
