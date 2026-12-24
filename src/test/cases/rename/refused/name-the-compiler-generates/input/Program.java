public class Program {
    static boolean /*|*/checked;

    public static void main(String[] args) {
        assert checked = true;
        if (!checked) {
            throw new AssertionError();
        }
    }
}
