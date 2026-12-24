public class Program {
    static class Checks {
        static boolean /*|*/areOn() {
            try {
                assert false;
                return false;
            } catch (AssertionError on) {
                return true;
            }
        }
    }

    public static void main(String[] args) {
        Program.class.getClassLoader().setClassAssertionStatus("Program", false);
        Program.class.getClassLoader().setClassAssertionStatus("Pricing", true);
        if (Checks.areOn()) {
            throw new AssertionError("The class loader turned assertions off for Program");
        }
    }
}
