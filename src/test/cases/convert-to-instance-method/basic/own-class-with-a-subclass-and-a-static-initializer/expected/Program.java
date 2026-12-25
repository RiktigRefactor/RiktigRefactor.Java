public class Program {
    static class Shop {
        static final StringBuilder LOG = new StringBuilder();

        static {
            LOG.append("initialized");
        }

        int base = 3;

        final int total() {
            return this.base;
        }
    }

    static class SmallShop extends Shop {}

    public static void main(String[] args) {
        if (new SmallShop().total() != 3 || !Shop.LOG.toString().equals("initialized")) {
            throw new AssertionError();
        }
    }
}
