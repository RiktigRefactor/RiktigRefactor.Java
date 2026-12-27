// ATTACK noentry rename --new-name Launcher
//// FILE Main.java
class /*@noentry*/Main { static void main(String[] a) { System.out.println("x"); } }
