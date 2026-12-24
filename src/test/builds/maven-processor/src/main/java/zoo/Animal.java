package zoo;

import com.google.auto.value.AutoValue;

@AutoValue
public abstract class Animal {
    public abstract int legs();

    static Animal of(int count) {
        return new AutoValue_Animal(count);
    }

    int pairs() {
        return legs() / 2;
    }
}
