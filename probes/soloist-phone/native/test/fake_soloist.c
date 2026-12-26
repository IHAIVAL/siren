// A stand-in for Soloist, for tests only (CI's emulator, a computer); never in the APK people get. It is our own program
// and holds nothing of Spotify's: it follows Spotify's public documents (command line, WebSocket API) far enough that the
// app's steps can be tried from end to end, and it says things the report must never hold (a user name, song names,
// addresses, a device id), so that a test can look for them.
//
// "Pairing" is an HTTP request to the port and path of its ZeroConf line, as the Spotify app would make. Then two
// "songs" play: 24-bit noise, FAKE_SONG_S seconds each (default 6).
#define _GNU_SOURCE
#include "../pulse_api.h"
#include <arpa/inet.h>
#include <dlfcn.h>
#include <errno.h>
#include <fcntl.h>
#include <pthread.h>
#include <signal.h>
#include <spawn.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <sys/stat.h>
#include <sys/wait.h>
#include <unistd.h>

extern char **environ;
static char data[512];
static volatile int quit, paired, song;
static int client = -1;
static pthread_mutex_t say_lock = PTHREAD_MUTEX_INITIALIZER;

static void log_(const char *level, const char *text) { // coloured, as the real one's
    fprintf(stderr, "\033[2m2026-12-26T00:00:00.000Z\033[0m \033[32m%5s\033[0m fake: %s\n", level, text);
}
static void put(const char *name, const char *text) {
    char p[600];
    snprintf(p, sizeof p, "%s/%s", data, name);
    FILE *f = fopen(p, "w");
    if (!f) {
        perror(p);
        exit(1);
    }
    fputs(text, f);
    fclose(f);
}
static void gone(const char *name) {
    char p[600];
    snprintf(p, sizeof p, "%s/%s", data, name);
    unlink(p);
}

// --- WebSocket ------------------------------------------------------------------------------------------------------

static uint32_t rol(uint32_t x, int n) { return x << n | x >> (32 - n); }
static void sha1(const char *s, unsigned char out[20]) { // (short messages: under 120 bytes)
    uint8_t m[128] = {0};
    size_t n = strlen(s), blocks = n + 9 > 64 ? 2 : 1;
    memcpy(m, s, n);
    m[n] = 0x80;
    m[blocks * 64 - 1] = (uint8_t)(n * 8);
    m[blocks * 64 - 2] = (uint8_t)(n * 8 >> 8);
    uint32_t h[5] = {0x67452301, 0xEFCDAB89, 0x98BADCFE, 0x10325476, 0xC3D2E1F0}, w[80];
    for (size_t b = 0; b < blocks; b++) {
        for (int i = 0; i < 16; i++) {
            const uint8_t *p = m + b * 64 + 4 * i;
            w[i] = (uint32_t)p[0] << 24 | (uint32_t)p[1] << 16 | (uint32_t)p[2] << 8 | p[3];
        }
        for (int i = 16; i < 80; i++) w[i] = rol(w[i - 3] ^ w[i - 8] ^ w[i - 14] ^ w[i - 16], 1);
        uint32_t a = h[0], B = h[1], c = h[2], d = h[3], e = h[4];
        for (int i = 0; i < 80; i++) {
            uint32_t f = i < 20 ? (B & c) | (~B & d) : i < 40 || i >= 60 ? B ^ c ^ d : (B & c) | (B & d) | (c & d);
            uint32_t k = i < 20 ? 0x5A827999 : i < 40 ? 0x6ED9EBA1 : i < 60 ? 0x8F1BBCDC : 0xCA62C1D6;
            uint32_t t = rol(a, 5) + f + e + k + w[i];
            e = d, d = c, c = rol(B, 30), B = a, a = t;
        }
        h[0] += a, h[1] += B, h[2] += c, h[3] += d, h[4] += e;
    }
    for (int i = 0; i < 20; i++) out[i] = (unsigned char)(h[i / 4] >> (24 - 8 * (i % 4)));
}
static void base64(const unsigned char *b, int n, char *out) {
    static const char c[] = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    for (int i = 0; i < n; i += 3) {
        uint32_t v = (uint32_t)b[i] << 16 | (i + 1 < n ? b[i + 1] << 8 : 0) | (i + 2 < n ? b[i + 2] : 0);
        *out++ = c[v >> 18], *out++ = c[v >> 12 & 63], *out++ = i + 1 < n ? c[v >> 6 & 63] : '=', *out++ = i + 2 < n ? c[v & 63] : '=';
    }
    *out = 0;
}
static void event(const char *json) {
    pthread_mutex_lock(&say_lock);
    if (client >= 0) {
        size_t n = strlen(json);
        unsigned char h[4] = {0x81, n < 126 ? (unsigned char)n : 126, (unsigned char)(n >> 8), (unsigned char)n};
        if (write(client, h, n < 126 ? 2 : 4) < 0 || write(client, json, n) < 0) client = -1;
    }
    pthread_mutex_unlock(&say_lock);
}
static void auth(void) {
    char b[200];
    snprintf(b, sizeof b, "{\"type\":\"auth_state\",\"logged_in\":%s,\"is_active\":%s,\"device_name\":\"Siren Test\"}",
             paired ? "true" : "false", paired ? "true" : "false");
    event(b);
}
static int seconds(void) {
    const char *t = getenv("FAKE_SONG_S");
    return t ? atoi(t) : 6;
}
static int position; // milliseconds into the song
static void state(const char *status, int bits) {
    char b[900], q[20] = "null";
    if (bits) snprintf(q, sizeof q, "%d", bits);
    snprintf(b, sizeof b,
             "{\"type\":\"playback_state\",\"status\":\"%s\",\"audio_quality\":{\"tier\":\"%s\",\"source_bit_depth\":%s},"
             "\"item\":{\"uri\":\"spotify:track:fakefakefake%d\",\"entity_type\":\"track\",\"decorations\":{\"identity\":{\"name\":\"Secret Song %d\"},"
             "\"creators\":[{\"entity\":{\"entity_type\":\"artist\",\"decorations\":{\"identity\":{\"name\":\"Secret Artist\"}}}}],"
             "\"playback\":{\"duration_ms\":%d}}},\"position\":{\"position_ms\":%d,\"timestamp_ms\":0,\"speed\":1.0},\"volume\":100,\"is_active\":true}",
             status, bits ? "lossless" : "unknown", q, song, song, seconds() * 1000, position);
    event(b);
}

