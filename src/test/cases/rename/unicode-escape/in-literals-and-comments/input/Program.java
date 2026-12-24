/** Prints a caf\u00e9 menu. */
public class Program {
    // The tab, \u0009, separates columns.
    static String /*|*/menu() {
        return "caf\u00e9\u0009" + '\u00fc' + "\\u0041" + """
                na\uuu00efve\ud83d\ude00""" + suffix();
    }

    /* \u00e9 */ static String suffix() { return "\u0021"; } static int unrelated() { return menu().length(); }

    public static void main(String[] args) {
        if (!menu().equals("caf" + (char) 0xe9 + "\t" + (char) 0xfc + "\\" + "u0041na" + (char) 0xef + "ve" + Character.toString(0x1f600) + "!")) {
            throw new AssertionError(menu());
        }
    }
}
