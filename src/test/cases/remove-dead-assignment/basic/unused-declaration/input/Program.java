public class Program {
    public static void main(String[] args) {
        int used = 2;
        /*|*/int unused = used + 40;
        if (used != 2) {
            throw new IllegalStateException();
        }
    }
}