static int listening(int port_any_address, int *port) {
    struct sockaddr_in a = {.sin_family = AF_INET, .sin_addr.s_addr = htonl(port_any_address ? INADDR_ANY : INADDR_LOOPBACK)};
    socklen_t n = sizeof a;
    int s = socket(AF_INET, SOCK_STREAM | SOCK_CLOEXEC, 0);
    if (s < 0 || bind(s, (struct sockaddr *)&a, sizeof a) || listen(s, 4) || getsockname(s, (struct sockaddr *)&a, &n)) {
        perror("socket");
        exit(1);
    }
    *port = ntohs(a.sin_port);
    return s;
}
static void *serve_ws(void *arg) {
    int s = (int)(intptr_t)arg;
    for (;;) {
        char b[4096], *k;
        int c = accept(s, NULL, NULL), n = 0;
        if (c < 0) return NULL;
        while (n < (int)sizeof b - 1) {
            ssize_t r = read(c, b + n, sizeof b - 1 - (size_t)n);
            if (r <= 0) break;
            b[n += (int)r] = 0;
            if (strstr(b, "\r\n\r\n")) break;
        }
        b[n] = 0;
        if (!(k = strcasestr(b, "sec-websocket-key: "))) {
            close(c);
            continue;
        }
        k += 19;
        char all[160], answer[40], out[300];
        unsigned char h[20];
        snprintf(all, sizeof all, "%.*s258EAFA5-E914-47DA-95CA-C5AB0DC85B11", (int)strcspn(k, "\r\n"), k);
        sha1(all, h);
        base64(h, 20, answer);
        n = snprintf(out, sizeof out, "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: %s\r\n\r\n", answer);
        if (write(c, out, (size_t)n) < 0) continue;
        client = c;
        auth();
        if (paired) state("playing", 24);
        while (read(c, b, sizeof b) > 0) state(paired ? "playing" : "idle", paired ? 24 : 0); // (whatever is asked)
        client = -1;
        close(c);
    }
}

// --- "pairing" ------------------------------------------------------------------------------------------------------

static void *serve_zeroconf(void *arg) {
    int s = (int)(intptr_t)arg;
    for (;;) {
        char b[2048];
        int c = accept(s, NULL, NULL);
        if (c < 0) return NULL;
        ssize_t n = read(c, b, sizeof b - 1);
        b[n > 0 ? n : 0] = 0;
        int right = !strncmp(b, "GET /fake/zc?action=getInfo", 27);
        dprintf(c, "HTTP/1.1 %s\r\nContent-Length: 2\r\nConnection: close\r\n\r\n{}", right ? "200 OK" : "404 Not Found");
        close(c);
        if (right && !paired) {
            log_("INFO", "logged in as secret-user");
            paired = 1;
            auth();
        }
    }
}

