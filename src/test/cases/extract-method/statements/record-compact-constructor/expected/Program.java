public class Program {
    record Distance(int meters) {
        Distance {
            meters = absolute(meters);
        }

        private static int absolute(int meters) {
            if (meters < 0) {
                meters = -meters;
            }
            return meters;
        }
    }

    public static void main(String[] args) {
        int meters = new Distance(-2).meters();
        if (meters != 2) {
            throw new AssertionError(meters);
        }
    }
}
