// The sound stand-in (docs/SOLOIST_PHONE_PLAN.md 10.3 다): a libpulse.so.0 for a phone that has no PulseAudio. The
// program opens a stream and writes its sound as it would on Linux; every byte goes, unchanged and in order, through a
// pipe (SLR_PULSE_FIFO) to the app, which plays it. The app reads as fast as it plays, so a full pipe is what paces the
// program. Nothing is written to a file and nothing is thrown away unless the program itself asks for it (flush,
// disconnect). Volumes are not applied here: they are passed to the app as a number.
//
// The public names are PulseAudio's, the code is not (pulse_api.h). Names that only few programs use are in
// pulse_stubs.h: they answer "not supported" and say so on standard error, so a report shows what is missing.
//
// The program asks many times a second what is heard right now. The answer counts what is unread in the pipe and what the
// app says it still holds, one number in a small file (SLR_PULSE_AHEAD; soloist-runtime/README.md).
//
// What goes through the pipe: 16 bytes (magic, kind | stream << 16, a, b), all little-endian, then a bytes for DATA.
#define _GNU_SOURCE
#include "pulse_api.h"
#include <errno.h>
#include <fcntl.h>
#include <math.h>
#include <pthread.h>
#include <signal.h>
#include <stdarg.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <time.h>
#include <unistd.h>

#define OUT __attribute__((visibility("default")))
#define MAGIC 0x31524c53u // "SLR1"
enum { M_OPEN = 1, M_DATA, M_PAUSE, M_FLUSH, M_CLOSE, M_VOLUME, M_UNDERRUN };
#define PIECE 8192
#define AHEAD_MOST 10000000u // microseconds

__attribute__((format(printf, 1, 2))) static void say(const char *f, ...) {
    char b[200];
    int keep = errno, n = snprintf(b, sizeof b, "slr: ");
    va_list a;
    va_start(a, f);
    n += vsnprintf(b + n, sizeof b - (size_t)n - 1, f, a);
    va_end(a);
    if (n > (int)sizeof b - 2) n = sizeof b - 2;
    b[n++] = '\n';
    if (write(2, b, (size_t)n) < 0) {}
    errno = keep;
}

// --- which calls were used, and how often ---------------------------------------------------------------------------

struct hit {
    const char *name;
    unsigned long n;
    struct hit *next;
};
static struct hit *hits;
static void hit(struct hit *h) {
    if (__atomic_fetch_add(&h->n, 1, __ATOMIC_RELAXED)) return;
    h->next = __atomic_load_n(&hits, __ATOMIC_RELAXED);
    while (!__atomic_compare_exchange_n(&hits, &h->next, h, 1, __ATOMIC_RELEASE, __ATOMIC_RELAXED)) {}
}
#define HIT() do { static struct hit h_ = {__func__, 0, 0}; hit(&h_); } while (0)
static void tell_hits(void) {
    for (struct hit *h = __atomic_load_n(&hits, __ATOMIC_ACQUIRE); h; h = h->next)
        say("pulse %s %lu", h->name, __atomic_load_n(&h->n, __ATOMIC_RELAXED));
}

// --- time and sample arithmetic -------------------------------------------------------------------------------------

static pa_usec_t now(void) {
    struct timespec t;
    clock_gettime(CLOCK_MONOTONIC, &t);
    return (pa_usec_t)t.tv_sec * 1000000u + (pa_usec_t)t.tv_nsec / 1000u;
}

static size_t size_of_format(int f) {
    switch (f) {
        case FMT_U8: case FMT_ALAW: case FMT_ULAW: return 1;
        case FMT_S16LE: case FMT_S16BE: return 2;
        case FMT_S24LE: case FMT_S24BE: return 3;
        case FMT_FLOAT32LE: case FMT_FLOAT32BE: case FMT_S32LE: case FMT_S32BE: case FMT_S24_32LE: case FMT_S24_32BE: return 4;
        default: return 0;
    }
}
static int spec_ok(const pa_sample_spec *s) {
    return s && size_of_format(s->format) && s->rate > 0 && s->rate <= 48000u * 16u && s->channels > 0 &&
           s->channels <= PA_CHANNELS_MAX_;
}
static size_t frame(const pa_sample_spec *s) { return size_of_format(s->format) * s->channels; }
static pa_usec_t to_usec(uint64_t bytes, const pa_sample_spec *s) { return bytes / frame(s) * 1000000u / s->rate; }
static size_t to_bytes(pa_usec_t t, const pa_sample_spec *s) { return (size_t)(t * s->rate / 1000000u) * frame(s); }

// --- objects --------------------------------------------------------------------------------------------------------

struct event {
    struct event *next;
    void (*run)(struct event *);
    pa_context *c;
    pa_stream *s;
    pa_operation *o;
    void *cb, *data;
    long a, b;
};

struct pa_threaded_mainloop {
    pa_mainloop_api api; // first: its userdata points back here
    int refs;
    pthread_mutex_t lock; // recursive, as PulseAudio's: a callback may take it again
    pthread_cond_t work, signal, accept;
    pthread_t thread;
    int started, quit, waiting, to_accept, retval;
    struct event *head, *tail;
};

struct pa_operation {
    int refs, state;
    pa_threaded_mainloop *m;
    pa_operation_notify_cb_t cb;
    void *data;
};

struct pa_context {
    int refs, state, err, hidden_loop;
    pa_threaded_mainloop *m;
    pa_context_notify_cb_t on_state;
    void *on_state_data;
    pa_context_subscribe_cb_t on_event;
    void *on_event_data;
    int mask;
    uint32_t next;
    pa_stream *streams;
};

struct piece {
    struct piece *next;
    size_t n, at;
    unsigned char b[];
};

struct notify {
    pa_stream_notify_cb_t f;
    void *data;
};

struct pa_stream {
    int refs, state, corked, playing, ending, draining, no_prebuf, pumping;
    pa_context *c;
    pa_stream *sibling;
    uint32_t index;
    pa_sample_spec spec;
    pa_channel_map map;
    pa_buffer_attr attr;
    pa_cvolume volume;
    int volume_new, flushed;
    struct notify on_state, on_started, on_underflow, on_overflow, on_latency, on_moved, on_suspended, on_attr;
    pa_stream_request_cb_t on_write;
    void *on_write_data;
    int asked; // a write request is on its way to the program
    struct piece *head, *tail;
    size_t queued;
    int64_t written, handed, since_underrun;
    pa_usec_t last_write;
    pa_timing_info timing;
    pthread_t pump;
    pthread_cond_t wake;
    pa_operation *drain;
    pa_stream_success_cb_t drain_cb;
    void *drain_data;
    void *lent; // pa_stream_begin_write
    int pipe; // the pump's end, for asking how much of it is still unread
};

static void lock(pa_threaded_mainloop *m) { pthread_mutex_lock(&m->lock); }
static void unlock(pa_threaded_mainloop *m) { pthread_mutex_unlock(&m->lock); }

static void loop_unref(pa_threaded_mainloop *m) {
    if (__atomic_sub_fetch(&m->refs, 1, __ATOMIC_ACQ_REL)) return;
    pthread_mutex_destroy(&m->lock);
    free(m);
}
static void ctx_unref(pa_context *c) {
    if (__atomic_sub_fetch(&c->refs, 1, __ATOMIC_ACQ_REL)) return;
    loop_unref(c->m);
    free(c);
}
static void drop_queue(pa_stream *s) {
    while (s->head) {
        struct piece *p = s->head;
        s->head = p->next;
        free(p);
    }
    s->tail = NULL;
    s->queued = 0;
}
static void str_unref(pa_stream *s) {
    if (__atomic_sub_fetch(&s->refs, 1, __ATOMIC_ACQ_REL)) return;
    drop_queue(s);
    free(s->lent);
    pthread_cond_destroy(&s->wake);
    ctx_unref(s->c);
    free(s);
}
static void op_unref(pa_operation *o) {
    if (!__atomic_sub_fetch(&o->refs, 1, __ATOMIC_ACQ_REL)) free(o);
}
#define REF(x) ({ __typeof__(x) x_ = (x); __atomic_add_fetch(&x_->refs, 1, __ATOMIC_RELAXED); x_; })

