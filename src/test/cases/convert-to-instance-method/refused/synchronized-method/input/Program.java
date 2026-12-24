public class Program {
    static class Order {}

    static synchronized boolean /*|*/isLocked(Order order) {
        return Thread.holdsLock(Program.class);
    }

    public static void main(String[] args) {
        if (!isLocked(new Order())) {
            throw new AssertionError();
        }
    }
}
