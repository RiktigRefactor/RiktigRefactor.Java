import java.util.List;

public class Program {
    static <T> T first(List<T> list) {
        /*[*/if (list.isEmpty()) {
            return null;
        }
        return list.get(0);/*]*/
    }

    public static void main(String[] args) throws Exception {
        if (first(List.of("a")) != "a" || first(List.of()) != null) {
            throw new AssertionError();
        }
    }
}
