import java.util.List;

public class Program {
    static int length(List<String> list) {
        java.lang.String head = list.get(0);
        return head.length();
    }

    public static void main(String[] args) {
        if (length(List.of("four")) != 4) {
            throw new AssertionError();
        }
    }
}
