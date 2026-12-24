import java.util.ArrayList;

public class Program {
    interface Counted {
        default int /*|*/count() {
            return -1;
        }
    }

    static class Bag extends ArrayList<String> implements Counted {}

    public static void main(String[] args) {
        Counted bag = new Bag();
        if (bag.count() != -1) {
            throw new AssertionError();
        }
    }
}
