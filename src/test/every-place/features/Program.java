import java.io.IOException;
import java.util.*;
import java.util.function.*;

public class Program {
    static int counter;
    int instanceCounter = 10;
    static final StringBuilder LOG = new StringBuilder();

    interface Shape {
        double area();

        default String describe() {
            return getClass().getSimpleName() + ":" + area();
        }
    }

    record Square(int side) implements Shape {
        public double area() {
            return side * side;
        }
    }

    record Circle(int radius) implements Shape {
        public double area() {
            return 3 * radius * radius;
        }
    }

    enum Color {
        RED,
        GREEN,
        BLUE;

        Color next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    static class Resource implements AutoCloseable {
        final String name;

        Resource(String name) {
            this.name = name;
            LOG.append("open ").append(name).append(';');
        }

        @Override
        public void close() {
            LOG.append("close ").append(name).append(';');
        }
    }

    class Inner {
        int value = 3;

        int combined(int extra) {
            int sum = value + instanceCounter;
            sum += extra;
            if (sum > 15) {
                sum -= 2;
            }
            return sum * 2;
        }
    }

    static String overloaded(int i) {
        return "int";
    }

    static String overloaded(long l) {
        return "long";
    }

    static String overloaded(Integer i) {
        return "Integer";
    }

    static String overloaded(Object o) {
        return "Object";
    }

    static String overloaded(char c) {
        return "char";
    }

    static int next() {
        return ++counter;
    }

    static <T extends Comparable<T>> T largest(List<T> items) {
        T best = items.get(0);
        for (T item : items) {
            if (item.compareTo(best) > 0) {
                best = item;
            }
        }
        return best;
    }

    static int sumAll(int... values) {
        int total = 0;
        for (int v : values) {
            total += v;
        }
        return total;
    }

    static void mayThrow(int n) throws IOException {
        if (n > 2) {
            throw new IOException("too big " + n);
        }
        LOG.append("ok ").append(n).append(';');
    }

    int instanceWork(int start) {
        int x = start;
        x += instanceCounter;
        instanceCounter++;
        Inner inner = new Inner();
        int y = inner.combined(x);
        Supplier<Integer> s = () -> instanceCounter + 1;
        y += s.get();
        return x * 100 + y;
    }

    static String classify(Object o) {
        String result;
        if (o instanceof Integer i && i > 3) {
            result = "big int " + (i + 1);
        } else if (o instanceof String s) {
            result = "string of " + s.length();
        } else {
            result = "other";
        }
        return result + switch (o) {
            case Integer i when i > 100 -> "!";
            case Integer i -> "#" + i;
            default -> "?";
        };
    }

    public static void main(String[] args) throws Exception {
        int a = 7;
        long b = 3L;
        byte small = 120;
        char letter = 'x';
        double d = 1.5;
        small += 10;
        letter += 1;
        int product = a * (int) b + small;
        System.out.println(product + " " + letter + " " + small);
        System.out.println(overloaded(a) + overloaded(b) + overloaded(letter) + overloaded(a > 3 ? a : null));
        System.out.println(overloaded(args.length == 0 ? letter : a) + overloaded((Object) "s"));
        int overflow = Integer.MAX_VALUE;
        overflow += a;
        System.out.println(overflow + " " + (d * a) + " " + (a / 2) + " " + (a % 3));

        int first = next();
        int second = next() * 10 + next();
        System.out.println(first + " " + second + " " + counter);

        List<Integer> numbers = new ArrayList<>(List.of(5, 3, 9, 1));
        Collections.sort(numbers);
        int total = 0;
        outer:
        for (int i = 0; i < numbers.size(); i++) {
            int n = numbers.get(i);
            for (int j = 0; j < 3; j++) {
                if (n + j == 6) {
                    continue outer;
                }
                if (n * j > 20) {
                    break outer;
                }
                total += n * j;
            }
        }
        System.out.println("total " + total + " largest " + largest(numbers));

        String joined = numbers.stream().map(n -> n * 2).map(String::valueOf).reduce("", (x, y) -> x + y);
        System.out.println(joined + " " + sumAll(1, 2, a));

        Shape[] shapes = {new Square(2), new Circle(1)};
        double areas = 0;
        for (Shape shape : shapes) {
            areas += shape.area();
            System.out.println(shape.describe());
        }
        System.out.println("areas " + areas);

        Color color = Color.RED;
        int steps = 0;
        while (color != Color.BLUE) {
            color = color.next();
            steps++;
        }
        String colorName = switch (color) {
            case RED -> "r";
            case GREEN -> "g";
            case BLUE -> {
                String s = "b" + steps;
                yield s.toUpperCase();
            }
        };
        System.out.println(colorName);

        int handled = 0;
        for (int i = 1; i <= 4; i++) {
            try {
                mayThrow(i);
                handled++;
            } catch (IOException e) {
                System.out.println("caught " + e.getMessage());
            }
        }
        try (Resource r1 = new Resource("one"); Resource r2 = new Resource("two")) {
            LOG.append("use ").append(r1.name).append(r2.name).append(';');
        }
        System.out.println(handled + " " + LOG);

        Program program = new Program();
        System.out.println(program.instanceWork(4) + " " + program.instanceCounter);
        System.out.println(classify(5) + classify("abc") + classify(200) + classify(1.0));

        String text = """
                Hello,
                  World""";
        int lines = text.split("\n").length;
        System.out.println(lines + text.substring(0, 5));

        Map<String, Integer> counts = new TreeMap<>();
        for (String word : "a b a c b a".split(" ")) {
            counts.merge(word, 1, Integer::sum);
        }
        StringBuilder report = new StringBuilder();
        counts.forEach((k, v) -> report.append(k).append('=').append(v).append(','));
        System.out.println(report);

        Object lock = new Object();
        int guarded;
        synchronized (lock) {
            guarded = a + 1;
            guarded *= 2;
        }
        Runnable anon = new Runnable() {
            int calls;

            @Override
            public void run() {
                calls++;
                System.out.println("anon " + calls + " " + counter);
            }
        };
        anon.run();
        anon.run();
        Integer boxed = 127;
        Integer other = 127;
        Integer large = 1000;
        Integer largeOther = 1000;
        System.out.println(guarded + " " + (boxed == other) + " " + (large.equals(largeOther)));
        int[] arr = new int[3];
        int idx = 0;
        arr[idx++] = idx;
        arr[idx] = idx++ + idx;
        System.out.println(Arrays.toString(arr) + idx);
        String s1 = "ab";
        String s2 = "a";
        s2 += "b";
        System.out.println((s1 == s2) + " " + s1.equals(s2) + " " + (s1 == s2.intern()));
    }
}
