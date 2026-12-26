// Compares pulse_api.h with PulseAudio's own headers (libpulse-dev, tests only): every size and offset, and the numbers
// the stand-in uses. Prints nothing when they agree; does not link anything.
#define _GNU_SOURCE
#include <pulse/pulseaudio.h>
#define pa_usec_t my_usec_t
#define pa_volume_t my_volume_t
#define pa_threaded_mainloop my_threaded_mainloop
#define pa_context my_context
#define pa_stream my_stream
#define pa_operation my_operation
#define pa_proplist my_proplist
#define pa_format_info my_format_info
#define pa_spawn_api my_spawn_api
#define pa_sample_spec my_sample_spec
#define pa_channel_map my_channel_map
#define pa_cvolume my_cvolume
#define pa_buffer_attr my_buffer_attr
#define pa_timing_info my_timing_info
#define pa_server_info my_server_info
#define pa_sink_input_info my_sink_input_info
#define pa_sink_info my_sink_info
#define pa_mainloop_api my_mainloop_api
#define pa_free_cb_t my_free_cb_t
#define pa_context_notify_cb_t my_c1
#define pa_context_success_cb_t my_c2
#define pa_context_subscribe_cb_t my_c3
#define pa_server_info_cb_t my_c4
#define pa_sink_info_cb_t my_c5
#define pa_sink_input_info_cb_t my_c6
#define pa_stream_notify_cb_t my_c7
#define pa_stream_success_cb_t my_c8
#define pa_stream_request_cb_t my_c9
#define pa_operation_notify_cb_t my_c10
#include "../pulse_api.h"
#undef pa_sample_spec
#undef pa_channel_map
#undef pa_cvolume
#undef pa_buffer_attr
#undef pa_timing_info
#undef pa_server_info
#undef pa_sink_input_info
#undef pa_sink_info
#undef pa_mainloop_api
#define SIZE(t) _Static_assert(sizeof(struct pa_##t) == sizeof(struct my_##t), #t)
#define AT(t, f) _Static_assert(offsetof(struct pa_##t, f) == offsetof(struct my_##t, f), #t "." #f)
#define NUM(a, b) _Static_assert((int)(a) == (int)(b), #a)
SIZE(sample_spec); AT(sample_spec, rate); AT(sample_spec, channels);
SIZE(channel_map); AT(channel_map, map);
SIZE(cvolume); AT(cvolume, values);
SIZE(buffer_attr); AT(buffer_attr, tlength); AT(buffer_attr, prebuf); AT(buffer_attr, minreq);
SIZE(timing_info); AT(timing_info, sink_usec); AT(timing_info, transport_usec); AT(timing_info, playing);
AT(timing_info, write_index); AT(timing_info, read_index); AT(timing_info, configured_sink_usec); AT(timing_info, since_underrun);
SIZE(server_info); AT(server_info, sample_spec); AT(server_info, default_sink_name); AT(server_info, channel_map);
SIZE(sink_input_info); AT(sink_input_info, sample_spec); AT(sink_input_info, volume); AT(sink_input_info, driver);
AT(sink_input_info, corked); AT(sink_input_info, has_volume); AT(sink_input_info, format);
SIZE(sink_info); AT(sink_info, sample_spec); AT(sink_info, volume); AT(sink_info, latency); AT(sink_info, proplist);
AT(sink_info, base_volume); AT(sink_info, state); AT(sink_info, n_ports); AT(sink_info, active_port); AT(sink_info, formats);
SIZE(mainloop_api); AT(mainloop_api, time_new); AT(mainloop_api, defer_new); AT(mainloop_api, quit);
NUM(PA_VOLUME_NORM, PA_VOLUME_NORM_); NUM(PA_CHANNELS_MAX, PA_CHANNELS_MAX_);
NUM(PA_SAMPLE_FLOAT32LE, FMT_FLOAT32LE); NUM(PA_SAMPLE_S16LE, FMT_S16LE); NUM(PA_SAMPLE_S32LE, FMT_S32LE);
NUM(PA_SAMPLE_S24LE, FMT_S24LE); NUM(PA_SAMPLE_S24_32LE, FMT_S24_32LE); NUM(PA_SAMPLE_MAX, FMT_MAX);
NUM(PA_CONTEXT_READY, CTX_READY); NUM(PA_CONTEXT_TERMINATED, CTX_TERMINATED);
NUM(PA_STREAM_READY, STR_READY); NUM(PA_STREAM_TERMINATED, STR_TERMINATED);
NUM(PA_OPERATION_DONE, OP_DONE); NUM(PA_OPERATION_CANCELLED, OP_CANCELLED);
NUM(PA_ERR_INVALID, ERR_INVALID); NUM(PA_ERR_NOENTITY, ERR_NOENTITY); NUM(PA_ERR_BADSTATE, ERR_BADSTATE);
NUM(PA_ERR_CONNECTIONTERMINATED, ERR_CONNECTIONTERMINATED); NUM(PA_ERR_NODATA, ERR_NODATA); NUM(PA_ERR_NOTSUPPORTED, ERR_NOTSUPPORTED);
NUM(PA_STREAM_START_CORKED, STREAM_START_CORKED); NUM(PA_SUBSCRIPTION_MASK_SINK_INPUT, SUBSCRIPTION_SINK_INPUT);
NUM(PA_SUBSCRIPTION_EVENT_SINK_INPUT, EVENT_SINK_INPUT); NUM(PA_SUBSCRIPTION_EVENT_CHANGE, EVENT_CHANGE); NUM(PA_SUBSCRIPTION_EVENT_REMOVE, EVENT_REMOVE);
NUM(PA_CHANNEL_POSITION_FRONT_LEFT, 1); NUM(PA_CHANNEL_POSITION_FRONT_RIGHT, 2); NUM(PA_CHANNEL_POSITION_AUX0, 12);
