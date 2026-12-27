// ATTACK d extract-method --new-name ext
// ATTACK d2 extract-iife
// ATTACK e extract-method --new-name ext
// ATTACK e2 extract-iife
// MAIN Main
//// FILE pom.xml
<project xmlns="http://maven.apache.org/POM/4.0.0"><modelVersion>4.0.0</modelVersion><groupId>t</groupId><artifactId>werr</artifactId><version>1</version>
<properties><maven.compiler.release>25</maven.compiler.release><project.build.sourceEncoding>UTF-8</project.build.sourceEncoding></properties>
<build><plugins><plugin><artifactId>maven-compiler-plugin</artifactId><configuration><showWarnings>true</showWarnings><compilerArgs><arg>-Xlint:all</arg><arg>-Werror</arg></compilerArgs></configuration></plugin></plugins></build></project>
//// FILE src/main/java/Main.java
@Deprecated class OldType { String v = "oldtype"; }
public class Main {
    static void d() { @SuppressWarnings("deprecation") OldType o = new OldType(); /*[d*//*[d2*/System.out.println(o.v);/*]d2*//*]d*/ }
    static void e() { @SuppressWarnings("deprecation") OldType o = new OldType(); String s; /*[e*//*[e2*/s = o.v + "!";/*]e2*//*]e*/ System.out.println(s); }
    public static void main(String[] args) { d(); e(); }
}
