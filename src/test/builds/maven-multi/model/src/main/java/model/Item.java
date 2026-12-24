package model;

public class Item {
    public int weight() {
        return Limits.SMALLEST + 2;
    }

    protected int size() {
        return 1;
    }
}
