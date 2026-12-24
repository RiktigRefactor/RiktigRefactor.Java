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

    static class Item extends Base implements Shown {
        @Override
        public String show() {
            return "own";
        }
    }

    public static void main(String[] args) {
        Shown shown = new Item();
        if (!(shown.show() + new Base().label()).equals("ownprivate")) {
            throw new AssertionError();
        }
    }
}
