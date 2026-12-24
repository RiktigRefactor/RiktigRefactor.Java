public class Program {
    static class Base {
        private String show(int /*|*/count) {
            return "private" + count;
        }

        static String shown() {
            return new Base().show(1);
        }
    }

    interface Shown {
        default String show() {
            return "default";
        }
    }

    static class Item extends Base implements Shown {}

    public static void main(String[] args) {
        Item shown = new Item();
        if (!(shown.show() + Base.shown()).equals("defaultprivate1")) {
            throw new AssertionError();
        }
    }
}
