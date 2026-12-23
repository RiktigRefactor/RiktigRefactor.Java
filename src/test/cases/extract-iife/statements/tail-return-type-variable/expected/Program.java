import java.util.List;

public class Program {
    static <T> T first(List<T> list) {
        return ((java.util.function.Function<java.util.List<T>, T>) (listArg) -> { if (listArg.isEmpty()) {
            return null;
        }
        return listArg.get(0); }).apply(list);
    }

    public static void main(String[] args) throws Exception {
        if (first(List.of("a")) != "a" || first(List.of()) != null) {
            throw new AssertionError();
        }
    }
}
