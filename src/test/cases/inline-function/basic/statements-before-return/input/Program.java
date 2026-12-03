import java.util.*;

public class Program {
    static int area(int width, int height) {
        int cells = width * height;
        int margin = 2;
        return cells + margin;
    }

    public static void main(String[] args) {
        int total = /*|*/area(3, 4);
        if (total != 14) {
            throw new AssertionError(total);
        }
    }
}
