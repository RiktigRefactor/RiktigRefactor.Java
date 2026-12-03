public class Helper {
    static String label(String name) {
        int width = 2;
        return name + "-".repeat(width) + "#";
    }

    static int twice() {
        return label("ab").length() + label("c").length();
    }
}