// two references: the program's and the event's that completes it
static pa_operation *op_new(pa_threaded_mainloop *m) {
    pa_operation *o = calloc(1, sizeof *o);
    o->refs = 2;
    o->m = m;
    return o;
}
static void op_done(pa_operation *o) {
    if (o->state == OP_RUNNING) {
        o->state = OP_DONE;
        if (o->cb) o->cb(o, o->data);
    }
}

// every callback runs on the loop's thread with the lock held, as with PulseAudio. Called with the lock held
static struct event *post(pa_threaded_mainloop *m, void (*run)(struct event *), pa_context *c, pa_stream *s, pa_operation *o) {
    struct event *e = calloc(1, sizeof *e);
    e->run = run;
    if (c) e->c = REF(c);
    if (s) e->s = REF(s);
    e->o = o;
    if (m->tail) m->tail->next = e;
    else m->head = e;
    m->tail = e;
    pthread_cond_signal(&m->work);
    return e;
}

static void *loop_main(void *arg) {
    pa_threaded_mainloop *m = arg;
    pthread_setname_np(pthread_self(), "slr-pulse");
    lock(m);
    while (!m->quit) {
        struct event *e = m->head;
        if (!e) {
            pthread_cond_wait(&m->work, &m->lock);
            continue;
        }
        m->head = e->next;
        if (!m->head) m->tail = NULL;
        e->run(e);
        if (e->o) op_unref(e->o);
        if (e->s) str_unref(e->s);
        if (e->c) ctx_unref(e->c);
        free(e);
    }
    unlock(m);
    loop_unref(m);
    return NULL;
}

// --- pa_threaded_mainloop -------------------------------------------------------------------------------------------

static void *api_none(void) {
    static int told;
    if (!__atomic_exchange_n(&told, 1, __ATOMIC_RELAXED)) say("pulse: the loop's own calls are used, not supported");
    return NULL;
}
static void api_quit(pa_mainloop_api *a, int retval) { ((pa_threaded_mainloop *)a->userdata)->retval = retval; }

OUT pa_threaded_mainloop *pa_threaded_mainloop_new(void) {
    HIT();
    pa_threaded_mainloop *m = calloc(1, sizeof *m);
    pthread_mutexattr_t a;
    pthread_mutexattr_init(&a);
    pthread_mutexattr_settype(&a, PTHREAD_MUTEX_RECURSIVE);
    pthread_mutex_init(&m->lock, &a);
    pthread_mutexattr_destroy(&a);
    pthread_cond_init(&m->work, NULL);
    pthread_cond_init(&m->signal, NULL);
    pthread_cond_init(&m->accept, NULL);
    m->refs = 1;
    m->api = (pa_mainloop_api){
        .userdata = m, .io_new = (void *)api_none, .io_enable = (void *)api_none, .io_free = (void *)api_none,
        .io_set_destroy = (void *)api_none, .time_new = (void *)api_none, .time_restart = (void *)api_none,
        .time_free = (void *)api_none, .time_set_destroy = (void *)api_none, .defer_new = (void *)api_none,
        .defer_enable = (void *)api_none, .defer_free = (void *)api_none, .defer_set_destroy = (void *)api_none,
        .quit = api_quit};
    return m;
}
OUT int pa_threaded_mainloop_start(pa_threaded_mainloop *m) {
    HIT();
    if (m->started) return -1;
    m->quit = 0;
    REF(m);
    if (pthread_create(&m->thread, NULL, loop_main, m)) {
        loop_unref(m);
        return -1;
    }
    m->started = 1;
    return 0;
}
OUT void pa_threaded_mainloop_stop(pa_threaded_mainloop *m) {
    HIT();
    if (!m->started) return;
    lock(m);
    m->quit = 1;
    pthread_cond_signal(&m->work);
    unlock(m);
    pthread_join(m->thread, NULL);
    m->started = 0;
}
OUT void pa_threaded_mainloop_free(pa_threaded_mainloop *m) {
    HIT();
    pa_threaded_mainloop_stop(m);
    loop_unref(m);
}
OUT void pa_threaded_mainloop_lock(pa_threaded_mainloop *m) {
    HIT();
    lock(m);
}
OUT void pa_threaded_mainloop_unlock(pa_threaded_mainloop *m) {
    HIT();
    unlock(m);
}
OUT void pa_threaded_mainloop_wait(pa_threaded_mainloop *m) {
    HIT();
    m->waiting++;
    pthread_cond_wait(&m->signal, &m->lock);
    m->waiting--;
}
OUT void pa_threaded_mainloop_signal(pa_threaded_mainloop *m, int wait_for_accept) {
    HIT();
    pthread_cond_broadcast(&m->signal);
    if (wait_for_accept) {
        m->to_accept++;
        while (m->to_accept > 0) pthread_cond_wait(&m->accept, &m->lock);
    }
}
OUT void pa_threaded_mainloop_accept(pa_threaded_mainloop *m) {
    HIT();
    if (m->to_accept > 0) m->to_accept--;
    pthread_cond_signal(&m->accept);
}
OUT int pa_threaded_mainloop_get_retval(const pa_threaded_mainloop *m) { HIT(); return m->retval; }
OUT pa_mainloop_api *pa_threaded_mainloop_get_api(pa_threaded_mainloop *m) { HIT(); return &m->api; }
OUT int pa_threaded_mainloop_in_thread(pa_threaded_mainloop *m) {
    HIT();
    return m->started && pthread_equal(pthread_self(), m->thread);
}
OUT void pa_threaded_mainloop_set_name(pa_threaded_mainloop *m, const char *name) { HIT(); (void)m; (void)name; }

// --- pa_operation ---------------------------------------------------------------------------------------------------

OUT pa_operation *pa_operation_ref(pa_operation *o) { HIT(); return REF(o); }
OUT void pa_operation_unref(pa_operation *o) { HIT(); op_unref(o); }
OUT void pa_operation_cancel(pa_operation *o) {
    HIT();
    lock(o->m);
    if (o->state == OP_RUNNING) o->state = OP_CANCELLED;
    unlock(o->m);
}
OUT int pa_operation_get_state(const pa_operation *o) { HIT(); return o->state; }
OUT void pa_operation_set_state_callback(pa_operation *o, pa_operation_notify_cb_t cb, void *data) {
    HIT();
    o->cb = cb;
    o->data = data;
}

// --- pa_context -----------------------------------------------------------------------------------------------------

