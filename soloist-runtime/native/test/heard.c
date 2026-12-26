// What does the sound stand-in answer when a program asks how much is still to be heard? Tests only: opens a stream, fills
// it, and then says for each line on its standard input what the stand-in answers: "sink N latency N heard N", microseconds.
#include "../pulse_api.h"
#include <stdio.h>
#include <unistd.h>

pa_threaded_mainloop *pa_threaded_mainloop_new(void);
int pa_threaded_mainloop_start(pa_threaded_mainloop *);
void pa_threaded_mainloop_lock(pa_threaded_mainloop *);
void pa_threaded_mainloop_unlock(pa_threaded_mainloop *);
pa_mainloop_api *pa_threaded_mainloop_get_api(pa_threaded_mainloop *);
pa_context *pa_context_new(pa_mainloop_api *, const char *);
int pa_context_connect(pa_context *, const char *, int, const pa_spawn_api *);
int pa_context_get_state(const pa_context *);
pa_stream *pa_stream_new(pa_context *, const char *, const pa_sample_spec *, const pa_channel_map *);
int pa_stream_connect_playback(pa_stream *, const char *, const pa_buffer_attr *, int, const pa_cvolume *, pa_stream *);
int pa_stream_get_state(const pa_stream *);
size_t pa_stream_writable_size(const pa_stream *);
int pa_stream_write(pa_stream *, const void *, size_t, pa_free_cb_t, int64_t, int);
const pa_timing_info *pa_stream_get_timing_info(pa_stream *);
int pa_stream_get_latency(pa_stream *, pa_usec_t *, int *);
int pa_stream_get_time(pa_stream *, pa_usec_t *);

int main(void) {
    static const float quiet[882];
    const pa_sample_spec ss = {FMT_FLOAT32LE, 44100, 2};
    pa_threaded_mainloop *m = pa_threaded_mainloop_new();
    pa_threaded_mainloop_start(m);
    pa_threaded_mainloop_lock(m);
    pa_context *c = pa_context_new(pa_threaded_mainloop_get_api(m), "heard");
    pa_context_connect(c, NULL, 0, NULL);
#define UNTIL(ready) while (!(ready)) { pa_threaded_mainloop_unlock(m); usleep(1000); pa_threaded_mainloop_lock(m); }
    UNTIL(pa_context_get_state(c) == CTX_READY)
    pa_stream *s = pa_stream_new(c, "heard", &ss, NULL);
    pa_stream_connect_playback(s, NULL, NULL, 0, NULL, NULL);
    UNTIL(pa_stream_get_state(s) == STR_READY)
    // (nobody reads the pipe: once it is full nothing moves any more, and the answers hang on the app's number alone)
    for (int still = 0; still < 300; still++) {
        while (pa_stream_writable_size(s) >= sizeof quiet) pa_stream_write(s, quiet, sizeof quiet, NULL, 0, 0), still = 0;
        pa_threaded_mainloop_unlock(m);
        usleep(1000);
        pa_threaded_mainloop_lock(m);
    }
    puts("full");
    fflush(stdout);
    for (char line[8]; fgets(line, sizeof line, stdin);) {
        pa_usec_t latency = 0, heard = 0;
        pa_stream_get_latency(s, &latency, NULL);
        pa_stream_get_time(s, &heard);
        printf("sink %llu latency %llu heard %llu\n", (unsigned long long)pa_stream_get_timing_info(s)->sink_usec,
               (unsigned long long)latency, (unsigned long long)heard);
        fflush(stdout);
    }
    _exit(0); // (its pump waits at the full pipe)
}