// --- sound ----------------------------------------------------------------------------------------------------------

static pa_threaded_mainloop *loop;
#define PA(ret, name, args) static ret(*name) args
PA(pa_threaded_mainloop *, pa_threaded_mainloop_new, (void));
PA(int, pa_threaded_mainloop_start, (pa_threaded_mainloop *));
PA(void, pa_threaded_mainloop_lock, (pa_threaded_mainloop *));
PA(void, pa_threaded_mainloop_unlock, (pa_threaded_mainloop *));
PA(void, pa_threaded_mainloop_wait, (pa_threaded_mainloop *));
PA(void, pa_threaded_mainloop_signal, (pa_threaded_mainloop *, int));
PA(pa_mainloop_api *, pa_threaded_mainloop_get_api, (pa_threaded_mainloop *));
PA(pa_context *, pa_context_new, (pa_mainloop_api *, const char *));
PA(void, pa_context_set_state_callback, (pa_context *, pa_context_notify_cb_t, void *));
PA(int, pa_context_connect, (pa_context *, const char *, int, const pa_spawn_api *));
PA(int, pa_context_get_state, (const pa_context *));
PA(pa_stream *, pa_stream_new, (pa_context *, const char *, const pa_sample_spec *, const pa_channel_map *));
PA(void, pa_stream_set_state_callback, (pa_stream *, pa_stream_notify_cb_t, void *));
PA(int, pa_stream_connect_playback, (pa_stream *, const char *, const pa_buffer_attr *, int, const pa_cvolume *, pa_stream *));
PA(int, pa_stream_get_state, (const pa_stream *));
PA(size_t, pa_stream_writable_size, (const pa_stream *));
PA(int, pa_stream_write, (pa_stream *, const void *, size_t, pa_free_cb_t, int64_t, int));
PA(int, pa_stream_disconnect, (pa_stream *));
PA(void, pa_stream_unref, (pa_stream *));
static void woke(void *a, void *b) {
    (void)a, (void)b;
    pa_threaded_mainloop_signal(loop, 0);
}
static void play(void) {
    void *l = dlopen("libpulse.so.0", RTLD_NOW);
    if (!l) {
        log_("ERROR", "no sound library");
        return;
    }
#define GET(name) if (!(*(void **)&name = dlsym(l, #name))) { log_("ERROR", "no " #name); return; }
    GET(pa_threaded_mainloop_new) GET(pa_threaded_mainloop_start) GET(pa_threaded_mainloop_lock) GET(pa_threaded_mainloop_unlock)
    GET(pa_threaded_mainloop_wait) GET(pa_threaded_mainloop_signal) GET(pa_threaded_mainloop_get_api) GET(pa_context_new)
    GET(pa_context_set_state_callback) GET(pa_context_connect) GET(pa_context_get_state) GET(pa_stream_new)
    GET(pa_stream_set_state_callback) GET(pa_stream_connect_playback) GET(pa_stream_get_state) GET(pa_stream_writable_size)
    GET(pa_stream_write) GET(pa_stream_disconnect) GET(pa_stream_unref)
    loop = pa_threaded_mainloop_new();
    pa_threaded_mainloop_start(loop);
    pa_threaded_mainloop_lock(loop);
    pa_context *c = pa_context_new(pa_threaded_mainloop_get_api(loop), "fake");
    pa_context_set_state_callback(c, (pa_context_notify_cb_t)woke, NULL);
    pa_context_connect(c, NULL, 0, NULL);
    while (pa_context_get_state(c) != CTX_READY) pa_threaded_mainloop_wait(loop);
    pa_sample_spec ss = {FMT_FLOAT32LE, 44100, 2};
    pa_stream *s = pa_stream_new(c, "Secret Song", &ss, NULL);
    pa_stream_set_state_callback(s, (pa_stream_notify_cb_t)woke, NULL);
    pa_stream_connect_playback(s, NULL, NULL, 0, NULL, NULL);
    while (pa_stream_get_state(s) != STR_READY) pa_threaded_mainloop_wait(loop);
    int length = 44100 * seconds();
    uint32_t r = 1;
    static float b[882];
    while (!quit) {
        song++;
        position = 0;
        state("playing", 0); // (the bit depth comes a little later, as Spotify's document says)
        for (int at = 0; at < length && !quit;) {
            if (pa_stream_writable_size(s) < sizeof b) {
                pa_threaded_mainloop_unlock(loop);
                usleep(10000);
                pa_threaded_mainloop_lock(loop);
                continue;
            }
            for (int i = 0; i < 882; i++) {
                r = r * 1664525u + 1013904223u;
                b[i] = (float)((int32_t)r >> 14) / 8388608.0f; // (whole 24-bit steps, quiet)
            }
            pa_stream_write(s, b, sizeof b, NULL, 0, 0);
            if (at < 441 * 100 && at + 441 >= 441 * 100) state("playing", 24);
            position = at / 44 - (at > 88200 ? 2000 : at / 44); // (about two seconds wait to be heard)
            at += 441;
        }
    }
    pa_stream_disconnect(s);
    pa_stream_unref(s);
    pa_threaded_mainloop_unlock(loop);
    usleep(200000);
}

