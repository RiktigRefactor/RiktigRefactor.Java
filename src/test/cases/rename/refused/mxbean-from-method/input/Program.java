import java.lang.management.ManagementFactory;
import javax.management.JMX;
import javax.management.ObjectName;
import javax.management.openmbean.CompositeData;

public class Program {
    public static class Size {
        private final int width;

        Size(int width) {
            this.width = width;
        }

        public int getWidth() {
            return width;
        }

        public static Size /*|*/from(CompositeData data) {
            return new Size((Integer) data.get("width"));
        }
    }

    public interface ShopMXBean {
        Size getSize();

        void setSize(Size size);
    }

    public static class Shop implements ShopMXBean {
        private Size size = new Size(1);

        @Override
        public Size getSize() {
            return size;
        }

        @Override
        public void setSize(Size size) {
            this.size = size;
        }
    }

    public static void main(String[] args) throws Exception {
        var server = ManagementFactory.getPlatformMBeanServer();
        var name = new ObjectName("program:type=Shop");
        server.registerMBean(new Shop(), name);
        try {
            ShopMXBean shop = JMX.newMXBeanProxy(server, name, ShopMXBean.class);
            shop.setSize(new Size(7));
            if (shop.getSize().getWidth() != 7) {
                throw new AssertionError();
            }
        } finally {
            server.unregisterMBean(name);
        }
    }
}
