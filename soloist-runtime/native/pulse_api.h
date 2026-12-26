// What a program sees of PulseAudio's client library, as far as the stand-in (pulse.c) answers it: the published names,
// numbers and structures (https://www.freedesktop.org/software/pulseaudio/doxygen/), written out here. No code of
// PulseAudio. test/pulse_abi.c compares every size and offset with PulseAudio's own headers.
#pragma once
#include <stddef.h>
#include <stdint.h>
#include <sys/time.h>

typedef uint64_t pa_usec_t;
typedef uint32_t pa_volume_t;
typedef struct pa_threaded_mainloop pa_threaded_mainloop;
typedef struct pa_context pa_context;
typedef struct pa_stream pa_stream;
typedef struct pa_operation pa_operation;
typedef struct pa_proplist pa_proplist;
typedef struct pa_format_info pa_format_info;
typedef struct pa_spawn_api pa_spawn_api;

enum { PA_VOLUME_NORM_ = 0x10000, PA_CHANNELS_MAX_ = 32 };
enum { FMT_U8, FMT_ALAW, FMT_ULAW, FMT_S16LE, FMT_S16BE, FMT_FLOAT32LE, FMT_FLOAT32BE, FMT_S32LE, FMT_S32BE, FMT_S24LE,
       FMT_S24BE, FMT_S24_32LE, FMT_S24_32BE, FMT_MAX };
enum { CTX_UNCONNECTED, CTX_CONNECTING, CTX_AUTHORIZING, CTX_SETTING_NAME, CTX_READY, CTX_FAILED, CTX_TERMINATED };
enum { STR_UNCONNECTED, STR_CREATING, STR_READY, STR_FAILED, STR_TERMINATED };
enum { OP_RUNNING, OP_DONE, OP_CANCELLED };
enum { ERR_OK = 0, ERR_INVALID = 3, ERR_NOENTITY = 5, ERR_CONNECTIONTERMINATED = 11, ERR_BADSTATE = 15, ERR_NODATA = 16,
       ERR_NOTSUPPORTED = 19, ERR_MAX = 27 };
enum { STREAM_START_CORKED = 1, SUBSCRIPTION_SINK_INPUT = 4, EVENT_SINK_INPUT = 2, EVENT_NEW = 0, EVENT_CHANGE = 0x10,
       EVENT_REMOVE = 0x20 };

typedef struct pa_sample_spec {
    int format;
    uint32_t rate;
    uint8_t channels;
} pa_sample_spec;

typedef struct pa_channel_map {
    uint8_t channels;
    int map[PA_CHANNELS_MAX_];
} pa_channel_map;

typedef struct pa_cvolume {
    uint8_t channels;
    pa_volume_t values[PA_CHANNELS_MAX_];
} pa_cvolume;

typedef struct pa_buffer_attr {
    uint32_t maxlength, tlength, prebuf, minreq, fragsize;
} pa_buffer_attr;

typedef struct pa_timing_info {
    struct timeval timestamp;
    int synchronized_clocks;
    pa_usec_t sink_usec, source_usec, transport_usec;
    int playing;
    int write_index_corrupt;
    int64_t write_index;
    int read_index_corrupt;
    int64_t read_index;
    pa_usec_t configured_sink_usec, configured_source_usec;
    int64_t since_underrun;
} pa_timing_info;

typedef struct pa_server_info {
    const char *user_name, *host_name, *server_version, *server_name;
    pa_sample_spec sample_spec;
    const char *default_sink_name, *default_source_name;
    uint32_t cookie;
    pa_channel_map channel_map;
} pa_server_info;

typedef struct pa_sink_input_info {
    uint32_t index;
    const char *name;
    uint32_t owner_module, client, sink;
    pa_sample_spec sample_spec;
    pa_channel_map channel_map;
    pa_cvolume volume;
    pa_usec_t buffer_usec, sink_usec;
    const char *resample_method, *driver;
    int mute;
    pa_proplist *proplist;
    int corked, has_volume, volume_writable;
    pa_format_info *format;
} pa_sink_input_info;

typedef struct pa_sink_info {
    const char *name;
    uint32_t index;
    const char *description;
    pa_sample_spec sample_spec;
    pa_channel_map channel_map;
    uint32_t owner_module;
    pa_cvolume volume;
    int mute;
    uint32_t monitor_source;
    const char *monitor_source_name;
    pa_usec_t latency;
    const char *driver;
    int flags;
    pa_proplist *proplist;
    pa_usec_t configured_latency;
    pa_volume_t base_volume;
    int state;
    uint32_t n_volume_steps, card, n_ports;
    void **ports;
    void *active_port;
    uint8_t n_formats;
    pa_format_info **formats;
} pa_sink_info;

// the event loop's own calls. The stand-in hands them out because pa_context_new wants them; it answers none of them
typedef struct pa_mainloop_api {
    void *userdata;
    void *(*io_new)(struct pa_mainloop_api *, int, int, void *, void *);
    void (*io_enable)(void *, int);
    void (*io_free)(void *);
    void (*io_set_destroy)(void *, void *);
    void *(*time_new)(struct pa_mainloop_api *, const struct timeval *, void *, void *);
    void (*time_restart)(void *, const struct timeval *);
    void (*time_free)(void *);
    void (*time_set_destroy)(void *, void *);
    void *(*defer_new)(struct pa_mainloop_api *, void *, void *);
    void (*defer_enable)(void *, int);
    void (*defer_free)(void *);
    void (*defer_set_destroy)(void *, void *);
    void (*quit)(struct pa_mainloop_api *, int);
} pa_mainloop_api;

typedef void (*pa_free_cb_t)(void *);
typedef void (*pa_context_notify_cb_t)(pa_context *, void *);
typedef void (*pa_context_success_cb_t)(pa_context *, int, void *);
typedef void (*pa_context_subscribe_cb_t)(pa_context *, int, uint32_t, void *);
typedef void (*pa_server_info_cb_t)(pa_context *, const pa_server_info *, void *);
typedef void (*pa_sink_info_cb_t)(pa_context *, const pa_sink_info *, int, void *);
typedef void (*pa_sink_input_info_cb_t)(pa_context *, const pa_sink_input_info *, int, void *);
typedef void (*pa_stream_notify_cb_t)(pa_stream *, void *);
typedef void (*pa_stream_success_cb_t)(pa_stream *, int, void *);
typedef void (*pa_stream_request_cb_t)(pa_stream *, size_t, void *);
typedef void (*pa_operation_notify_cb_t)(pa_operation *, void *);