static void ctx_state(struct event *e) {
    if (e->c->state == CTX_TERMINATED) return;
    e->c->state = (int)e->a;
    if (e->c->on_state) e->c->on_state(e->c, e->c->on_state_data);
}
static void ctx_success(struct event *e) {
    if (e->o->state == OP_CANCELLED) return;
    if (e->cb) ((pa_context_success_cb_t)e->cb)(e->c, (int)e->a, e->data);
    op_done(e->o);
}
static pa_operation *ctx_op(pa_context *c, pa_context_success_cb_t cb, void *data) {
    pa_operation *o = op_new(c->m);
    struct event *e = post(c->m, ctx_success, c, NULL, o);
    e->cb = (void *)cb;
    e->data = data;
    e->a = 1;
    return o;
}
static void ctx_event(struct event *e) {
    if (e->c->on_event) e->c->on_event(e->c, (int)e->a, (uint32_t)e->b, e->c->on_event_data);
}
static void announce(pa_context *c, int what, uint32_t index) {
    if (!(c->mask & SUBSCRIPTION_SINK_INPUT)) return;
    struct event *e = post(c->m, ctx_event, c, NULL, NULL);
    e->a = EVENT_SINK_INPUT | what;
    e->b = index;
}

OUT pa_context *pa_context_new_with_proplist(pa_mainloop_api *a, const char *name, const pa_proplist *p) {
    HIT();
    (void)name, (void)p;
    pa_context *c = calloc(1, sizeof *c);
    c->refs = 1;
    if (a && a->quit == api_quit) c->m = REF((pa_threaded_mainloop *)a->userdata);
    else { // a loop of another kind: the callbacks come from one of ours
        say("pulse: a loop of the program's own");
        c->m = pa_threaded_mainloop_new();
        c->hidden_loop = 1;
        pa_threaded_mainloop_start(c->m);
    }
    return c;
}
OUT pa_context *pa_context_new(pa_mainloop_api *a, const char *name) {
    HIT();
    return pa_context_new_with_proplist(a, name, NULL);
}
OUT pa_context *pa_context_ref(pa_context *c) { HIT(); return REF(c); }
OUT void pa_context_unref(pa_context *c) { HIT(); ctx_unref(c); }
OUT int pa_context_errno(const pa_context *c) { HIT(); return c ? c->err : ERR_INVALID; }
OUT int pa_context_get_state(const pa_context *c) { HIT(); return c->state; }
OUT void pa_context_set_state_callback(pa_context *c, pa_context_notify_cb_t cb, void *data) {
    HIT();
    lock(c->m);
    c->on_state = cb;
    c->on_state_data = data;
    unlock(c->m);
}
OUT int pa_context_connect(pa_context *c, const char *server, int flags, const pa_spawn_api *spawn) {
    HIT();
    (void)server, (void)flags, (void)spawn;
    lock(c->m);
    int bad = c->state != CTX_UNCONNECTED;
    if (bad) c->err = ERR_BADSTATE;
    else {
        c->state = CTX_CONNECTING;
        for (int s = CTX_CONNECTING; s <= CTX_READY; s++) post(c->m, ctx_state, c, NULL, NULL)->a = s;
    }
    unlock(c->m);
    return bad ? -ERR_BADSTATE : 0;
}
static void end_stream(pa_stream *s, int state);
OUT void pa_context_disconnect(pa_context *c) {
    HIT();
    lock(c->m);
    for (pa_stream *s = c->streams; s; s = s->sibling) end_stream(s, STR_TERMINATED);
    if (c->state != CTX_TERMINATED && c->state != CTX_UNCONNECTED) {
        c->state = CTX_TERMINATED;
        if (c->on_state) c->on_state(c, c->on_state_data);
    }
    unlock(c->m);
}
OUT int pa_context_is_pending(const pa_context *c) { HIT(); return c->m->head != NULL; }
OUT int pa_context_is_local(const pa_context *c) { HIT(); (void)c; return 1; }
OUT const char *pa_context_get_server(const pa_context *c) { HIT(); (void)c; return "siren"; }
OUT uint32_t pa_context_get_protocol_version(const pa_context *c) { HIT(); (void)c; return 35; }
OUT uint32_t pa_context_get_server_protocol_version(const pa_context *c) { HIT(); (void)c; return 35; }
OUT uint32_t pa_context_get_index(const pa_context *c) { HIT(); (void)c; return 1; }
OUT pa_operation *pa_context_drain(pa_context *c, pa_context_notify_cb_t cb, void *data) {
    HIT();
    (void)cb, (void)data;
    c->err = ERR_BADSTATE; // (what PulseAudio says when nothing is on its way)
    return NULL;
}
OUT void pa_context_set_subscribe_callback(pa_context *c, pa_context_subscribe_cb_t cb, void *data) {
    HIT();
    lock(c->m);
    c->on_event = cb;
    c->on_event_data = data;
    unlock(c->m);
}
OUT pa_operation *pa_context_subscribe(pa_context *c, int mask, pa_context_success_cb_t cb, void *data) {
    HIT();
    lock(c->m);
    c->mask = mask;
    pa_operation *o = ctx_op(c, cb, data);
    unlock(c->m);
    return o;
}

static pa_stream *stream_by_index(pa_context *c, uint32_t index) {
    for (pa_stream *s = c->streams; s; s = s->sibling)
        if (s->index == index && s->state == STR_READY) return s;
    return NULL;
}
static void map_default(pa_channel_map *m, unsigned channels) {
    memset(m, 0, sizeof *m);
    m->channels = (uint8_t)channels;
    if (channels == 2) m->map[0] = 1, m->map[1] = 2; // front left, front right
    else if (channels > 2) for (unsigned i = 0; i < channels; i++) m->map[i] = 12 + (int)i; // aux
}
static void volume_all(pa_cvolume *v, unsigned channels, pa_volume_t x) {
    v->channels = (uint8_t)channels;
    for (unsigned i = 0; i < channels && i < PA_CHANNELS_MAX_; i++) v->values[i] = x;
}
static void sink_input_info(struct event *e) {
    if (e->o->state == OP_CANCELLED) return;
    pa_sink_input_info_cb_t cb = (pa_sink_input_info_cb_t)e->cb;
    int found = 0;
    for (pa_stream *s = e->c->streams, *next; s; s = next) {
        next = s->sibling;
        if (s->state != STR_READY || (e->b >= 0 && s->index != (uint32_t)e->b)) continue;
        pa_sink_input_info i = {.index = s->index, .name = "Soloist", .owner_module = ~0u, .client = 1, .sink = 0,
                                .sample_spec = s->spec, .channel_map = s->map, .volume = s->volume,
                                .resample_method = "copy", .driver = "siren", .corked = s->corked, .has_volume = 1,
                                .volume_writable = 1};
        found = 1;
        if (cb) cb(e->c, &i, 0, e->data);
    }
    if (!found && e->b >= 0) e->c->err = ERR_NOENTITY;
    if (cb) cb(e->c, NULL, found || e->b < 0 ? 1 : -1, e->data);
    op_done(e->o);
}
static pa_operation *ask_ctx(pa_context *c, void (*run)(struct event *), void *cb, void *data, long which) {
    lock(c->m);
    pa_operation *o = op_new(c->m);
    struct event *e = post(c->m, run, c, NULL, o);
    e->cb = cb;
    e->data = data;
    e->b = which;
    unlock(c->m);
    return o;
}
OUT pa_operation *pa_context_get_sink_input_info(pa_context *c, uint32_t index, pa_sink_input_info_cb_t cb, void *data) {
    HIT();
    return ask_ctx(c, sink_input_info, (void *)cb, data, index);
}
OUT pa_operation *pa_context_get_sink_input_info_list(pa_context *c, pa_sink_input_info_cb_t cb, void *data) {
    HIT();
    return ask_ctx(c, sink_input_info, (void *)cb, data, -1);
}
static void server_info(struct event *e) {
    if (e->o->state == OP_CANCELLED) return;
    pa_server_info i = {.user_name = "siren", .host_name = "localhost", .server_version = "16.1",
                        .server_name = "siren", .sample_spec = {FMT_FLOAT32LE, 44100, 2}, .default_sink_name = "siren",
                        .default_source_name = "siren.monitor", .cookie = 1};
    map_default(&i.channel_map, 2);
    if (e->cb) ((pa_server_info_cb_t)e->cb)(e->c, &i, e->data);
    op_done(e->o);
}
OUT pa_operation *pa_context_get_server_info(pa_context *c, pa_server_info_cb_t cb, void *data) {
    HIT();
    return ask_ctx(c, server_info, (void *)cb, data, 0);
}
static void sink_info(struct event *e) {
    if (e->o->state == OP_CANCELLED) return;
    pa_sink_info i = {.name = "siren", .description = "Siren", .sample_spec = {FMT_FLOAT32LE, 44100, 2},
                      .owner_module = ~0u, .monitor_source = ~0u, .driver = "siren", .base_volume = PA_VOLUME_NORM_,
                      .n_volume_steps = PA_VOLUME_NORM_ + 1, .card = ~0u};
    map_default(&i.channel_map, 2);
    volume_all(&i.volume, 2, PA_VOLUME_NORM_);
    pa_sink_info_cb_t cb = (pa_sink_info_cb_t)e->cb;
    if (cb) {
        cb(e->c, &i, 0, e->data);
        cb(e->c, NULL, 1, e->data);
    }
    op_done(e->o);
}
OUT pa_operation *pa_context_get_sink_info_by_name(pa_context *c, const char *name, pa_sink_info_cb_t cb, void *data) {
    HIT();
    (void)name;
    return ask_ctx(c, sink_info, (void *)cb, data, 0);
}
OUT pa_operation *pa_context_get_sink_info_by_index(pa_context *c, uint32_t index, pa_sink_info_cb_t cb, void *data) {
    HIT();
    (void)index;
    return ask_ctx(c, sink_info, (void *)cb, data, 0);
}
OUT pa_operation *pa_context_get_sink_info_list(pa_context *c, pa_sink_info_cb_t cb, void *data) {
    HIT();
    return ask_ctx(c, sink_info, (void *)cb, data, 0);
}
OUT pa_operation *pa_context_set_sink_input_volume(pa_context *c, uint32_t index, const pa_cvolume *v,
                                                   pa_context_success_cb_t cb, void *data) {
    HIT();
    lock(c->m);
    pa_stream *s = stream_by_index(c, index);
    if (s && v && v->channels) {
        s->volume = *v;
        s->volume_new = 1;
        pthread_cond_signal(&s->wake);
        announce(c, EVENT_CHANGE, index);
    }
    pa_operation *o = ctx_op(c, cb, data);
    unlock(c->m);
    return o;
}

