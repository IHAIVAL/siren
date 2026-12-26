// Our own small Linux program (docs/SOLOIST_PHONE_PLAN.md 10.3 라), run in Soloist's place in the first step: it does the
// things a Linux player does that an Android app's sandbox could stop, one line each ("check NAME ok" or "check NAME
// errno N"), and plays one second of a quiet 440 Hz tone through libpulse.so.0. Exit code: how many failed.
#define _GNU_SOURCE
#include <arpa/inet.h>
#include <dlfcn.h>
#include <errno.h>
#include <fcntl.h>
#include <ifaddrs.h>
#include <math.h>
#include <netdb.h>
#include <pthread.h>
#include <signal.h>
#include <spawn.h>
#include <stdatomic.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/epoll.h>
#include <sys/eventfd.h>
#include <sys/mman.h>
#include <sys/socket.h>
#include <sys/syscall.h>
#include <sys/wait.h>
#include <unistd.h>
#include "pulse_api.h"

extern char **environ;
static int failed;

static void result(const char *name, int err) {
    if (err) {
        failed++;
        printf("check %s errno %d\n", name, err);
    } else printf("check %s ok\n", name);
    fflush(stdout);
}

static void *add(void *p) {
    atomic_fetch_add((atomic_int *)p, 1);
    return NULL;
}
static int threads(void) {
    atomic_int n = 0;
    pthread_t t[4];
    for (int i = 0; i < 4; i++) {
        int e = pthread_create(&t[i], NULL, add, &n);
        if (e) return e;
    }
    for (int i = 0; i < 4; i++) pthread_join(t[i], NULL);
    return n == 4 ? 0 : EIO;
}

static void *dial(void *p) {
    int fd = socket(AF_INET, SOCK_STREAM | SOCK_CLOEXEC, 0);
    if (fd >= 0 && connect(fd, p, sizeof(struct sockaddr_in)) == 0 && write(fd, "x", 1) == 1) {}
    if (fd >= 0) close(fd);
    return NULL;
}
// raw: the system call itself, as a program that does not go through our guard would make it
static int accepting(int raw) {
    struct sockaddr_in a = {.sin_family = AF_INET, .sin_addr.s_addr = htonl(INADDR_LOOPBACK)};
    socklen_t n = sizeof a;
    int s = socket(AF_INET, SOCK_STREAM | SOCK_CLOEXEC, 0), e = 0;
    if (s < 0) return errno;
    if (bind(s, (struct sockaddr *)&a, sizeof a) || listen(s, 1) || getsockname(s, (struct sockaddr *)&a, &n)) e = errno;
    else {
        pthread_t t;
        if ((e = pthread_create(&t, NULL, dial, &a)) == 0) {
            char c;
            int fd = raw ? (int)syscall(SYS_accept, s, NULL, NULL) : accept(s, NULL, NULL);
            if (fd < 0) e = errno;
            else {
                if (read(fd, &c, 1) != 1) e = errno ? errno : EIO;
                close(fd);
            }
            pthread_join(t, NULL);
        }
    }
    close(s);
    return e;
}

static int resolve(const char *name) {
    struct addrinfo hint = {.ai_family = AF_INET, .ai_socktype = SOCK_STREAM}, *r = NULL;
    int e = getaddrinfo(name, "443", &hint, &r);
    if (r) freeaddrinfo(r);
    return e == EAI_SYSTEM ? errno : e ? 1000 - e : 0; // (1000 and up: a resolver's own code)
}

static int addresses(void) {
    struct ifaddrs *a, *i;
    int n = 0;
    if (getifaddrs(&a)) return errno;
    for (i = a; i; i = i->ifa_next) if (i->ifa_addr && i->ifa_addr->sa_family == AF_INET) n++;
    freeifaddrs(a);
    return n ? 0 : ENOENT;
}

static int forking(void) {
    int st;
    pid_t p = fork();
    if (p < 0) return errno;
    if (p == 0) _exit(threads() ? 1 : 7);
    if (waitpid(p, &st, 0) < 0) return errno;
    return WIFEXITED(st) && WEXITSTATUS(st) == 7 ? 0 : WIFSIGNALED(st) ? 2000 + WTERMSIG(st) : EIO; // (2000 and up: a signal)
}

static int again(void) {
    char *argv[] = {"/proc/self/exe", "again", NULL};
    pid_t p;
    int st, e = posix_spawn(&p, "/proc/self/exe", NULL, NULL, argv, environ);
    if (e) return e;
    if (waitpid(p, &st, 0) < 0) return errno;
    return WIFEXITED(st) && WEXITSTATUS(st) == 7 ? 0 : WIFSIGNALED(st) ? 2000 + WTERMSIG(st) : 3000 + WEXITSTATUS(st);
}

