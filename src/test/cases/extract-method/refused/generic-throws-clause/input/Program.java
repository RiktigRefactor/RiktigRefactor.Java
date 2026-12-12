public class Program {
    interface Task<E extends Exception> {
        int run() throws E;
    }

    static <E extends Exception> int twice(Task<E> task) throws E {
        return /*[*/task.run() * 2/*]*/;
    }

    public static void main(String[] args) {
        int result = twice(() -> 2);
        if (result != 4) {
            throw new AssertionError(result);
        }
    }
}
