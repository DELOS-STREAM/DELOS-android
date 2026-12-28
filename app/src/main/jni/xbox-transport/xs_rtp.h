// What an Xbox stream reads from RTP and says in RTCP: packet headers, H.264 parameter sets, the order of the video packets with its frames
// and losses, and the feedback packets. Plain C without the transport library, allocation or locks: the owner serialises the calls.
// RFC 3550 (RTP, RTCP), RFC 3611 (extended reports), RFC 4585 (NACK, PLI), RFC 5104 (FIR), RFC 6184 (H.264 payload), ITU-T H.264 7.3.2.1 (SPS).
#ifndef XS_RTP_H
#define XS_RTP_H

#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef struct {
    uint8_t payload_type;
    bool marker;
    uint16_t sequence;
    uint32_t timestamp;
    uint32_t ssrc;
    const uint8_t *payload; // inside the packet; padding and header extensions are left out
    size_t payload_size;
} xs_rtp_packet;

// Reads one RTP packet; false when it is not a whole version 2 packet.
bool xs_rtp_parse(const uint8_t *data, size_t size, xs_rtp_packet *out);

typedef struct {
    int width;
    int height;
    int profile_idc;
    int level_idc;
} xs_sps;

// Reads the picture size (after cropping) of one SPS NAL unit, starting at its header byte; false when it is damaged.
bool xs_sps_parse(const uint8_t *nal, size_t size, xs_sps *out);

// ---- Reception statistics of one SSRC (RFC 3550, 6.4.1, A.3 and A.8), for the receiver report ----

typedef struct {
    uint32_t ssrc;
    uint32_t clock_rate;
    bool started;
    uint32_t base;    // extended sequence numbers
    uint32_t highest;
    uint32_t received;
    uint32_t reported_expected;
    uint32_t reported_received;
    double jitter;
    double transit;
    uint32_t last_sr;    // the middle 32 bits of the last sender report's NTP time, 0 before one
    int64_t last_sr_ms;
} xs_source;

void xs_source_packet(xs_source *source, const xs_rtp_packet *packet, int64_t now_ms);
// Notes a sender report (packet type 200) of this source.
void xs_source_sender_report(xs_source *source, uint32_t ntp_seconds, uint32_t ntp_fraction, int64_t now_ms);

// ---- Video frames ----

#define XS_VIDEO_WINDOW 2048       // packets followed at once; a power of two
#define XS_VIDEO_GIVE_UP_MS 100    // a missing packet counts as lost after this time at the latest
#define XS_VIDEO_NACK_EVERY_MS 50  // at most one request per packet in this time
#define XS_VIDEO_PAYLOAD 1500      // the most one packet can hold
#define XS_VIDEO_FRAME_TICKS 1500  // one frame of 60 a second on the 90 kHz clock

typedef struct {
    uint64_t packets;           // video packets, repeated ones left out
    uint64_t bytes;             // whole RTP packets of the video, retransmissions included
    uint64_t frames;            // complete frames: every packet from the first to the marker arrived
    uint64_t frames_damaged;    // frames seen with a packet or the marker missing
    uint64_t packets_lost;      // never arrived in time
    uint64_t packets_recovered; // arrived late or by retransmission, in time
    uint64_t keyframes;         // complete IDR frames
    xs_sps first_sps;           // width 0 before the first parameter set
    xs_sps sps;                 // the current one
    uint32_t sps_changes;       // how often the size changed after the first
    uint64_t packets_late;      // came after they were given up
    uint64_t packets_twice;     // came again although they were there: out of order, so asked for before they arrived by themselves
} xs_video_totals;

typedef struct {
    uint32_t timestamp;
    int64_t missing_since_ms;
    int64_t nacked_ms;
    uint8_t nacks; // up to 2
    uint8_t state;
    bool marker;
    bool empty;
    bool idr;
    uint16_t size;
    int64_t arrived_ms;
} xs_video_slot;

// Where the video goes: the payloads in their order, then the end of their frame. Both NULL: it is only counted.
typedef struct {
    void (*payload)(void *user, const uint8_t *payload, size_t size, bool first);
    // [complete]: nothing of the frame is missing. [number] counts the frames from 1, the ones that never came as well.
    void (*frame)(void *user, bool complete, uint32_t number, uint32_t timestamp, int64_t first_ms, int64_t last_ms);
    void *user;
    uint8_t *payloads; // XS_VIDEO_WINDOW * XS_VIDEO_PAYLOAD bytes
} xs_video_sink;