// --- pa_stream: the pump, which carries the sound to the app --------------------------------------------------------

static int put_all(int fd, const void *b, size_t n) {
    for (const char *p = b; n;) {
        ssize_t k = write(fd, p, n);
        if (k < 0) {
            if (errno == EINTR) continue;
            return -1;
        }
        p += k;
        n -= (size_t)k;
    }
    return 0;
}

// streams share the pipe: one whole message at a time
static pthread_mutex_t pipe_lock = PTHREAD_MUTEX_INITIALIZER;

static int message(pa_stream *s, unsigned kind, uint32_t a, uint32_t b, const void *data) {
    uint32_t h[4] = {MAGIC, kind | s->index << 16, a, b};
    pthread_mutex_lock(&pipe_lock);
    int r = put_all(s->pipe, h, sizeof h);
    if (!r && kind == M_DATA) r = put_all(s->pipe, data, a);
    pthread_mutex_unlock(&pipe_lock);
    return r;
}

static int open_pipe(pa_stream *s) {
    const char *path = getenv("SLR_PULSE_FIFO");
    for (int n = 0; path && !s->ending; n++) {
        int fd = open(path, O_WRONLY | O_NONBLOCK | O_CLOEXEC);
        if (fd >= 0) {
            fcntl(fd, F_SETFL, fcntl(fd, F_GETFL) & ~O_NONBLOCK);
            return fd;
        }
        if (n == 20) say("pulse: the app does not listen, errno %d", errno);
        usleep(100000);
    }
    return -1;
}

// Microseconds of sound that the app has taken out of the pipe and that nobody has heard yet. The app writes that number
// into the file SLR_PULSE_AHEAD names (32 bits, little-endian, in place, several times a second); a file that is not there,
// is too short or says more than any output holds back counts as none, and then it is SLR_PULSE_TRACK_MS.
static pa_usec_t taken(void) {
    const char *path = getenv("SLR_PULSE_AHEAD"), *t = getenv("SLR_PULSE_TRACK_MS");
    uint32_t n = UINT32_MAX;
    int fd = path ? open(path, O_RDONLY | O_NONBLOCK | O_CLOEXEC) : -1;
    if (fd >= 0) {
        if (read(fd, &n, sizeof n) != sizeof n) n = UINT32_MAX;
        close(fd);
    }
    return n <= AHEAD_MOST ? n : (pa_usec_t)(t ? atoi(t) : 200) * 1000u;
}
// what is still to be heard of what the app was given: the unread part of the pipe, and what the app holds
static pa_usec_t ahead(pa_stream *s) {
    int unread = 0;
    if (!s->playing || s->pipe < 0) return 0;
    if (ioctl(s->pipe, FIONREAD, &unread)) unread = 0;
    return to_usec((uint64_t)unread, &s->spec) + taken();
}

static void run_notify(struct event *e) {
    struct notify *n = e->cb;
    if (n->f) n->f(e->s, n->data);
}
static void notify(pa_stream *s, struct notify *n) { post(s->c->m, run_notify, NULL, s, NULL)->cb = n; }

static size_t writable(pa_stream *s) { return s->queued >= s->attr.tlength ? 0 : s->attr.tlength - s->queued; }

static void ask_more(struct event *e) {
    pa_stream *s = e->s;
    s->asked = 0;
    size_t n = writable(s);
    if (s->state == STR_READY && s->on_write && n) s->on_write(s, n, s->on_write_data);
}
static void want_more(pa_stream *s) {
    if (s->asked || !s->on_write || s->state != STR_READY || writable(s) < s->attr.minreq) return;
    s->asked = 1;
    post(s->c->m, ask_more, NULL, s, NULL);
}
static void drained(struct event *e) {
    if (e->o->state == OP_CANCELLED) return;
    if (e->cb) ((pa_stream_success_cb_t)e->cb)(e->s, 1, e->data);
    op_done(e->o);
}
static void drain_over(pa_stream *s) {
    if (!s->drain) return;
    struct event *e = post(s->c->m, drained, NULL, s, s->drain);
    e->cb = (void *)s->drain_cb;
    e->data = s->drain_data;
    s->drain = NULL;
    s->draining = 0;
}

static void nap(pa_stream *s, pa_usec_t t) {
    struct timespec w;
    clock_gettime(CLOCK_REALTIME, &w);
    uint64_t ns = (uint64_t)w.tv_nsec + t * 1000u;
    w.tv_sec += (time_t)(ns / 1000000000u);
    w.tv_nsec = (long)(ns % 1000000000u);
    pthread_cond_timedwait(&s->wake, &s->c->m->lock, &w);
}

static uint32_t volume_number(const pa_cvolume *v) {
    pa_volume_t m = 0;
    for (int i = 0; i < v->channels; i++) if (v->values[i] > m) m = v->values[i];
    return m;
}

