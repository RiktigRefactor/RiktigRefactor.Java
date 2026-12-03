public class Program {
    static int n = 0;

    static void run(boolean flag) {
        n++; /*|*/if (flag) {
            n++;
        }
    }

    public static void main(String[] args) {
        run(true);
    }
}
