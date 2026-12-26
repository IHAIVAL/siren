import java.io.*; import java.nio.file.*; import java.security.KeyStore; import java.util.*; import javax.net.ssl.*;
public class Serve {
    public static void main(String[] a) throws Exception {
        String song = Files.readString(Path.of(a[2]));
        KeyStore k = KeyStore.getInstance("PKCS12");
        try (var in = new FileInputStream(a[0])) { k.load(in, a[1].toCharArray()); }
        var keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()); keys.init(k, a[1].toCharArray());
        var c = SSLContext.getInstance("TLS"); c.init(keys.getKeyManagers(), null, null);
        var server = c.getServerSocketFactory().createServerSocket(8444, 50, java.net.InetAddress.getLoopbackAddress());
        long from = System.nanoTime();
        while (true) {
            var s = server.accept();
            var t = new Thread(() -> { try (s) {
                s.setSoTimeout(10000);
                var r = new BufferedReader(new InputStreamReader(s.getInputStream()));
                String first = r.readLine(); if (first == null) { System.out.println("closed without a word"); return; }
                String path = first.split(" ")[1];
                for (String l; (l = r.readLine()) != null && !l.isEmpty(); ) {}
                System.out.println((System.nanoTime() - from) / 1000000 + " " + path);
                byte[] b = (path.startsWith("/song") ? song : "").getBytes("UTF-8");
                var o = s.getOutputStream();
                o.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " + b.length + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").getBytes()); o.write(b); o.flush();
            } catch (Exception e) { System.out.println((System.nanoTime() - from) / 1000000 + " " + e); } });
            t.setDaemon(true); t.start();
        }
    }
}
// with the antivirus on, and as released
// the whole app
// once more, with one type of event
