import java.nio.file.*;
public class Dump { public static void main(String[] a) throws Exception {
  StringBuilder s = new StringBuilder("dir " + System.getProperty("user.dir") + "\ncp " + System.getProperty("java.class.path") + "\nx " + System.getProperty("x") + "\n");
  for (String t : a) { s.append("arg "); for (char c : t.toCharArray()) s.append(c < 128 ? "" + c : String.format("\\u%04x", (int) c)); s.append('\n'); }
  Files.writeString(Path.of(System.getProperty("x"), "dump-" + System.nanoTime() + ".txt"), s);
} }
