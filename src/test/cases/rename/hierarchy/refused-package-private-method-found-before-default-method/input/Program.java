import items.Item;

public class Program {
    public static void main(String[] args) {
        if (!new Item().show().equals("default") || !base.Base.labelOf(new Item()).equals("package")) {
            throw new AssertionError();
        }
    }
}