// a program that sets its own handler for SIGSYS and blocks every signal: the net under it has to hold
static int blocked_signals(void) {
    struct sigaction a = {.sa_handler = SIG_DFL};
    sigset_t all, old;
    sigfillset(&all);
    sigaction(SIGSYS, &a, NULL);
    pthread_sigmask(SIG_BLOCK, &all, &old);
    int e = accepting(1);
    pthread_sigmask(SIG_SETMASK, &old, NULL);
    return e;
}

static int files(void) {
    char p[256];
    const char *d = getenv("SLR_CHECK_DIR");
    int e = 0;
    snprintf(p, sizeof p, "%s/check.tmp", d ? d : ".");
    int fd = open(p, O_RDWR | O_CREAT | O_CLOEXEC, 0600);
    if (fd < 0) return errno;
    struct flock l = {.l_type = F_WRLCK, .l_whence = SEEK_SET};
    if (ftruncate(fd, 65536) || fcntl(fd, F_SETLK, &l) || posix_fallocate(fd, 0, 65536)) e = errno;
    void *m = e ? MAP_FAILED : mmap(NULL, 65536, PROT_READ | PROT_WRITE, MAP_SHARED, fd, 0);
    if (!e && m == MAP_FAILED) e = errno;
    else if (!e) munmap(m, 65536);
    close(fd);
    unlink(p);
    return e;
}

static int events(void) {
    int e = epoll_create1(EPOLL_CLOEXEC), v = eventfd(1, EFD_CLOEXEC | EFD_NONBLOCK);
    struct epoll_event want = {.events = EPOLLIN}, got;
    int bad = e < 0 || v < 0 || epoll_ctl(e, EPOLL_CTL_ADD, v, &want) || epoll_wait(e, &got, 1, 1000) != 1 ? errno ? errno : EIO : 0;
    close(e);
    close(v);
    return bad;
}

// --- the tone -------------------------------------------------------------------------------------------------------

#define F(type, name, args) type (*name) args
static struct {
    F(pa_threaded_mainloop *, mainloop_new, (void));
    F(int, start, (pa_threaded_mainloop *));
    F(void, stop, (pa_threaded_mainloop *));
    F(void, mainloop_free, (pa_threaded_mainloop *));
    F(void, lock, (pa_threaded_mainloop *));
    F(void, unlock, (pa_threaded_mainloop *));
    F(void, wait, (pa_threaded_mainloop *));
    F(void, wake, (pa_threaded_mainloop *, int));
    F(pa_mainloop_api *, get_api, (pa_threaded_mainloop *));
    F(pa_context *, context_new, (pa_mainloop_api *, const char *));
    F(void, context_on_state, (pa_context *, pa_context_notify_cb_t, void *));
    F(int, context_connect, (pa_context *, const char *, int, const pa_spawn_api *));
    F(int, context_state, (const pa_context *));
    F(void, context_disconnect, (pa_context *));
    F(void, context_unref, (pa_context *));
    F(pa_stream *, stream_new, (pa_context *, const char *, const pa_sample_spec *, const pa_channel_map *));
    F(void, stream_on_state, (pa_stream *, pa_stream_notify_cb_t, void *));
    F(void, stream_on_started, (pa_stream *, pa_stream_notify_cb_t, void *));
    F(int, stream_connect, (pa_stream *, const char *, const pa_buffer_attr *, int, const pa_cvolume *, pa_stream *));
    F(int, stream_state, (const pa_stream *));
    F(size_t, writable, (const pa_stream *));
    F(int, write, (pa_stream *, const void *, size_t, pa_free_cb_t, int64_t, int));
    F(pa_operation *, drain, (pa_stream *, pa_stream_success_cb_t, void *));
    F(int, op_state, (const pa_operation *));
    F(void, op_unref, (pa_operation *));
    F(int, stream_disconnect, (pa_stream *));
    F(void, stream_unref, (pa_stream *));
} P;
static const char *const names[] = {
    "pa_threaded_mainloop_new", "pa_threaded_mainloop_start", "pa_threaded_mainloop_stop", "pa_threaded_mainloop_free",
    "pa_threaded_mainloop_lock", "pa_threaded_mainloop_unlock", "pa_threaded_mainloop_wait", "pa_threaded_mainloop_signal",
    "pa_threaded_mainloop_get_api", "pa_context_new", "pa_context_set_state_callback", "pa_context_connect",
    "pa_context_get_state", "pa_context_disconnect", "pa_context_unref", "pa_stream_new", "pa_stream_set_state_callback",
    "pa_stream_set_started_callback", "pa_stream_connect_playback", "pa_stream_get_state", "pa_stream_writable_size",
    "pa_stream_write", "pa_stream_drain", "pa_operation_get_state", "pa_operation_unref", "pa_stream_disconnect",
    "pa_stream_unref"};
