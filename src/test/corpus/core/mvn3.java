// ATTACK a rename --new-name title
// ATTACK b rename --new-name renamedHelper
// ATTACK c extract-method --new-name ext
// ATTACK d move-static-member --target app.Other
// MAIN app.Main
//// FILE pom.xml
<project xmlns="http://maven.apache.org/POM/4.0.0"><modelVersion>4.0.0</modelVersion><groupId>t</groupId><artifactId>lom</artifactId><version>1</version>
<properties><maven.compiler.release>25</maven.compiler.release><project.build.sourceEncoding>UTF-8</project.build.sourceEncoding></properties>
<dependencies><dependency><groupId>org.projectlombok</groupId><artifactId>lombok</artifactId><version>1.18.42</version><scope>provided</scope></dependency></dependencies>
<build><plugins><plugin><artifactId>maven-compiler-plugin</artifactId><configuration><annotationProcessorPaths><path><groupId>org.projectlombok</groupId><artifactId>lombok</artifactId><version>1.18.42</version></path></annotationProcessorPaths></configuration></plugin></plugins></build></project>
//// FILE src/main/java/app/Person.java
package app;
import lombok.Getter;
import lombok.ToString;
@Getter @ToString
public class Person {
    private String /*@a*/name = "ann";
    private int age = 3;
}
//// FILE src/main/java/app/Other.java
package app;
public class Other { }
//// FILE src/main/java/app/Main.java
package app;
public class Main {
    static String /*@b*/helper(Person p) { return p.getName() + p; }
    static String /*@d*/stat() { return "stat"; }
    public static void main(String[] args) { Person p = new Person(); int n = p.getAge(); System.out.println(helper(p) + /*[c*/n * 2/*]c*/ + stat()); }
}
