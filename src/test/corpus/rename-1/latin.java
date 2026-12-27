// ATTACK uml rename --new-name größe
// ATTACK greek rename --new-name αβγ
// ATTACK asc rename --new-name total
//// FILE pom.xml
<project xmlns="http://maven.apache.org/POM/4.0.0"><modelVersion>4.0.0</modelVersion><groupId>t</groupId><artifactId>a</artifactId><version>1</version>
<properties><maven.compiler.release>25</maven.compiler.release><project.build.sourceEncoding>ISO-8859-1</project.build.sourceEncoding></properties></project>
//// FILE src/main/java/Main.java
public class Main {
  static int /*@uml*/size = 1; static int /*@greek*/len = 2; static int /*@asc*/cnt = 3;
  public static void main(String[] a) { for (var f : Main.class.getDeclaredFields()) System.out.println(f.getName().length() > 0); System.out.println(size + len + cnt); }
}
