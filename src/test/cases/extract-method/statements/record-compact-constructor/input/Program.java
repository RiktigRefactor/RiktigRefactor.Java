public class Program {
    record Distance(int meters) {
        Distance {
            /*[*/if (meters < 0) {
                meters = -meters;
            }/*]*/
        }
    }

    public static void main(String[] args) {
        int meters = new Distance(-2).meters();
        if (meters != 2) {
            throw new AssertionError(meters);
        }
    }
}
