public class Program {
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static int clamp(Range range, int value) {
        int low = range.low();
        int high = range.high();
        if (value < low) {
            value = low;
        }
        if (value > high) {
            value = high;
        }
        return value;
    }

    record Range(int low, int high) {}

    public static void main(String[] args) {
        check(clamp(new Range(0, 10), -5) == 0, "low");
        check(clamp(new Range(0, 10), 50) == 10, "high");
        check(clamp(new Range(0, 10), 5) == 5, "inside");
    }
}
