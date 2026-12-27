package com.oneuibook.siren.next.lyrics

import java.net.URLEncoder
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/**
 * What the hidden page with Google's results (`GoogleSearch`) is asked, on the phone and the PC alike: where it goes, the script that
 * reads the links off it, and what the script's answer means. Google answers a plain request with a "turn on JavaScript" page.
 */
object GoogleResults {
    /** All of one search, and how long after a look without links the next one is: the page may draw them a moment after it loads. */
    const val TIMEOUT_MS = 9000L
    const val AGAIN_MS = 500L

    fun address(q: String): String = "https://www.google.com/search?hl=ko&num=10&q=" + URLEncoder.encode(q, "UTF-8")

    /** Google asks whether a person is there: never answered by the app. */
    fun robotCheck(address: String): Boolean = "/sorry/" in address

    /** Whether [links], seen at the look with the number [n], are what the search gave. */
    fun enough(links: List<String>, n: Int): Boolean = links.isNotEmpty() || n >= 9

    const val READ = "(function(){" +
        "function out(a){var h=a.href;try{var u=new URL(h);if(u.hostname.indexOf('google.')>=0&&u.pathname=='/url'){h=u.searchParams.get('q')||u.searchParams.get('url')||'';u=new URL(h);}" +
        "if(u.protocol!='https:'&&u.protocol!='http:')return null;var host=u.hostname;" +
        "if(/(^|\\.)(google\\.[a-z.]+|gstatic\\.com|googleusercontent\\.com|googleadservices\\.com|doubleclick\\.net|blogger\\.com)$/.test(host))return null;" +
        "return h;}catch(e){return null;}}" +
        "function pick(as,head){var o=[];for(var i=0;i<as.length;i++){var a=as[i];" +
        "if(head&&!a.querySelector('h3,[role=heading]')&&!(a.closest&&a.closest('h3,[role=heading]')))continue;" +
        "var h=out(a);if(h&&o.indexOf(h)<0)o.push(h);}return o;}" +
        "var all=document.querySelectorAll('a[href]');var box=document.querySelector('#rso')||document.querySelector('#search')||document.querySelector('#main');" +
        "var l=pick(all,true);if(!l.length&&box)l=pick(box.querySelectorAll('a[href]'),false);if(!l.length)l=pick(all,false);" +
        "var s=[];for(var j=0;j<all.length&&s.length<8;j++){var x=all[j].getAttribute('href')||'';if(x.length>70)x=x.substring(0,70);if(s.indexOf(x)<0&&x.indexOf('#')!=0)s.push(x);}" +
        "return JSON.stringify({l:l,t:document.title||'',u:location.host+location.pathname,n:all.length,r:document.querySelectorAll('#rso a[href],[data-ved] a[href]').length,s:s});})()"

    /** The page's answer (a JSON string holding [READ]'s object, or a bare array of links) as links. */
    fun parse(v: String?): List<String> {
        if (v.isNullOrEmpty() || v == "null") return emptyList()
        return runCatching {
            val inner = JSONTokener(v).nextValue() as? String ?: return emptyList()
            val any = JSONTokener(inner).nextValue()
            val arr = (any as? JSONArray) ?: (any as? JSONObject)?.optJSONArray("l") ?: JSONArray()
            (0 until arr.length()).map { arr.getString(it) }.filter { it.startsWith("http") }
        }.getOrDefault(emptyList())
    }
}
