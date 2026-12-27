public class Program {
    static class Base {
        public void /*|*/start() {}
    }

    static class Order extends Base {}

    public static void main(String[] args) {
        int found = 0;
        for (var method : Order.class.getMethods()) {
            found += method.getName().hashCode() == 109757538 ? 1 : 0;
        }
        if (found != 1) {
            throw new AssertionError(found);
        }
    }
}