typedef struct {
    xs_video_totals totals;
    bool started;
    uint32_t next;    // extended sequence number to consume next
    uint32_t highest; // newest seen
    bool frame_open;
    bool frame_damaged;
    bool frame_idr;
    bool frame_begun;
    bool gap;         // packets were lost since the last consumed one
    uint32_t frame_timestamp;
    uint32_t frame_number;
    int64_t frame_first_ms, frame_last_ms;
    bool wants_keyframe;
    bool keyframe_at_gap; // a missing packet asks for a keyframe at once, not only when it is given up
    int64_t give_up_ms, nack_every_ms;
    xs_video_sink sink;
    xs_video_slot slots[XS_VIDEO_WINDOW];
} xs_video;

void xs_video_init(xs_video *video);
// Fits the time between two requests for a packet to the round trip; before the first one the limit above holds. The wait stays the same:
// Wi-Fi goes silent for longer than a round trip, and a keyframe costs more than the wait.
void xs_video_round_trip(xs_video *video, int64_t rtt_ms);
// The sender started a new sequence (another SSRC): what is pending counts as lost, the totals stay.
void xs_video_restart(xs_video *video);
// One packet of the video stream (a retransmission already unwrapped by xs_rtx_unwrap). [wire_size] is its size as received.
void xs_video_packet(xs_video *video, const xs_rtp_packet *packet, size_t wire_size, int64_t now_ms);
// Gives up on packets missing for too long. Call it at least every 20 ms.
void xs_video_tick(xs_video *video, int64_t now_ms);
// The sequence numbers to ask for again now, at most [capacity]; each counts as asked.
size_t xs_video_nacks(xs_video *video, uint16_t *out, size_t capacity, int64_t now_ms);

// How long the repetition of [sequence] took from the only request for it; -1 when it was not asked for exactly once, or is not missing any more.
// Ask before the repeated packet goes to xs_video_packet.
int32_t xs_video_repair_ms(const xs_video *video, uint16_t sequence, int64_t now_ms);

// ---- The round trip to the sender ----
// The data channels cannot tell it: their association waits for acknowledgements, which a receiver may hold back for 200 ms (RFC 9260, 6.2).
// A receiver of media measures it with an extended report (RFC 3611, 4.4 and 4.5). Where the sender does not answer those, the data
// channels tell it after all once no packet travels alone (xs_input_pair): the second of two is acknowledged at once. Until then a packet
// that had to be repeated tells it, a little too long rather than too short.

typedef enum { XS_ROUND_TRIP_NONE = 0, XS_ROUND_TRIP_REPORT = 1, XS_ROUND_TRIP_REPAIR = 2, XS_ROUND_TRIP_CHANNELS = 3 } xs_round_trip_source;

#define XS_ROUND_TRIP_FRESH_US 10000000 // older ones say nothing about now

typedef struct {
    xs_round_trip_source source;
    int64_t smoothed_us;
    int64_t measured_us; // when
} xs_round_trip;

// Takes the answers to our reference times out of one RTCP packet of type 207; true when there was one.
bool xs_round_trip_report(xs_round_trip *trip, const uint8_t *packet, size_t size, int64_t now_us);
void xs_round_trip_repair(xs_round_trip *trip, int32_t repair_ms, int64_t now_us);
void xs_round_trip_channels(xs_round_trip *trip, int64_t rtt_us, int64_t now_us);
// Rounded up to whole milliseconds; -1 while unknown.
int32_t xs_round_trip_ms(const xs_round_trip *trip, int64_t now_us);

// Turns a retransmission packet (RFC 4588) into the original one; false when it has no original (padding probes).
bool xs_rtx_unwrap(xs_rtp_packet *packet, uint8_t original_payload_type);

// ---- RTCP writers: each appends one packet to [out] and returns its size, 0 when it does not fit ----

#define XS_RTCP_SENDER_SSRC 1u // we send no media; the value browsers use for receive-only streams

size_t xs_rtcp_receiver_report(uint8_t *out, size_t capacity, xs_source *sources, size_t count, int64_t now_ms);
// Our time, for the sender to send back with how long it kept it (RFC 3611, 4.4).
size_t xs_rtcp_reference_time(uint8_t *out, size_t capacity, int64_t now_us);
size_t xs_rtcp_sdes(uint8_t *out, size_t capacity, const char *cname);
size_t xs_rtcp_remb(uint8_t *out, size_t capacity, uint32_t media_ssrc, uint64_t bits_per_second);
size_t xs_rtcp_nack(uint8_t *out, size_t capacity, uint32_t media_ssrc, const uint16_t *sequences, size_t count);
size_t xs_rtcp_pli(uint8_t *out, size_t capacity, uint32_t media_ssrc);
size_t xs_rtcp_fir(uint8_t *out, size_t capacity, uint32_t media_ssrc, uint8_t request);

#ifdef __cplusplus
}
#endif

#endif
