class Parser {
    void parse(String token) throws Exception {
        handle(token);
    }

    void handle(String token) throws Exception {
        System.out.println(token);
    }

    public static void main(String[] args) throws Exception {
        new Parser().parse("-v");
    }
}
