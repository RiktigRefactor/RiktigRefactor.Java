grammar Sum;

@members {
    int limit() {
        return Limits.LARGEST;
    }
}

sum : NUMBER ('+' NUMBER)* EOF;
NUMBER : [0-9]+;
