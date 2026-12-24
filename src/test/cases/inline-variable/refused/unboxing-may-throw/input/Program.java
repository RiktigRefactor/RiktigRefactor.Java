public class Program {
    static int check(Integer boxed, boolean use) {
        int /*|*/negated = -boxed;
        return use ? negated : 0;
    }

    public static void main(String[] args) {
        try {
            check(null, false);
        } catch (NullPointerException e) {
            return;
        }
        throw new AssertionError();
    }
}
