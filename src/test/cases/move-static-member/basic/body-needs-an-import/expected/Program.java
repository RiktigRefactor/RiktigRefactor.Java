package app;

import java.util.ArrayList;
import java.util.List;

public class Program {

    public static void main(String[] args) {
        if (Target.names().size() != 1) {
            throw new AssertionError();
        }
    }
}
