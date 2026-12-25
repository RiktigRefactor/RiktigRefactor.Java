public class Program {
    int base = 3;

    /** The price of a quantity. */
    int total(int quantity) {
        return quantity == 0 ? 0 : this.base + this.total(quantity - 1) + offset();
    }

    static int offset() {
        return 1;
    }

    int twice() {
        return this.total(2) * 2;
    }

    public static void main(String[] args) {
        Program shop = new Program();
        if (shop.total(2) != 8 || shop.twice() != 16) {
            throw new AssertionError();
        }
    }
}
