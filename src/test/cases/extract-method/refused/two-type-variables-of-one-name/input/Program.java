public class Program {
    static class Box<T> {
        T item;

        <T> String show(T other) {
            var mine = item;
            return /*[*/String.valueOf(mine) + other/*]*/;
        }
    }

    public static void main(String[] args) {
        Box<Integer> box = new Box<>();
        box.item = 1;
        String shown = box.show("x");
        if (!shown.equals("1x")) {
            throw new AssertionError(shown);
        }
    }
}
