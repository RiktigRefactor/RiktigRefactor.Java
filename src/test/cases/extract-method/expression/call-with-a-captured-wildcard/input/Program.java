import java.util.List;

public class Program {
    static <T> T last(List<T> list) {
        return list.get(list.size() - 1);
    }

    static String textOf(Object value) {
        return "" + value;
    }

    static String text(List<?> list) {
        return textOf(/*[*/last(list)/*]*/);
    }

    public static void main(String[] args) {
        if (!text(List.of(1, 2)).equals("2")) {
            throw new AssertionError();
        }
    }
}
