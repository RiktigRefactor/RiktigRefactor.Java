public class Program {
    static int n = 0;

    static void run(boolean flag) {
        if (!flag) {
            return;
        }
        n++;
    }

    public static void main(String[] args) {
        run(true);
    }
}
