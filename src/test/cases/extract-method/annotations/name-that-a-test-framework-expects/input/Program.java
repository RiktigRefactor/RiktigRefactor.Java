public class Program {
    static int total(int count) {
        return /*[*/count * 2/*]*/ + 1;
    }

    public static void main(String[] args) {
        if (total(2) != 5) {
            throw new AssertionError();
        }
    }
}
