import java.util.List;

public class Program {
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static <T> int /*|*/count(List<T> items, T extra, int bonus) {
        return items.size() + bonus + (extra == null ? 0 : 1);
    }

    public static void main(String[] args) {
        check(count(List.of("a"), "b", 1) == 3, "count");
    }
}
