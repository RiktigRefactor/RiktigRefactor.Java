public class Program {
    private static String /*|*/show() {
        return "static";
    }

    static class Base {}

    interface Shown {
        default String show() {
            return "default";
        }
    }

    static class Item extends Base implements Shown {}

    public static void main(String[] args) {
        Item shown = new Item();
        if (!(shown.show() + show()).equals("defaultstatic")) {
            throw new AssertionError();
        }
    }
}
