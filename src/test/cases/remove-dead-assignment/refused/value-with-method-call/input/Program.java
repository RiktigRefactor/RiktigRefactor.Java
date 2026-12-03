public class Program {
    static java.util.List<String> trace = new java.util.ArrayList<>();

    static int compute() {
        trace.add("computed");
        return 1;
    }

    public static void main(String[] args) {

        /*|*/int unused = compute();
        if (!trace.equals(java.util.List.of("computed"))) {
            throw new IllegalStateException("effect lost: " + trace);
        }
    }
}
