// ATTACK a move-static-member --target Target
// ATTACK b move-static-member --target Target
// ATTACK c move-static-member --target Target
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
import java.util.*;
class Legacy { @Deprecated static String old() { return "old"; } @Deprecated(forRemoval = true) static String gone() { return "gone"; } }
@Deprecated(forRemoval = true) class Doomed { String v = "doomed"; }
@SuppressWarnings({"deprecation", "removal", "rawtypes", "unchecked"})
class Source {
    static String /*@a*/usesOld() { return Legacy.old(); }
    static String /*@b*/usesRaw() { List l = new ArrayList(); l.add("r"); return l.toString(); }
    static String /*@c*/usesGone() { return Legacy.gone(); }
}
class Target { }
public class Main {
    static void d() { @SuppressWarnings("removal") Doomed o = new Doomed(); /*[d*//*[d2*/System.out.println(o.v);/*]d2*//*]d*/ }
    static void e() { @SuppressWarnings("rawtypes") Map m = new HashMap<String, String>(); /*[e*//*[e2*/System.out.println(m.size());/*]e2*//*]e*/ }
    public static void main(String[] args) { System.out.println(Source.usesOld() + Source.usesRaw() + Source.usesGone()); d(); e(); }
}
