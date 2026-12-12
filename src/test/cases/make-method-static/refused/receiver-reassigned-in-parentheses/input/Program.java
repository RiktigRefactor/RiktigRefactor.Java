import java.util.ArrayList;
import java.util.List;

public class Program {
    static final List<String> trace = new ArrayList<>();

    static class Order {
        int /*|*/total(int qty) {
            trace.add("body");
            return qty;
        }
    }

    public static void main(String[] args) {
        Order order = new Order();
        (order) = null;
        try {
            order.total(1);
        } catch (NullPointerException e) {
            trace.add("npe");
        }
        if (!trace.equals(List.of("npe"))) {
            throw new AssertionError(trace);
        }
    }
}
