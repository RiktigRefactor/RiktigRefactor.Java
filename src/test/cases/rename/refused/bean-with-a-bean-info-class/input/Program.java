import java.beans.BeanDescriptor;
import java.beans.Introspector;
import java.beans.SimpleBeanInfo;

public class Program {
    public static class /*|*/Order {}

    public static class OrderBeanInfo extends SimpleBeanInfo {
        @Override
        public BeanDescriptor getBeanDescriptor() {
            BeanDescriptor descriptor = new BeanDescriptor(Order.class);
            descriptor.setDisplayName("an order");
            return descriptor;
        }
    }

    public static void main(String[] args) throws Exception {
        String name = Introspector.getBeanInfo(Order.class).getBeanDescriptor().getDisplayName();
        if (!name.equals("an order")) {
            throw new AssertionError(name);
        }
    }
}
