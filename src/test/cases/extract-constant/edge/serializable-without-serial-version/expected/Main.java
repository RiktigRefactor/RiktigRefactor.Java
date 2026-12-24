import java.io.ObjectStreamClass;
import java.io.Serializable;

public class Main {
    static class Order implements Serializable {
        private static final int TOTAL = 42;

        int total() {
            return TOTAL;
        }
    }

    public static void main(String[] args) {
        long version = ObjectStreamClass.lookup(Order.class).getSerialVersionUID();
        if (version != 1689149937138377826L || new Order().total() != 42) {
            throw new AssertionError(version);
        }
    }
}
