public class Program {
    static class Shop {
        static final StringBuilder LOG = new StringBuilder();

        static {
            LOG.append("initialized");
        }

        int base = 3;

        static int /*|*/total(Shop shop) {
            return shop.base;
        }
    }

    static class SmallShop extends Shop {}

    public static void main(String[] args) {
        if (Shop.total(new SmallShop()) != 3 || !Shop.LOG.toString().equals("initialized")) {
            throw new AssertionError();
        }
    }
}
