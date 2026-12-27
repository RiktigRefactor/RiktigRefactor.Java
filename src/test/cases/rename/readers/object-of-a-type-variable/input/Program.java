public class Program {
    static class Order {
        int /*|*/total = 3;
    }

    record Box<T>(T content) {
        int lengthOfNames() {
            int length = 0;
            for (var field : content.getClass().getDeclaredFields()) {
                length += field.getName().length();
            }
            return length;
        }
    }

    public static void main(String[] args) {
        if (new Box<>(new Order()).lengthOfNames() != 5) {
            throw new AssertionError();
        }
    }
}