static void *pump_main(void *arg) {
    pa_stream *s = arg;
    pa_threaded_mainloop *m = s->c->m;
    static __thread unsigned char buf[PIECE];
    pthread_setname_np(pthread_self(), "slr-pump");
    sigset_t p;
    sigemptyset(&p);
    sigaddset(&p, SIGPIPE); // (an app that stopped listening is an error to look at, not the program's end)
    pthread_sigmask(SIG_BLOCK, &p, NULL);

    const size_t fr = frame(&s->spec), most = PIECE / fr * fr;
    int paused = 0, told = 0;
    pa_usec_t empty_since = 0;
    s->pipe = open_pipe(s);
    lock(m);
    if (s->pipe >= 0) {
        unlock(m);
        message(s, M_OPEN, s->spec.rate, (uint32_t)s->spec.format << 8 | s->spec.channels, NULL);
        lock(m);
    }
    while (!s->ending && s->pipe >= 0) {
        int bad = 0;
        if (s->volume_new) {
            uint32_t v = volume_number(&s->volume);
            s->volume_new = 0;
            unlock(m);
            bad = message(s, M_VOLUME, v, 0, NULL);
            lock(m);
        } else if (s->flushed) {
            s->flushed = 0;
            unlock(m);
            bad = message(s, M_FLUSH, 0, 0, NULL);
            lock(m);
        } else if (s->corked != paused) {
            paused = s->corked;
            unlock(m);
            bad = message(s, M_PAUSE, (uint32_t)paused, 0, NULL);
            lock(m);
        } else if (paused) {
            pthread_cond_wait(&s->wake, &m->lock);
        } else if (!s->playing) {
            // as PulseAudio: the first sound, and the first after a gap, waits until enough of it is there. What is
            // shorter than that and is not followed by more is played all the same
            size_t need = s->no_prebuf || s->draining ? 1 : s->attr.prebuf ? s->attr.prebuf : 1;
            pa_usec_t t = now();
            if (s->queued && (s->queued >= need || t - s->last_write >= 500000u)) {
                s->playing = 1;
                s->since_underrun = 0;
                empty_since = 0;
                notify(s, &s->on_started);
            } else if (s->draining && !s->queued) drain_over(s);
            else if (s->queued) nap(s, 500000u - (t - s->last_write));
            else pthread_cond_wait(&s->wake, &m->lock);
        } else if (s->queued) {
            size_t n = 0;
            empty_since = 0;
            while (n < most && s->head) {
                struct piece *q = s->head;
                size_t k = q->n - q->at < most - n ? q->n - q->at : most - n;
                memcpy(buf + n, q->b + q->at, k);
                n += k;
                q->at += k;
                if (q->at == q->n) {
                    s->head = q->next;
                    if (!s->head) s->tail = NULL;
                    free(q);
                }
            }
            s->queued -= n;
            unlock(m);
            bad = message(s, M_DATA, (uint32_t)n, 0, buf);
            lock(m);
            s->handed += (int64_t)n;
            s->since_underrun += (int64_t)n;
            want_more(s);
            if (!told && s->handed > (int64_t)to_bytes(8000000u, &s->spec)) {
                told = 1;
                tell_hits();
            }
        } else { // nothing more from the program: the gap starts when the app has played what it has
            pa_usec_t t = now();
            if (!empty_since) empty_since = t + ahead(s);
            if (t >= empty_since) {
                s->playing = 0;
                if (s->draining) drain_over(s);
                else {
                    unlock(m);
                    bad = message(s, M_UNDERRUN, 0, 0, NULL);
                    lock(m);
                    notify(s, &s->on_underflow);
                }
                s->no_prebuf = 0;
            } else nap(s, empty_since - t);
        }
        if (bad) {
            say("pulse: the app stopped listening, errno %d", errno);
            close(s->pipe);
            s->pipe = -1;
            unlock(m);
            s->pipe = open_pipe(s);
            if (s->pipe >= 0) message(s, M_OPEN, s->spec.rate, (uint32_t)s->spec.format << 8 | s->spec.channels, NULL);
            lock(m);
        }
    }
    drain_over(s);
    unlock(m);
    if (s->pipe >= 0) {
        message(s, M_CLOSE, 0, 0, NULL);
        close(s->pipe);
        s->pipe = -1;
    }
    tell_hits();
    str_unref(s);
    return NULL;
}

// --- pa_stream: what the program calls ------------------------------------------------------------------------------

static void str_state(struct event *e) {
    pa_stream *s = e->s;
    if (s->state == STR_TERMINATED || s->state == STR_FAILED) return;
    s->state = (int)e->a;
    if (s->state == STR_READY) {
        announce(s->c, EVENT_NEW, s->index);
        want_more(s);
    }
    if (s->on_state.f) s->on_state.f(s, s->on_state.data);
}
static void end_stream(pa_stream *s, int state) {
    if (s->ending) return;
    s->ending = 1;
    drop_queue(s);
    pthread_cond_signal(&s->wake);
    announce(s->c, EVENT_REMOVE, s->index);
    if (s->state != STR_UNCONNECTED) post(s->c->m, str_state, NULL, s, NULL)->a = state;
}

OUT pa_stream *pa_stream_new_with_proplist(pa_context *c, const char *name, const pa_sample_spec *ss,
                                           const pa_channel_map *map, pa_proplist *p) {
    HIT();
    (void)name, (void)p; // (the name could be a song's: not looked at)
    if (!spec_ok(ss)) {
        c->err = ERR_INVALID;
        return NULL;
    }
    pa_stream *s = calloc(1, sizeof *s);
    s->refs = 2; // the program's, and the context's list
    s->c = REF(c);
    s->spec = *ss;
    if (map) s->map = *map;
    else map_default(&s->map, ss->channels);
    volume_all(&s->volume, ss->channels, PA_VOLUME_NORM_);
    s->pipe = -1;
    pthread_cond_init(&s->wake, NULL);
    lock(c->m);
    s->index = ++c->next;
    s->sibling = c->streams;
    c->streams = s;
    unlock(c->m);
    return s;
}
OUT pa_stream *pa_stream_new(pa_context *c, const char *name, const pa_sample_spec *ss, const pa_channel_map *map) {
    HIT();
    return pa_stream_new_with_proplist(c, name, ss, map, NULL);
}
OUT pa_stream *pa_stream_ref(pa_stream *s) { HIT(); return REF(s); }
OUT void pa_stream_unref(pa_stream *s) {
    HIT();
    pa_context *c = REF(s->c);
    lock(c->m);
    // (the context's own reference goes with the program's last one, once the stream has ended)
    if (s->ending || s->state == STR_UNCONNECTED) {
        for (pa_stream **p = &c->streams; *p; p = &(*p)->sibling)
            if (*p == s) {
                *p = s->sibling;
                str_unref(s);
                break;
            }
    }
    str_unref(s);
    unlock(c->m);
    ctx_unref(c);
}
OUT int pa_stream_get_state(const pa_stream *s) { HIT(); return s->state; }
OUT pa_context *pa_stream_get_context(const pa_stream *s) { HIT(); return s->c; }
OUT uint32_t pa_stream_get_index(const pa_stream *s) { HIT(); return s->index; }
OUT uint32_t pa_stream_get_device_index(const pa_stream *s) { HIT(); (void)s; return 0; }
OUT const char *pa_stream_get_device_name(const pa_stream *s) { HIT(); (void)s; return "siren"; }
OUT int pa_stream_is_suspended(const pa_stream *s) { HIT(); (void)s; return 0; }
OUT int pa_stream_is_corked(const pa_stream *s) { HIT(); return s->corked; }
OUT const pa_sample_spec *pa_stream_get_sample_spec(pa_stream *s) { HIT(); return &s->spec; }
OUT const pa_channel_map *pa_stream_get_channel_map(pa_stream *s) { HIT(); return &s->map; }
OUT const pa_buffer_attr *pa_stream_get_buffer_attr(pa_stream *s) { HIT(); return &s->attr; }

