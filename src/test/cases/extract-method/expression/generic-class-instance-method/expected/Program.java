import java.util.*;

public class Program {
    static class Box<T> {
        T item;
        List<T> history = new ArrayList<>();

        T replace(T next) {
            history.add(item);
            T before = previous();
            item = next;
            return before;
        }

        private T previous() {
            return history.get(history.size() - 1);
        }
    }

    public static void main(String[] args) {
        Box<String> box = new Box<>();
        box.item = "a";
        String before = box.replace("b");
        if (!before.equals("a") || !box.item.equals("b")) {
            throw new AssertionError(before);
        }
    }
}
