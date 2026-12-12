interface Greeter {
    default String greeting() {
        return "hello";
    }
}
