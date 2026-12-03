public class Program {
    public static void main(String[] args) {
        int total = 5;
        /*|*/total = 6;
        total += 1;
        if (total != 7) {
            throw new IllegalStateException();
        }
    }
}
