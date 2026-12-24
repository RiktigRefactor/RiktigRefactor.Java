import java.lang.management.ManagementFactory;
import javax.management.ObjectName;

public class Program {
    public interface HelloMBean {
        int getCount();
    }

    public static class /*|*/Hello implements HelloMBean {
        @Override
        public int getCount() {
            return 3;
        }
    }

    public static void main(String[] args) throws Exception {
        var name = new ObjectName("Program:type=managed");
        var server = ManagementFactory.getPlatformMBeanServer();
        server.registerMBean(new Hello(), name);
        server.unregisterMBean(name);
    }
}
