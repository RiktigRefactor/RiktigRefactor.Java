public class Program {


    static void check(boolean holds) {
        if (!holds) {
            throw new AssertionError();
        }
    }

    public static void main(String[] args) {
        int sum = 0;
        for (int i = 0; /*[*/i * i < 20/*]*/; i++) {
            sum += i;
        }
        check(sum == 10);
    }
}
