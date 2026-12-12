public class Program {
    static int counter;

    synchronized int next(int by) {
        add(by);
        return counter;
    }

    private void add(int by) {
        if (!Thread.holdsLock(this)) {
            throw new AssertionError("the lock is not held");
        }
        counter += by;
    }

    public static void main(String[] args) {
        int result = new Program().next(2);
        if (result != 2) {
            throw new AssertionError(result);
        }
    }
}
