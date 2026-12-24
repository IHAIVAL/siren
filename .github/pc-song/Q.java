import java.net.URI; import java.net.http.*; import java.nio.ByteBuffer; import java.util.*; import java.util.concurrent.*;
/** The watch page as Ktor's Java engine asks for it: one more buffer list only once a buffer with something in it was used up. */
public class Q {
  public static void main(String[] a) throws Exception {
    for (boolean ktor : new boolean[]{true, false}) {
      HttpClient c = HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(10)).build();
      for (String v : a) {
        var b = HttpRequest.newBuilder(URI.create("https://www.youtube.com/watch?v=" + v + "&bpctr=9999999999&has_verified=1")).header("User-Agent", com.metrolist.innertubex.models.YouTubeClient.USER_AGENT_WEB).header("Accept-Language", "ko-KR,ko;q=0.9").header("Accept-Encoding", "gzip").build();
        long[] n = new long[4]; CompletableFuture<String> over = new CompletableFuture<>(); long t = System.nanoTime();
        c.sendAsync(b, i -> new HttpResponse.BodySubscriber<String>() {
          Flow.Subscription s;
          public CompletionStage<String> getBody() { return CompletableFuture.completedStage(i.statusCode() + " " + i.version()); }
          public void onSubscribe(Flow.Subscription x) { s = x; x.request(2); }
          public void onNext(List<ByteBuffer> l) { n[0]++; int full = 0; for (var q : l) { n[2] += q.remaining(); if (q.hasRemaining()) full++; } if (full == 0) n[1]++; if (full > 0 || !ktor) s.request(1); }
          public void onError(Throwable e) { over.complete("error " + e); }
          public void onComplete() { over.complete("complete"); }
        }).thenAccept(r -> n[3] = (System.nanoTime() - t) / 1000000);
        String end; try { end = over.get(8, TimeUnit.SECONDS); } catch (TimeoutException e) { end = "STALLED"; }
        System.out.println((ktor ? "as ktor asks " : "asked again  ") + v + ": " + end + ", lists " + n[0] + ", of them empty " + n[1] + ", bytes " + n[2] + ", " + (System.nanoTime() - t) / 1000000 + " ms");
      }
    }
    System.exit(0);
  }
}