static pa_threaded_mainloop *loop;
static int started;
static void woke(void *a, void *b) {
    (void)a, (void)b;
    P.wake(loop, 0);
}
static void on_started(pa_stream *s, void *d) {
    (void)s, (void)d;
    started = 1;
    P.wake(loop, 0);
}
static void on_drained(pa_stream *s, int ok, void *d) {
    (void)s, (void)ok, (void)d;
    P.wake(loop, 0);
}

static int tone(double seconds) {
    void *lib = dlopen("libpulse.so.0", RTLD_NOW | RTLD_LOCAL);
    if (!lib) {
        printf("check dlopen: %s\n", dlerror());
        return ENOENT;
    }
    _Static_assert(sizeof P == sizeof names / sizeof *names * sizeof(void *), "a name for each");
    for (size_t i = 0; i < sizeof names / sizeof *names; i++)
        if (!(((void **)&P)[i] = dlsym(lib, names[i]))) return ENOSYS;
    loop = P.mainloop_new();
    if (!loop || P.start(loop)) return EAGAIN;
    P.lock(loop);
    pa_context *c = P.context_new(P.get_api(loop), "check");
    P.context_on_state(c, (pa_context_notify_cb_t)woke, NULL);
    if (P.context_connect(c, NULL, 0, NULL)) return ECONNREFUSED;
    while (P.context_state(c) != CTX_READY) P.wait(loop);
    pa_sample_spec ss = {FMT_FLOAT32LE, 44100, 2};
    pa_buffer_attr at = {~0u, 44100 * 8 / 2, ~0u, ~0u, ~0u}; // half a second
    pa_stream *s = P.stream_new(c, "tone", &ss, NULL);
    P.stream_on_state(s, (pa_stream_notify_cb_t)woke, NULL);
    P.stream_on_started(s, on_started, NULL);
    if (P.stream_connect(s, NULL, &at, 0, NULL, NULL)) return EPROTO;
    while (P.stream_state(s) == STR_CREATING) P.wait(loop);
    if (P.stream_state(s) != STR_READY) return EPIPE;
    const int total = (int)(44100 * seconds), edge = 2205;
    static float b[2 * 441];
    for (int done = 0; done < total;) { // written as a player does: as much as there is room for
        size_t room = P.writable(s) / 8;
        if (room < 441) {
            P.unlock(loop);
            usleep(5000);
            P.lock(loop);
            continue;
        }
        int n = total - done < 441 ? total - done : 441;
        for (int i = 0; i < n; i++) {
            int at_ = done + i, left = total - at_;
            double fade = at_ < edge ? (double)at_ / edge : left < edge ? (double)left / edge : 1;
            // whole 24-bit steps, as lossless music has: the app's counting is checked with it
            float v = (float)(lrint(sin(2 * M_PI * 440 * at_ / 44100) * 0.25 * fade * 8388607) / 8388608.0);
            b[2 * i] = b[2 * i + 1] = v;
        }
        if (P.write(s, b, (size_t)n * 8, NULL, 0, 0)) return EIO;
        done += n;
    }
    pa_operation *o = P.drain(s, on_drained, NULL);
    while (P.op_state(o) == OP_RUNNING) P.wait(loop);
    P.op_unref(o);
    P.stream_disconnect(s);
    while (P.stream_state(s) != STR_TERMINATED) P.wait(loop);
    P.stream_unref(s);
    P.context_disconnect(c);
    P.context_unref(c);
    P.unlock(loop);
    P.stop(loop);
    P.mainloop_free(loop);
    return started ? 0 : EIO;
}

int main(int argc, char **argv) {
    if (argc > 1 && !strcmp(argv[1], "again")) return threads() ? 1 : 7;
    result("start", 0);
    result("threads", threads());
    result("fork", forking());
    result("again", again());
    result("files", files());
    result("events", events());
    result("accept", accepting(0));
    result("accept-raw", accepting(1));
    result("signals-blocked", blocked_signals());
    result("addresses", addresses());
    const char *name = getenv("SLR_CHECK_NAME");
    if (name) result("names", resolve(name));
    result("ld-env-gone", getenv("LD_PRELOAD") || getenv("LD_LIBRARY_PATH") ? EIO : 0);
    result("tone", tone(1));
    usleep(300000); // (the stand-in's last lines)
    printf("check done %d\n", failed);
    return failed;
}
