import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Program {
    static class Order implements Comparable<Order> {
        private final int /*|*/total;

        Order(int total) {
            this.total = total;
        }

        @Override
        public int compareTo(Order other) {
            return Integer.compare(total, other.total);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Order order && order.total == total;
        }

        @Override
        public int hashCode() {
            return total;
        }

        @Override
        public String toString() {
            return "order of " + total;
        }
    }

    public static void main(String[] args) {
        List<Order> orders = new ArrayList<>(List.of(new Order(2), new Order(1)));
        orders.sort(Comparator.naturalOrder());
        Map<Order, String> names = new HashMap<>();
        orders.forEach(order -> names.put(order, String.valueOf(order)));
        Object first = orders.getFirst();
        String text = first + ", " + names.get(new Order(2));
        if (!text.equals("order of 1, order of 2")) {
            throw new AssertionError(text);
        }
    }
}
