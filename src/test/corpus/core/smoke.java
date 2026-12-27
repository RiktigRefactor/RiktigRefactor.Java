// ATTACK a rename --new-name sum
// ATTACK b extract-method --new-name sub
// ATTACK c extract-iife
// ATTACK d move-static-member --target Other
public class Main {
    static int /*@d*/twice(int x) { return x * 2; }
    public static void main(String[] args) {
        int /*@a*/total = 3;
        int r = /*[b*/total * 2 + twice(total)/*]b*/;
        int s = /*[c*/total + r/*]c*/;
        System.out.println(r + " " + s);
    }
}
//// FILE Other.java
public class Other { }
