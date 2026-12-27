// ATTACK a rename --new-name sum
// ATTACK b rename --new-name Widget
// ATTACK c rename --new-name amount
// ATTACK d rename --new-name T2
// ATTACK e rename --new-name describe
// JAVAC -Xdoclint:all -Werror -Xlint:all
// MAIN app.Main
//// FILE app/Main.java
package app;
/** Entry. See {@link Main#total(int, int)} and {@link Gadget}. */
public class Main {
    /** Docs. */
    Main() { }
    /**
     * Adds. See {@link #total(int, int)}, {@linkplain Main#total(int,int) the total} and {@code total}.
     * @param first the first, like {@code first}
     * @param second the second
     * @return the total of first and second
     * @see #total(int, int)
     * @see Gadget#show()
     */
    static int /*@a*/total(int /*@c*/first, int second) { return first + second; }
    /**
     * A gadget, see {@link Gadget#show()}.
     * @param <T> the type
     */
    static class /*@b*/Gadget</*@d*/T> {
        /** Docs. */
        Gadget() { }
        /**
         * Shows, see {@link Main.Gadget} and {@link #show}.
         * @return text
         */
        String /*@e*/show() { return "gadget"; }
    }
    /**
     * Main.
     * @param args the arguments
     */
    public static void main(String[] args) { System.out.println(total(1, 2) + new Gadget<String>().show()); }
}
