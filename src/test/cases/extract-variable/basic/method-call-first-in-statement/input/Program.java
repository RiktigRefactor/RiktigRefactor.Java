public class Program {
    public static void main(String[] args) {
        String text = "  riktig ";
        int doubled = /*[*/text.trim().length()/*]*/ * 2;
        if (doubled != 12) {
            throw new AssertionError(doubled);
        }
    }
}