static void settle_attr(pa_stream *s, const pa_buffer_attr *a) {
    pa_buffer_attr d = {~0u, ~0u, ~0u, ~0u, ~0u};
    size_t fr = frame(&s->spec);
    if (a) d = *a;
    if (d.maxlength == ~0u || d.maxlength > 4u << 20) d.maxlength = 4u << 20;
    if (d.tlength == ~0u) d.tlength = (uint32_t)to_bytes(2000000u, &s->spec);
    if (d.tlength > d.maxlength) d.tlength = d.maxlength;
    if (d.minreq == ~0u) d.minreq = (uint32_t)to_bytes(20000u, &s->spec);
    // (two messages at least: with less the pipe would run dry between two writes of the program)
    if (d.tlength < 2 * PIECE) d.tlength = 2 * PIECE;
    if (d.minreq > d.tlength / 2) d.minreq = d.tlength / 2;
    if (d.prebuf == ~0u || d.prebuf > d.tlength) d.prebuf = d.tlength;
    d.maxlength -= d.maxlength % fr;
    d.tlength -= d.tlength % fr;
    d.minreq -= d.minreq % fr;
    d.prebuf -= d.prebuf % fr;
    if (!d.minreq) d.minreq = (uint32_t)fr;
    s->attr = d;
}

OUT int pa_stream_connect_playback(pa_stream *s, const char *dev, const pa_buffer_attr *a, int flags, const pa_cvolume *v,
                                   pa_stream *sync) {
    HIT();
    (void)dev, (void)sync;
    lock(s->c->m);
    int r = 0;
    if (s->state != STR_UNCONNECTED || s->c->state != CTX_READY) r = -(s->c->err = ERR_BADSTATE);
    else {
        settle_attr(s, a);
        s->corked = flags & STREAM_START_CORKED ? 1 : 0;
        if (v && v->channels) {
            s->volume = *v;
            s->volume_new = 1;
        }
        s->state = STR_CREATING;
        REF(s);
        if (pthread_create(&s->pump, NULL, pump_main, s)) {
            str_unref(s);
            r = -(s->c->err = ERR_INVALID);
            s->state = STR_FAILED;
        } else {
            pthread_detach(s->pump);
            say("pulse stream format %d rate %u channels %u flags %d target %u prebuf %u minreq %u", s->spec.format,
                s->spec.rate, s->spec.channels, flags, s->attr.tlength, s->attr.prebuf, s->attr.minreq);
            post(s->c->m, str_state, NULL, s, NULL)->a = STR_READY;
        }
    }
    unlock(s->c->m);
    return r;
}
OUT int pa_stream_disconnect(pa_stream *s) {
    HIT();
    lock(s->c->m);
    end_stream(s, STR_TERMINATED);
    unlock(s->c->m);
    return 0;
}

#define SETTER(name, field) \
    OUT void pa_stream_set_##name##_callback(pa_stream *s, pa_stream_notify_cb_t cb, void *data) { \
        HIT(); \
        lock(s->c->m); \
        s->field = (struct notify){cb, data}; \
        unlock(s->c->m); \
    }
SETTER(state, on_state)
SETTER(started, on_started)
SETTER(underflow, on_underflow)
SETTER(overflow, on_overflow)
SETTER(latency_update, on_latency)
SETTER(moved, on_moved)
SETTER(suspended, on_suspended)
SETTER(buffer_attr, on_attr)
OUT void pa_stream_set_write_callback(pa_stream *s, pa_stream_request_cb_t cb, void *data) {
    HIT();
    lock(s->c->m);
    s->on_write = cb;
    s->on_write_data = data;
    want_more(s);
    unlock(s->c->m);
}
OUT void pa_stream_set_read_callback(pa_stream *s, pa_stream_request_cb_t cb, void *data) { HIT(); (void)s, (void)cb, (void)data; }
OUT void pa_stream_set_event_callback(pa_stream *s, void *cb, void *data) { HIT(); (void)s, (void)cb, (void)data; }

OUT size_t pa_stream_writable_size(const pa_stream *cs) {
    HIT();
    pa_stream *s = (pa_stream *)cs;
    lock(s->c->m);
    size_t n = s->state == STR_READY ? writable(s) : (size_t)-1;
    if (n == (size_t)-1) s->c->err = ERR_BADSTATE;
    unlock(s->c->m);
    return n;
}
OUT int pa_stream_begin_write(pa_stream *s, void **data, size_t *n) {
    HIT();
    lock(s->c->m);
    size_t want = *n == (size_t)-1 || *n > 65536 ? 65536 : *n;
    want -= want % frame(&s->spec);
    free(s->lent);
    s->lent = malloc(want ? want : 1);
    *data = s->lent;
    *n = want;
    unlock(s->c->m);
    return 0;
}
OUT int pa_stream_cancel_write(pa_stream *s) {
    HIT();
    lock(s->c->m);
    free(s->lent);
    s->lent = NULL;
    unlock(s->c->m);
    return 0;
}
static int take(pa_stream *s, const void *data, size_t n, int64_t offset, int seek) {
    int r = 0;
    lock(s->c->m);
    if (s->state != STR_READY || n % frame(&s->spec)) r = -(s->c->err = s->state != STR_READY ? ERR_BADSTATE : ERR_INVALID);
    else {
        if (offset || seek) say("pulse: a write with an offset (%lld, %d), written after the last one", (long long)offset, seek);
        if (n) {
            struct piece *p = malloc(sizeof *p + n);
            p->next = NULL;
            p->n = n;
            p->at = 0;
            memcpy(p->b, data, n);
            if (s->tail) s->tail->next = p;
            else s->head = p;
            s->tail = p;
            s->queued += n;
            s->written += (int64_t)n;
        }
        s->last_write = now();
        pthread_cond_signal(&s->wake);
    }
    if (data && data == s->lent) {
        free(s->lent);
        s->lent = NULL;
    }
    unlock(s->c->m);
    return r;
}
OUT int pa_stream_write(pa_stream *s, const void *data, size_t n, pa_free_cb_t done, int64_t offset, int seek) {
    HIT();
    int r = take(s, data, n, offset, seek);
    if (!r && done) done((void *)data);
    return r;
}
OUT int pa_stream_write_ext_free(pa_stream *s, const void *data, size_t n, pa_free_cb_t done, void *done_data, int64_t offset, int seek) {
    HIT();
    int r = take(s, data, n, offset, seek);
    if (!r && done) done(done_data);
    return r;
}

