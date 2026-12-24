package app;

import shop.EnglishGreeter;

public class Program {
    public static void main(String[] args) {
        if (!new EnglishGreeter.Courteous().greet().equals("hello")) {
            throw new AssertionError();
        }
    }
}
