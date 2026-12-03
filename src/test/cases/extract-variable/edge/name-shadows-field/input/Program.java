public class Program {
    static int bonus = 100;

    static int score() {
        int base = 10;
        return /*[*/base * 2/*]*/ + bonus;
    }

    public static void main(String[] args) {
        if (score() != 120) {
            throw new AssertionError(score());
        }
    }
}
