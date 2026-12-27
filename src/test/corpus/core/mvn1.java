// ATTACK a rename --new-name clash
// ATTACK c rename --new-name Helper
// ATTACK d rename --new-name title
// ATTACK e rename --new-name Fresh
// ATTACK f extract-method --new-name ext
// ATTACK g move-static-member --target p.User
// ATTACK h move-static-member --target p.Api
// ATTACK i rename --new-name assist
// MAIN app.Main
//// FILE pom.xml
<project xmlns="http://maven.apache.org/POM/4.0.0"><modelVersion>4.0.0</modelVersion><groupId>t</groupId><artifactId>root</artifactId><version>1</version><packaging>pom</packaging><modules><module>proc</module><module>core</module><module>app</module></modules>
<properties><maven.compiler.release>25</maven.compiler.release><project.build.sourceEncoding>UTF-8</project.build.sourceEncoding></properties></project>
//// FILE proc/pom.xml
<project xmlns="http://maven.apache.org/POM/4.0.0"><modelVersion>4.0.0</modelVersion><groupId>t</groupId><artifactId>proc</artifactId><version>1</version>
<properties><maven.compiler.release>25</maven.compiler.release><project.build.sourceEncoding>UTF-8</project.build.sourceEncoding></properties><build><plugins><plugin><artifactId>maven-compiler-plugin</artifactId><configuration><proc>none</proc></configuration></plugin></plugins></build></project>
//// FILE core/pom.xml
<project xmlns="http://maven.apache.org/POM/4.0.0"><modelVersion>4.0.0</modelVersion><groupId>t</groupId><artifactId>core</artifactId><version>1</version>
<properties><maven.compiler.release>25</maven.compiler.release><project.build.sourceEncoding>UTF-8</project.build.sourceEncoding></properties><dependencies><dependency><groupId>t</groupId><artifactId>proc</artifactId><version>1</version></dependency></dependencies><build><plugins><plugin><artifactId>maven-compiler-plugin</artifactId><configuration><proc>full</proc></configuration></plugin></plugins></build></project>
//// FILE app/pom.xml
<project xmlns="http://maven.apache.org/POM/4.0.0"><modelVersion>4.0.0</modelVersion><groupId>t</groupId><artifactId>app</artifactId><version>1</version>
<properties><maven.compiler.release>25</maven.compiler.release><project.build.sourceEncoding>UTF-8</project.build.sourceEncoding></properties><dependencies><dependency><groupId>t</groupId><artifactId>core</artifactId><version>1</version></dependency></dependencies></project>
//// FILE proc/src/main/java/proc/Listed.java
package proc;
import java.lang.annotation.*;
@Retention(RetentionPolicy.SOURCE) @Target(ElementType.TYPE) public @interface Listed { }
//// FILE proc/src/main/java/proc/ListProcessor.java
package proc;
import java.io.*;
import java.util.*;
import javax.annotation.processing.*;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.*;
@SupportedAnnotationTypes("proc.Listed")
public class ListProcessor extends AbstractProcessor {
    @Override public SourceVersion getSupportedSourceVersion() { return SourceVersion.latestSupported(); }
    @Override public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment env) {
        for (Element e : env.getElementsAnnotatedWith(Listed.class)) {
            TypeElement t = (TypeElement) e; StringBuilder names = new StringBuilder();
            for (Element m : t.getEnclosedElements()) if (m.getKind() == ElementKind.FIELD || m.getKind() == ElementKind.METHOD) names.append(m.getSimpleName()).append(',');
            String pkg = processingEnv.getElementUtils().getPackageOf(t).getQualifiedName().toString();
            try (Writer w = processingEnv.getFiler().createSourceFile(pkg + "." + t.getSimpleName() + "Info", t).openWriter()) {
                w.write("package " + pkg + ";\npublic class " + t.getSimpleName() + "Info { public static final String MEMBERS = \"" + names + "\"; }\n");
            } catch (IOException x) { throw new UncheckedIOException(x); }
        }
        return true;
    }
}
//// FILE proc/src/main/resources/META-INF/services/javax.annotation.processing.Processor
proc.ListProcessor
//// FILE core/src/main/java/p/Api.java
package p;
public class Api {
    public static String call() { return new Helper().assist() + Helper.shared() + Entity.describe(3) + EntityInfo.MEMBERS; }
    public static String /*@g*/toApp() { return "toApp"; }
}
//// FILE core/src/main/java/p/Helper.java
package p;
class Helper {
    String /*@a*/assist() { return "core Helper.assist"; }
    static String shared() { return "shared"; }
    static String /*@h*/pkgPrivate() { return "pkgPrivate"; }
}
class /*@e*/Plain { static String plain() { return "plain"; } }
//// FILE core/src/main/java/p/Entity.java
package p;
import proc.Listed;
@Listed
public class Entity {
    int /*@d*/name = 1;
    static String describe(int v) { int w = v * 2; return /*[f*/"e" + w/*]f*/ + Plain.plain(); }
}
//// FILE app/src/main/java/p/User.java
package p;
public class User {
    public static String use() { return new Helper().assist() + Helper.pkgPrivate() + new Local2().clash() + Api.toApp(); }
    String /*@i*/mine() { return "User.mine"; }
}
class /*@c*/Local2 { String clash() { return "app Local2.clash"; } String assist() { return "app Local2.assist"; } static String shared() { return "app shared"; } }
//// FILE app/src/main/java/app/Main.java
package app;
public class Main { public static void main(String[] args) { System.out.println(p.Api.call()); System.out.println(p.User.use()); } }
