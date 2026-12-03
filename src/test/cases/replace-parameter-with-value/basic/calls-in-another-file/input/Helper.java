public class Helper {
    static String label(String name, int /*|*/width) {
        return name + "-".repeat(width) + "#";
    }

    static int twice() {
        return label("ab", 2).length() + label("c", 2).length();
    }
}
