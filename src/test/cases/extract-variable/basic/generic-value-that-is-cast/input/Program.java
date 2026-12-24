import java.util.List;

public class Program {
    static int length(List<String> list) {
        return /*[*/list.get(0)/*]*/.length();
    }

    public static void main(String[] args) {
        if (length(List.of("four")) != 4) {
            throw new AssertionError();
        }
    }
}
