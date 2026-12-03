public class Program {
    public static void main(String[] args) {
        int base = 10;
        int v = /*[*/base * 2/*]*/ + 1;
        if (v != 21) {
            throw new AssertionError(v);
        }
    }
}
