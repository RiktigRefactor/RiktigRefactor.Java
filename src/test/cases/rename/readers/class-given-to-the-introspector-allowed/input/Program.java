import java.beans.Introspector;

public class Program {
    public static class Order {
        public int getTotal() {
            return 3;
        }

        public int /*|*/twice() {
            return getTotal() * 2;
        }
    }

    public static void main(String[] args) throws Exception {
        int properties = 0;
        for (var property : Introspector.getBeanInfo(Order.class, Object.class).getPropertyDescriptors()) {
            properties += property.getName().hashCode();
        }
        if (properties != 110549828) {
            throw new AssertionError(properties);
        }
    }
}
