import java.util.ArrayList;
import java.util.List;

public class Program {
    static final List<String> trace = new ArrayList<>();

    static class Order {
        int amount = 10;
    }

    static class Pricing {
        static {
            trace.add("Pricing initialized");
        }

        static int /*|*/total(Order order) {
            return order.amount * 2;
        }
    }

    public static void main(String[] args) {
        int total = Pricing.total(new Order());
        if (total != 20 || !trace.equals(List.of("Pricing initialized"))) {
            throw new AssertionError(trace);
        }
    }
}