static void fill_timing(pa_stream *s) {
    pa_timing_info *t = &s->timing;
    gettimeofday(&t->timestamp, NULL);
    t->synchronized_clocks = 1;
    t->sink_usec = ahead(s);
    t->configured_sink_usec = 200000;
    t->playing = s->playing && !s->corked;
    t->write_index = s->written;
    t->read_index = s->handed;
    t->since_underrun = s->since_underrun;
}
static void str_success(struct event *e) {
    if (e->o->state == OP_CANCELLED) return;
    if (e->a) {
        fill_timing(e->s);
        if (e->s->on_latency.f) e->s->on_latency.f(e->s, e->s->on_latency.data);
    }
    if (e->cb) ((pa_stream_success_cb_t)e->cb)(e->s, 1, e->data);
    op_done(e->o);
}
// lock held
static pa_operation *str_op(pa_stream *s, pa_stream_success_cb_t cb, void *data, int timing) {
    pa_operation *o = op_new(s->c->m);
    struct event *e = post(s->c->m, str_success, NULL, s, o);
    e->cb = (void *)cb;
    e->data = data;
    e->a = timing;
    pthread_cond_signal(&s->wake);
    return o;
}
OUT pa_operation *pa_stream_cork(pa_stream *s, int b, pa_stream_success_cb_t cb, void *data) {
    HIT();
    lock(s->c->m);
    s->corked = !!b;
    pa_operation *o = str_op(s, cb, data, 1);
    unlock(s->c->m);
    return o;
}
OUT pa_operation *pa_stream_flush(pa_stream *s, pa_stream_success_cb_t cb, void *data) {
    HIT();
    lock(s->c->m);
    drop_queue(s);
    s->written = s->handed; // (PulseAudio puts the write position back to what has been read)
    s->flushed = 1;
    s->playing = 0;
    want_more(s);
    pa_operation *o = str_op(s, cb, data, 1);
    unlock(s->c->m);
    return o;
}
OUT pa_operation *pa_stream_trigger(pa_stream *s, pa_stream_success_cb_t cb, void *data) {
    HIT();
    lock(s->c->m);
    s->no_prebuf = 1;
    pa_operation *o = str_op(s, cb, data, 1);
    unlock(s->c->m);
    return o;
}
OUT pa_operation *pa_stream_prebuf(pa_stream *s, pa_stream_success_cb_t cb, void *data) {
    HIT();
    lock(s->c->m);
    s->no_prebuf = 0;
    pa_operation *o = str_op(s, cb, data, 1);
    unlock(s->c->m);
    return o;
}
OUT pa_operation *pa_stream_drain(pa_stream *s, pa_stream_success_cb_t cb, void *data) {
    HIT();
    lock(s->c->m);
    drain_over(s);
    s->drain = op_new(s->c->m);
    s->drain_cb = cb;
    s->drain_data = data;
    s->draining = 1;
    pthread_cond_signal(&s->wake);
    pa_operation *o = s->drain;
    unlock(s->c->m);
    return o;
}
OUT pa_operation *pa_stream_update_timing_info(pa_stream *s, pa_stream_success_cb_t cb, void *data) {
    HIT();
    lock(s->c->m);
    pa_operation *o = str_op(s, cb, data, 1);
    unlock(s->c->m);
    return o;
}
OUT const pa_timing_info *pa_stream_get_timing_info(pa_stream *s) {
    HIT();
    lock(s->c->m);
    if (s->state == STR_READY) fill_timing(s);
    unlock(s->c->m);
    return &s->timing;
}
static pa_usec_t heard(pa_stream *s) { // how much of the stream has reached the ear
    pa_usec_t given = to_usec((uint64_t)s->handed, &s->spec), wait = ahead(s);
    return given > wait ? given - wait : 0;
}
OUT int pa_stream_get_time(pa_stream *s, pa_usec_t *t) {
    HIT();
    lock(s->c->m);
    if (t) *t = heard(s);
    unlock(s->c->m);
    return 0;
}
OUT int pa_stream_get_latency(pa_stream *s, pa_usec_t *t, int *negative) {
    HIT();
    lock(s->c->m);
    if (t) *t = to_usec((uint64_t)s->written, &s->spec) - heard(s);
    if (negative) *negative = 0;
    unlock(s->c->m);
    return 0;
}
OUT int64_t pa_stream_get_underflow_index(const pa_stream *s) { HIT(); return s->handed; }
OUT pa_operation *pa_stream_set_buffer_attr(pa_stream *s, const pa_buffer_attr *a, pa_stream_success_cb_t cb, void *data) {
    HIT();
    lock(s->c->m);
    settle_attr(s, a);
    want_more(s);
    pa_operation *o = str_op(s, cb, data, 0);
    unlock(s->c->m);
    return o;
}
OUT pa_operation *pa_stream_set_name(pa_stream *s, const char *name, pa_stream_success_cb_t cb, void *data) {
    HIT();
    (void)name;
    lock(s->c->m);
    pa_operation *o = str_op(s, cb, data, 0);
    unlock(s->c->m);
    return o;
}
OUT pa_operation *pa_stream_proplist_update(pa_stream *s, int mode, pa_proplist *p, pa_stream_success_cb_t cb, void *data) {
    HIT();
    (void)mode, (void)p;
    lock(s->c->m);
    pa_operation *o = str_op(s, cb, data, 0);
    unlock(s->c->m);
    return o;
}

// --- small helpers of the library -----------------------------------------------------------------------------------

// (a list of names and values, among them maybe a song's title: accepted and not kept)
struct pa_proplist { int unused; };
OUT pa_proplist *pa_proplist_new(void) { HIT(); return calloc(1, sizeof(struct pa_proplist)); }
OUT void pa_proplist_free(pa_proplist *p) { HIT(); free(p); }
OUT pa_proplist *pa_proplist_copy(const pa_proplist *p) { HIT(); (void)p; return calloc(1, sizeof(struct pa_proplist)); }
OUT int pa_proplist_sets(pa_proplist *p, const char *k, const char *v) { HIT(); (void)p, (void)k, (void)v; return 0; }
OUT int pa_proplist_setf(pa_proplist *p, const char *k, const char *f, ...) { HIT(); (void)p, (void)k, (void)f; return 0; }
OUT int pa_proplist_setp(pa_proplist *p, const char *kv) { HIT(); (void)p, (void)kv; return 0; }
OUT int pa_proplist_set(pa_proplist *p, const char *k, const void *d, size_t n) { HIT(); (void)p, (void)k, (void)d, (void)n; return 0; }
OUT const char *pa_proplist_gets(const pa_proplist *p, const char *k) { HIT(); (void)p, (void)k; return NULL; }
OUT int pa_proplist_contains(const pa_proplist *p, const char *k) { HIT(); (void)p, (void)k; return 0; }
OUT void pa_proplist_update(pa_proplist *p, int mode, const pa_proplist *o) { HIT(); (void)p, (void)mode, (void)o; }
OUT int pa_proplist_unset(pa_proplist *p, const char *k) { HIT(); (void)p, (void)k; return 0; }
OUT void pa_proplist_clear(pa_proplist *p) { HIT(); (void)p; }

OUT size_t pa_sample_size_of_format(int f) { HIT(); return size_of_format(f); }
OUT size_t pa_sample_size(const pa_sample_spec *s) { HIT(); return size_of_format(s->format); }
OUT size_t pa_frame_size(const pa_sample_spec *s) { HIT(); return frame(s); }
OUT size_t pa_bytes_per_second(const pa_sample_spec *s) { HIT(); return frame(s) * s->rate; }
OUT pa_usec_t pa_bytes_to_usec(uint64_t n, const pa_sample_spec *s) { HIT(); return spec_ok(s) ? to_usec(n, s) : 0; }
OUT size_t pa_usec_to_bytes(pa_usec_t t, const pa_sample_spec *s) { HIT(); return spec_ok(s) ? to_bytes(t, s) : 0; }
OUT int pa_sample_spec_valid(const pa_sample_spec *s) { HIT(); return spec_ok(s); }
OUT int pa_sample_format_valid(unsigned f) { HIT(); return f < FMT_MAX; }
OUT int pa_sample_rate_valid(uint32_t r) { HIT(); return r > 0 && r <= 48000u * 16u; }
OUT int pa_channels_valid(uint8_t n) { HIT(); return n > 0 && n <= PA_CHANNELS_MAX_; }
OUT int pa_sample_spec_equal(const pa_sample_spec *a, const pa_sample_spec *b) {
    HIT();
    return a->format == b->format && a->rate == b->rate && a->channels == b->channels;
}
OUT pa_sample_spec *pa_sample_spec_init(pa_sample_spec *s) {
    HIT();
    *s = (pa_sample_spec){-1, 0, 0};
    return s;
}

