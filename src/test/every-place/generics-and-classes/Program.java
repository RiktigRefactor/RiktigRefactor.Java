import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.*;
import java.util.function.*;

public class Program {
    abstract static class Animal implements Comparable<Animal> {
        protected final String name;
        protected int legs;
        static int created;

        Animal(String name, int legs) {
            this.name = name;
            this.legs = legs;
            created++;
        }

        abstract String sound();

        String describe() {
            String text = name + " says " + sound();
            if (legs > 2) {
                text += " on " + legs + " legs";
            }
            return text;
        }

        @Override
        public int compareTo(Animal other) {
            int byLegs = Integer.compare(legs, other.legs);
            return byLegs != 0 ? byLegs : name.compareTo(other.name);
        }
    }

    static class Dog extends Animal {
        int tricks;

        Dog(String name) {
            super(name, 4);
            tricks = name.length();
        }

        @Override
        String sound() {
            return tricks > 3 ? "WOOF" : "woof";
        }

        @Override
        String describe() {
            String base = super.describe();
            return base + " (" + tricks + " tricks)";
        }
    }

    static class Bird extends Animal {
        Bird(String name) {
            super(name, 2);
        }

        @Override
        String sound() {
            return "tweet";
        }
    }

    static class Box<T extends Comparable<T>> {
        private final List<T> items = new ArrayList<>();
        private int version;

        void add(T item) {
            items.add(item);
            version++;
        }

        T max() {
            T best = null;
            for (T item : items) {
                if (best == null || item.compareTo(best) > 0) {
                    best = item;
                }
            }
            return best;
        }

        <R> List<R> map(Function<? super T, ? extends R> mapper) {
            List<R> result = new ArrayList<>();
            for (T item : items) {
                R mapped = mapper.apply(item);
                result.add(mapped);
            }
            return result;
        }

        class Cursor {
            int position;

            boolean hasNext() {
                return position < items.size();
            }

            T next() {
                T item = items.get(position);
                position++;
                return item;
            }

            int remaining() {
                int left = items.size() - position;
                return left + version * 0;
            }
        }
    }

    static class Account {
        private long balance;
        private final List<String> history = new ArrayList<>();

        void deposit(long amount) {
            if (amount <= 0) {
                throw new IllegalArgumentException("bad amount " + amount);
            }
            balance += amount;
            history.add("+" + amount);
        }

        void withdraw(long amount) throws IOException {
            long after = balance - amount;
            if (after < 0) {
                history.add("denied " + amount);
                throw new IOException("insufficient for " + amount);
            }
            balance = after;
            history.add("-" + amount);
        }

        long transfer(Account to, long amount) {
            long moved = 0;
            try {
                withdraw(amount);
                to.deposit(amount);
                moved = amount;
            } catch (IOException e) {
                history.add("failed: " + e.getMessage());
            } finally {
                history.add("transfer done");
            }
            return moved;
        }
    }

    static <T> void swap(T[] array, int i, int j) {
        T tmp = array[i];
        array[i] = array[j];
        array[j] = tmp;
    }

    static <K, V extends Comparable<V>> K keyOfMax(Map<K, V> map) {
        K bestKey = null;
        V bestValue = null;
        for (Map.Entry<K, V> entry : map.entrySet()) {
            V value = entry.getValue();
            if (bestValue == null || value.compareTo(bestValue) > 0) {
                bestValue = value;
                bestKey = entry.getKey();
            }
        }
        return bestKey;
    }

    static int fib(int n) {
        int a = 0;
        int b = 1;
        for (int i = 0; i < n; i++) {
            int next = a + b;
            a = b;
            b = next;
        }
        return a;
    }

    static String parse(String text) {
        int value;
        try {
            value = Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return "not a number: " + text;
        }
        StringBuilder digits = new StringBuilder();
        int rest = Math.abs(value);
        do {
            digits.insert(0, rest % 10);
            rest /= 10;
        } while (rest > 0);
        return (value < 0 ? "-" : "") + digits;
    }

    public static void main(String[] args) {
        List<Animal> animals = new ArrayList<>(List.of(new Dog("Rex"), new Bird("Tweety"), new Dog("Buddy")));
        Collections.sort(animals);
        for (Animal animal : animals) {
            System.out.println(animal.describe());
        }
        System.out.println("created " + Animal.created);

        Box<String> box = new Box<>();
        box.add("pear");
        box.add("apple");
        box.add("zucchini");
        List<Integer> lengths = box.map(String::length);
        System.out.println(box.max() + " " + lengths);
        Box<String>.Cursor cursor = box.new Cursor();
        StringBuilder walked = new StringBuilder();
        while (cursor.hasNext()) {
            String item = cursor.next();
            walked.append(item.charAt(0)).append(cursor.remaining());
        }
        System.out.println(walked);

        Account first = new Account();
        Account second = new Account();
        first.deposit(100);
        long moved = first.transfer(second, 30) + first.transfer(second, 500);
        try {
            second.deposit(-1);
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
        System.out.println(moved + " " + first.balance + " " + second.balance + " " + first.history);

        Integer[] numbers = {4, 8, 15, 16, 23, 42};
        swap(numbers, 0, 5);
        int checksum = 0;
        for (int i = 0; i < numbers.length; i++) {
            checksum = checksum * 31 + numbers[i];
        }
        System.out.println(Arrays.toString(numbers) + " " + checksum);

        Map<String, Integer> scores = new LinkedHashMap<>();
        scores.put("ann", 3);
        scores.put("bob", 9);
        scores.put("cy", 5);
        String winner = keyOfMax(scores);
        System.out.println(winner + " " + fib(10) + " " + parse("-120") + " " + parse("x1"));

        BiFunction<Integer, Integer, Integer> add = Integer::sum;
        UnaryOperator<String> shout = s -> s.toUpperCase() + "!";
        Optional<String> maybe = Optional.of("hi").map(shout).filter(s -> s.length() > 2);
        System.out.println(add.apply(2, 3) + " " + maybe.orElse("none"));

        int[][] grid = new int[3][3];
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                grid[row][col] = row * 3 + col;
            }
        }
        int diagonal = 0;
        for (int k = 0; k < 3; k++) {
            diagonal += grid[k][k];
        }
        System.out.println(diagonal + " " + Arrays.deepToString(grid));

        Iterator<Integer> iterator = List.of(1, 2, 3, 4).iterator();
        int evens = 0;
        int odds = 0;
        while (iterator.hasNext()) {
            int n = iterator.next();
            if (n % 2 == 0) {
                evens += n;
            } else {
                odds += n;
            }
        }
        System.out.println(evens + " " + odds);
        try {
            throw new UncheckedIOException(new IOException("wrapped"));
        } catch (UncheckedIOException e) {
            System.out.println(e.getCause().getMessage());
        }
    }
}
