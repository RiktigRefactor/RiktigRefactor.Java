import java.util.List;

public class Program {
    static class Product {
        int price = 3;
    }

    public static void main(String[] args) {
        List<String> notes = List.of("See Program$Item.", String.format("%s: %d", "Program.Item", new Product().price));
        StringBuilder text = new StringBuilder("Program$Item");
        notes.forEach(note -> text.append(", ").append(note));
        if (!text.toString().equals("Program$Item, See Program$Item., Program.Item: 3")) {
            throw new IllegalStateException("Program$Item has another text: " + text);
        }
    }
}
