public class Program {
    private static int secret = 5;

    static int /*|*/reveal() throws Exception {
        return Program.class.getDeclaredField("secret").getInt(null);
    }

    public static void main(String[] args) throws Exception {
        if (reveal() != 5) {
            throw new AssertionError();
        }
    }
}
