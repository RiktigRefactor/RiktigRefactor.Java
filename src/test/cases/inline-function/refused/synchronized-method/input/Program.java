public class Program {
    static boolean locked;

    static synchronized void update() {
        locked = Thread.holdsLock(Program.class);
    }

    public static void main(String[] args) {
        /*|*/update();
        checkThatItWasLocked();
    }

    static void checkThatItWasLocked() {
        if (!locked) {
            throw new AssertionError();
        }
    }
}
