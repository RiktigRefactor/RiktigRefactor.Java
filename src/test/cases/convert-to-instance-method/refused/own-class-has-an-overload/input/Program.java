public class Program {
    static int /*|*/total(Program shop, int quantity) {
        return quantity;
    }

    int total(long quantity) {
        return 7;
    }

    public static void main(String[] args) {
        if (total(new Program(), 2) != 2 || new Program().total(2) != 7) {
            throw new AssertionError();
        }
    }
}
