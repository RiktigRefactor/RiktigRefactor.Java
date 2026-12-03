public class Program {
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static int /*|*/clamp(int low, int value, int high) {
        if (value < low) {
            value = low;
        }
        if (value > high) {
            value = high;
        }
        return value;
    }

    public static void main(String[] args) {
        check(clamp(0, -5, 10) == 0, "low");
        check(clamp(0, 50, 10) == 10, "high");
        check(clamp(0, 5, 10) == 5, "inside");
    }
}
