public class Program {
    static int total(int count) {
        java.util.List<java.util.List<Integer>/*[*//* one *//*]*/> counts = java.util.List.of(java.util.List.of(count));
        return counts.get(0).get(0) + 1;
    }

    public static void main(String[] args) {
        int total = total(3);
        if (total != 4) {
            throw new AssertionError(total);
        }
    }
}
