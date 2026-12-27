// ATTACK a rename --new-name runs
// ATTACK b rename --new-name Job
//// FILE pom.xml
<project xmlns="http://maven.apache.org/POM/4.0.0"><modelVersion>4.0.0</modelVersion><groupId>t</groupId><artifactId>a</artifactId><version>1</version>
<properties><maven.compiler.release>11</maven.compiler.release><project.build.sourceEncoding>UTF-8</project.build.sourceEncoding></properties><build><plugins><plugin><groupId>org.apache.maven.plugins</groupId><artifactId>maven-jar-plugin</artifactId><configuration><archive><manifest><mainClass>app.Main</mainClass></manifest></archive></configuration></plugin></plugins></build></project>
//// FILE src/main/java/Main.java
public class Main { interface T { default int /*@a*/go() { return 1; } } static class /*@b*/W implements T {} public static void main(String[] a) { System.out.println(new W().go() + p.Q.r()); } }
//// FILE src/main/java/p/Q.java
package p;
public class Q { public static int r() { return new Object() { int runs = 3; int go() { return runs; } }.go(); } }