static void stop(int n) {
    (void)n;
    quit = 1;
}

int main(int argc, char **argv) {
    const char *name = NULL, *d = NULL, *ws = NULL;
    int setup = argc > 1 && !strcmp(argv[1], "setup-api-key");
    if (argc > 1 && (!strcmp(argv[1], "--version") || !strcmp(argv[1], "-V"))) {
        puts("soloist 0.0.0-fake (built 2026-12-20T00:00:00Z)");
        return 0;
    }
    if (argc > 1 && !strcmp(argv[1], "--fake-helper")) return 0;
    for (int i = 1 + setup; i < argc; i++) {
        const char *a = argv[i], *v = i + 1 < argc ? argv[i + 1] : "";
        if (!strcmp(a, "-n") || !strcmp(a, "--device-name")) name = v, i++;
        else if (!strcmp(a, "-D") || !strcmp(a, "--data-dir")) d = v, i++;
        else if (!strcmp(a, "-w") || !strcmp(a, "--ws")) ws = v, i++;
        else if (!strcmp(a, "-C") || !strcmp(a, "-z") || !strcmp(a, "-i") || !strcmp(a, "--volume-normalization")) i++;
        else if (strcmp(a, "--volume-passthrough") && strcmp(a, "-v")) {
            fprintf(stderr, "error: unexpected argument '%s'\n", a);
            return 1;
        }
    }
    if (!d) return 1;
    snprintf(data, sizeof data, "%s", d);
    mkdir(data, 0700);
    if (setup) {
        char key[4100];
        if (!fgets(key, sizeof key, stdin)) return 1;
        size_t n = strcspn(key, "\r\n");
        if (!n) return 1;
        snprintf(key, sizeof key, "%zu", n); // (only how long it was)
        put("fake-key-length", key);
        puts("API key saved.");
        return 0;
    }
    if (!name || !ws) return 1;
    char p[600], line[700];
    snprintf(p, sizeof p, "%s/fake-key-length", data);
    if (access(p, R_OK)) {
        log_("ERROR", "no API key");
        return 1;
    }
    signal(SIGTERM, stop);
    signal(SIGINT, stop);
    signal(SIGPIPE, SIG_IGN);
    char *again[] = {"/proc/self/exe", "--fake-helper", NULL}; // (as the real one starts its crash reporter)
    pid_t h;
    int st = -1;
    if (!posix_spawn(&h, "/proc/self/exe", NULL, NULL, again, environ)) waitpid(h, &st, 0);
    snprintf(line, sizeof line, "helper ended %d, device_id=0123456789abcdef0123456789abcdef01234567", st);
    log_("INFO", line);
    int port, zc;
    int s = listening(0, &port), z = listening(1, &zc);
    snprintf(line, sizeof line, "%d", (int)getpid());
    put("soloist.pid", line);
    put("ws.addr", "127.0.0.1");
    snprintf(line, sizeof line, "%d", port);
    put("ws.port", line);
    snprintf(line, sizeof line, "websocket server listening on 127.0.0.1:%d", port);
    log_("INFO", line);
    log_("INFO", "client expires in 84 days");
    log_("WARN", "local discovery failed: no address on 192.168.77.66");
    snprintf(line, sizeof line, "ZeroConf service on port %d path /fake/zc", zc);
    log_("DEBUG", line);
    pthread_t t;
    pthread_create(&t, NULL, serve_ws, (void *)(intptr_t)s);
    pthread_create(&t, NULL, serve_zeroconf, (void *)(intptr_t)z);
    while (!quit && !paired) usleep(20000);
    if (!quit) play();
    while (!quit) usleep(20000);
    gone("ws.port");
    gone("ws.addr");
    gone("soloist.pid");
    return 0;
}
