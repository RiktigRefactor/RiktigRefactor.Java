public class Program {
    static int field;

    public static void main(String[] args) {
        /*|*/field = 3;
        if (field != 3) {
            throw new IllegalStateException();
        }
    }
}
