import java.util.*;

public class Program {
    static int area(int width, int height) {
        int cells = width * height;
        int margin = 2;
        return cells + margin;
    }

    public static void main(String[] args) {
        int width = 3;
        int height = 4;
        int cells = width * height;
        int margin = 2;
        int total = cells + margin;
        if (total != 14) {
            throw new AssertionError(total);
        }
    }
}