OUT pa_channel_map *pa_channel_map_init(pa_channel_map *m) {
    HIT();
    memset(m, 0, sizeof *m);
    for (int i = 0; i < PA_CHANNELS_MAX_; i++) m->map[i] = -1;
    return m;
}
OUT pa_channel_map *pa_channel_map_init_mono(pa_channel_map *m) { HIT(); map_default(m, 1); return m; }
OUT pa_channel_map *pa_channel_map_init_stereo(pa_channel_map *m) { HIT(); map_default(m, 2); return m; }
OUT pa_channel_map *pa_channel_map_init_auto(pa_channel_map *m, unsigned n, int def) {
    HIT();
    (void)def;
    if (!n || n > PA_CHANNELS_MAX_) return NULL;
    map_default(m, n);
    return m;
}
OUT pa_channel_map *pa_channel_map_init_extend(pa_channel_map *m, unsigned n, int def) {
    HIT();
    return pa_channel_map_init_auto(m, n, def);
}
OUT int pa_channel_map_valid(const pa_channel_map *m) { HIT(); return m->channels > 0 && m->channels <= PA_CHANNELS_MAX_; }
OUT int pa_channel_map_compatible(const pa_channel_map *m, const pa_sample_spec *s) { HIT(); return m->channels == s->channels; }

OUT pa_cvolume *pa_cvolume_init(pa_cvolume *v) {
    HIT();
    v->channels = 0;
    for (int i = 0; i < PA_CHANNELS_MAX_; i++) v->values[i] = (pa_volume_t)-1;
    return v;
}
OUT pa_cvolume *pa_cvolume_set(pa_cvolume *v, unsigned n, pa_volume_t x) { HIT(); volume_all(v, n, x); return v; }
OUT pa_volume_t pa_cvolume_avg(const pa_cvolume *v) {
    HIT();
    uint64_t t = 0;
    for (int i = 0; i < v->channels; i++) t += v->values[i];
    return v->channels ? (pa_volume_t)(t / v->channels) : 0;
}
OUT pa_volume_t pa_cvolume_max(const pa_cvolume *v) { HIT(); return volume_number(v); }
OUT pa_volume_t pa_cvolume_min(const pa_cvolume *v) {
    HIT();
    pa_volume_t m = v->channels ? v->values[0] : 0;
    for (int i = 1; i < v->channels; i++) if (v->values[i] < m) m = v->values[i];
    return m;
}
OUT int pa_cvolume_valid(const pa_cvolume *v) { HIT(); return v->channels > 0 && v->channels <= PA_CHANNELS_MAX_; }
OUT int pa_cvolume_equal(const pa_cvolume *a, const pa_cvolume *b) {
    HIT();
    return a->channels == b->channels && !memcmp(a->values, b->values, a->channels * sizeof a->values[0]);
}
OUT pa_cvolume *pa_cvolume_scale(pa_cvolume *v, pa_volume_t max) {
    HIT();
    uint64_t top = volume_number(v);
    if (!top) volume_all(v, v->channels, max);
    else for (int i = 0; i < v->channels; i++) v->values[i] = (pa_volume_t)(v->values[i] * (uint64_t)max / top);
    return v;
}
// (the scale PulseAudio documents for software volumes: the cube of the number)
OUT pa_volume_t pa_sw_volume_from_linear(double v) { HIT(); return v <= 0 ? 0 : (pa_volume_t)lround(cbrt(v) * PA_VOLUME_NORM_); }
OUT double pa_sw_volume_to_linear(pa_volume_t v) {
    HIT();
    double x = (double)v / PA_VOLUME_NORM_;
    return x * x * x;
}

OUT struct timeval *pa_gettimeofday(struct timeval *t) { HIT(); gettimeofday(t, NULL); return t; }
OUT pa_usec_t pa_rtclock_now(void) { HIT(); return now(); }
static int64_t usec_of(const struct timeval *t) { return (int64_t)t->tv_sec * 1000000 + t->tv_usec; }
OUT pa_usec_t pa_timeval_diff(const struct timeval *a, const struct timeval *b) {
    HIT();
    int64_t d = usec_of(a) - usec_of(b);
    return (pa_usec_t)(d < 0 ? -d : d);
}
OUT int pa_timeval_cmp(const struct timeval *a, const struct timeval *b) {
    HIT();
    int64_t d = usec_of(a) - usec_of(b);
    return d < 0 ? -1 : d > 0;
}
OUT pa_usec_t pa_timeval_age(const struct timeval *t) {
    HIT();
    struct timeval n;
    gettimeofday(&n, NULL);
    int64_t d = usec_of(&n) - usec_of(t);
    return (pa_usec_t)(d < 0 ? -d : d);
}
static struct timeval *set_usec(struct timeval *t, int64_t v) {
    t->tv_sec = v / 1000000;
    t->tv_usec = v % 1000000;
    return t;
}
OUT struct timeval *pa_timeval_add(struct timeval *t, pa_usec_t v) { HIT(); return set_usec(t, usec_of(t) + (int64_t)v); }
OUT struct timeval *pa_timeval_sub(struct timeval *t, pa_usec_t v) { HIT(); return set_usec(t, usec_of(t) - (int64_t)v); }
OUT struct timeval *pa_timeval_store(struct timeval *t, pa_usec_t v) { HIT(); return set_usec(t, (int64_t)v); }
OUT pa_usec_t pa_timeval_load(const struct timeval *t) { HIT(); return t ? (pa_usec_t)usec_of(t) : (pa_usec_t)-1; }

OUT const char *pa_strerror(int e) {
    HIT();
    switch (e < 0 ? -e : e) {
        case ERR_OK: return "OK";
        case ERR_INVALID: return "Invalid argument";
        case ERR_NOENTITY: return "No such entity";
        case ERR_CONNECTIONTERMINATED: return "Connection terminated";
        case ERR_BADSTATE: return "Bad state";
        case ERR_NODATA: return "No data";
        case ERR_NOTSUPPORTED: return "Not supported";
        default: return "Error";
    }
}
OUT const char *pa_get_library_version(void) { HIT(); return "16.1.0"; }
OUT void *pa_xmalloc(size_t n) { HIT(); return malloc(n ? n : 1); }
OUT void *pa_xmalloc0(size_t n) { HIT(); return calloc(1, n ? n : 1); }
OUT void *pa_xrealloc(void *p, size_t n) { HIT(); return realloc(p, n ? n : 1); }
OUT void pa_xfree(void *p) { HIT(); free(p); }
OUT char *pa_xstrdup(const char *s) { HIT(); return s ? strdup(s) : NULL; }
OUT char *pa_xstrndup(const char *s, size_t n) { HIT(); return s ? strndup(s, n) : NULL; }
OUT int pa_msleep(unsigned long t) { HIT(); return usleep((useconds_t)t * 1000u); }
OUT int pa_thread_make_realtime(int prio) { HIT(); (void)prio; return -1; }

// the names nobody is expected to call
#define STUB(name) \
    OUT void *name(void); \
    OUT void *name(void) { \
        static int told; \
        HIT(); \
        if (!__atomic_exchange_n(&told, 1, __ATOMIC_RELAXED)) say("pulse: %s is not supported", #name); \
        return NULL; \
    }
#include "pulse_stubs.h"
