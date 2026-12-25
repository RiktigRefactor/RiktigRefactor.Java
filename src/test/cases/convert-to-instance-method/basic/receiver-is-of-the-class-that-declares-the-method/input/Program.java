public class Program {
    int base = 3;

    /** The price of a quantity. */
    static int /*|*/total(Program shop, int quantity) {
        return quantity == 0 ? 0 : shop.base + total(shop, quantity - 1) + offset();
    }

    static int offset() {
        return 1;
    }

    int twice() {
        return total(this, 2) * 2;
    }

    public static void main(String[] args) {
        Program shop = new Program();
        if (Program.total(shop, 2) != 8 || shop.twice() != 16) {
            throw new AssertionError();
        }
    }
}
