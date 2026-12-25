public class Program {
    static void add(StringBuilder log, String text) {
        log.append(text);
        int length = log.length();
        log.append(length);
    }

    public static void main(String[] args) {
        StringBuilder log = new StringBuilder();
        /*|*/add(log, "a");
        if (!log.toString().equals("a1")) {
            throw new AssertionError(log);
        }
    }
}
