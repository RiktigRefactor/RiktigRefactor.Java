public class Program {
    static class TestCase {}

    static class PriceTest extends TestCase {
        int price = 3;

        int /*|*/testPrice() {
            return price;
        }

        static int run() {
            PriceTest test = new PriceTest();
            return test.testPrice();
        }
    }

    public static void main(String[] args) {
        if (PriceTest.run() != 3) {
            throw new AssertionError();
        }
    }
}
