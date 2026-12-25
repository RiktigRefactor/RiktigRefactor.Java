public class Program {
    static class TestCase {}

    static class PriceTest extends TestCase {
        int price = 3;

        static int testPrice(Program.PriceTest priceTest) {
            return priceTest.price;
        }

        static int run() {
            PriceTest test = new PriceTest();
            return Program.PriceTest.testPrice(test);
        }
    }

    public static void main(String[] args) {
        if (PriceTest.run() != 3) {
            throw new AssertionError();
        }
    }
}
