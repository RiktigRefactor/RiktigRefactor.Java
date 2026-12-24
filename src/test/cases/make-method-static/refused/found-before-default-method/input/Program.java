public class Program {
    static class Base {
        private String /*|*/show() {
            return "private";
        }

        static String shown() {
            return new Base().show();
        }
    }

    interface Shown {
        default String show(Base base) {
            return "default";
        }
    }

    static class Item extends Base implements Shown {}

    public static void main(String[] args) {
        Item shown = new Item();
        if (!(shown.show(new Base()) + Base.shown()).equals("defaultprivate")) {
            throw new AssertionError();
        }
    }
}
