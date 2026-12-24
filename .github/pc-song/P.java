import io.ktor.client.*; import io.ktor.client.engine.java.*; import io.ktor.client.plugins.*; 
import com.metrolist.innertubex.*; import com.metrolist.innertubex.cipher.*; import com.metrolist.innertubex.extraction.*;
import kotlin.Unit; import kotlin.coroutines.EmptyCoroutineContext; import kotlinx.coroutines.*;
import java.util.*;
public class P {
  static long t0=System.nanoTime();
  static void say(String s){ System.out.printf("%6d %s%n",(System.nanoTime()-t0)/1_000_000,s); }
  static class Repo implements PlayerConfigRepository {
    String j="",s="",e=""; long at=0; static final String U="https://raw.githubusercontent.com/MetrolistGroup/faraday/master/registry/player_configs.json";
    public boolean getEnabled(){return true;} public String getSourceUrl(){return U;} public String getDefaultSourceUrl(){return U;}
    public String getCachedJson(){return j;} public void setCachedJson(String v){j=v;}
    public long getCachedAtMs(){return at;} public void setCachedAtMs(long v){at=v;}
    public String getCachedSourceUrl(){return s;} public void setCachedSourceUrl(String v){s=v;}
    public String getCachedEtag(){return e;} public void setCachedEtag(String v){e=v;}
  }
  public static void main(String[] a) throws Exception {
    HttpClient http = HttpClientKt.HttpClient(Java.INSTANCE, c -> { 
       c.engine(x -> { if (System.getProperty("h1")!=null) ((JavaHttpConfig)x).setProtocolVersion(java.net.http.HttpClient.Version.HTTP_1_1); return Unit.INSTANCE; });
       c.install(HttpTimeoutKt.getHttpTimeout(), t -> { ((HttpTimeoutConfig)t).setRequestTimeoutMillis(30000L); ((HttpTimeoutConfig)t).setConnectTimeoutMillis(15000L); ((HttpTimeoutConfig)t).setSocketTimeoutMillis(20000L); return Unit.INSTANCE; });
       c.install(io.ktor.client.plugins.contentnegotiation.ContentNegotiationKt.getContentNegotiation(), t -> { io.ktor.serialization.kotlinx.json.JsonSupportKt.json((io.ktor.serialization.Configuration)t, kotlinx.serialization.json.JsonKt.Json(kotlinx.serialization.json.Json.Default, b -> { b.setIgnoreUnknownKeys(true); b.setExplicitNulls(false); b.setEncodeDefaults(true); return Unit.INSTANCE; }), io.ktor.http.ContentType.Application.INSTANCE.getJson()); return Unit.INSTANCE; });
       c.setExpectSuccess(false); return Unit.INSTANCE; });
    InnerTubeLogger log = e -> say("  "+e.getLevel()+" "+e.getTag()+": "+e.getMessage()+" "+e.getDetails());
    InnerTube inner = new InnerTube(http, (l,c)->Unit.INSTANCE, log);
    Repo repo = new Repo();
    RemotePlayerConfigStore store = new RemotePlayerConfigStore(http, repo, log);
    YouTubeCipherService cipher = new YouTubeCipherService(http, store, log);
    if (System.getProperty("cookie")!=null) inner.setCookie(System.getProperty("cookie"));
    InnerTubeExtractor ex = new InnerTubeExtractor(new YtConfigParserImpl(http, inner, store, log, cipher), cipher, inner, null, null, com.metrolist.innertubex.extraction.strategy.ClientHealthMonitor.Companion.getNONE(), log);
    inner.setLocale(new com.metrolist.innertubex.models.YouTubeLocale("KR","ko"));
    boolean in = System.getProperty("cookie")!=null;
    ContentHints hints = new ContentHints().withPremium(in).withStreamCapabilities(false,false,true,false,true);
    for (int i=0;i<Integer.getInteger("n",1);i++) for (String v : a) {
      say("song "+v); long t=System.nanoTime();
      Thread w = new Thread(() -> { try { for (int k=0;k<3;k++) { Thread.sleep(k==0?6000:8000); say("STILL "+v); Thread.getAllStackTraces().forEach((th,st)->{ if (st.length>0) { System.out.println("   ["+th.getName()+"] "+th.getState()); for (int q=0;q<Math.min(14,st.length);q++) System.out.println("       "+st[q]); } }); } } catch (InterruptedException e) {} }); w.setDaemon(true); w.start();
      try { ExtractedStream r = (ExtractedStream) BuildersKt.runBlocking(EmptyCoroutineContext.INSTANCE, (s,c)->ex.extract(v, hints, Set.of(), in ? AudioQuality.HIGH : AudioQuality.AUTO, "abcdefghijklmnop", (kotlin.coroutines.Continuation)c)); say("GOT "+(System.nanoTime()-t)/1000000+" ms "+(r==null?null:r.getProfileId()+" "+r.getItag())); }
      catch(Throwable x){ say("FAILED "+(System.nanoTime()-t)/1000000+" ms "+x.toString().replaceAll("https?://\\S+","<url>")); }
      w.interrupt();
    }
    System.exit(0);
  }
}
