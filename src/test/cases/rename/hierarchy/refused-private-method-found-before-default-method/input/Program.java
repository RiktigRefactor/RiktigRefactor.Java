public class Program {
    static class Base {
        private String /*|*/label() {
            return "private";
        }
    }

    interface Shown {
        default String show() {
            return "default";
        }
    }

    static class Item extends Base implements Shown {}

    public static void main(String[] args) {
        Shown shown = new Item();
        String all = new Item().show() + shown.show() + new Base().label();
        if (!all.equals("defaultdefaultprivate")) {
            throw new AssertionError(all);
        }
    }
}
