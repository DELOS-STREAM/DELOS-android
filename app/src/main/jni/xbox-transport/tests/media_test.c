// Pictures out of packets (xs_rtp.c with xs_h264.c) against a sender that loses, repeats, reorders and repairs packets, and the automatic
// bitrate (xs_rate.c). tools/xbox/test-transport.sh
#include "../xs_h264.h"
#include "../xs_rate.h"

#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static int failures;
#define CHECK(name, condition) do { if (!(condition)) { printf("FAILED %s: %s (line %d)\n", name, #condition, __LINE__); failures++; } } while (0)

// 1280 x 720, made by an Android encoder
static const uint8_t SPS[] = {0x67, 0x42, 0x80, 0x1f, 0xda, 0x01, 0x40, 0x16, 0xe8, 0x06, 0xd0, 0xa1, 0x35}, PPS[] = {0x68, 0xce, 0x3c, 0x80};

typedef struct { uint8_t data[1200]; size_t size; bool marker; uint32_t timestamp; } packet;
typedef struct { uint8_t *picture; size_t size; bool idr; } source;

enum { FRAMES = 1200, MOST = 20000 };
static source sources[FRAMES];
static packet packets[MOST];
static int count;

static void push(const uint8_t *data, size_t size, int frame) {
    packet *p = &packets[count++];
    memcpy(p->data, data, size);
    p->size = size;
    p->marker = false;
    p->timestamp = (uint32_t)frame * XS_VIDEO_FRAME_TICKS;
}

// Each frame: every 50th an IDR behind a STAP-A with its parameter sets, two slices, in single units or fragments by their size
static void make(void) {
    srand(11);
    for (int f = 0; f < FRAMES; f++) {
        source *s = &sources[f];
        s->idr = f % 50 == 0;
        s->picture = malloc(20000);
        if (s->idr) {
            uint8_t stap[64] = {24, 0, sizeof(SPS)};
            memcpy(stap + 3, SPS, sizeof(SPS));
            stap[3 + sizeof(SPS)] = 0;
            stap[4 + sizeof(SPS)] = sizeof(PPS);
            memcpy(stap + 5 + sizeof(SPS), PPS, sizeof(PPS));
            push(stap, 5 + sizeof(SPS) + sizeof(PPS), f);
        }
        for (int slice = 0; slice < 2; slice++) {
            size_t size = 2 + (size_t)rand() % (s->idr ? 9000 : 3000);
            uint8_t *nal = s->picture + s->size + 4;
            memcpy(s->picture + s->size, "\0\0\0\1", 4);
            nal[0] = s->idr ? 0x65 : 0x41;
            for (size_t i = 1; i < size; i++) nal[i] = (uint8_t)rand();
            s->size += size + 4;
            if (size <= 1100) {
                push(nal, size, f);
            } else {
                for (size_t at = 1; at < size; at += 1100) {
                    uint8_t part[1200] = {(uint8_t)((nal[0] & 0xE0) | 28), (uint8_t)(nal[0] & 0x1F)};
                    size_t length = size - at < 1100 ? size - at : 1100;
                    if (at == 1) part[1] |= 0x80;
                    if (at + length == size) part[1] |= 0x40;
                    memcpy(part + 2, nal + at, length);
                    push(part, length + 2, f);
                }
            }
        }
        packets[count - 1].marker = true;
    }
}

typedef struct { xs_h264 frame; int whole, broken, wrong; uint32_t last; } receiver;

static void on_payload(void *user, const uint8_t *payload, size_t size, bool first) {
    receiver *r = user;
    if (first) xs_h264_begin(&r->frame);
    xs_h264_add(&r->frame, payload, size);
}

static void on_frame(void *user, bool complete, uint32_t number, uint32_t timestamp, int64_t first, int64_t last) {
    receiver *r = user;
    (void)first; (void)last;
    if (!complete || !xs_h264_complete(&r->frame)) { r->broken++; return; }
    r->whole++;
    const source *s = &sources[timestamp / XS_VIDEO_FRAME_TICKS];
    // The number names the frame even when others are gone, unless the first ones were
    if (r->frame.size != s->size || memcmp(r->frame.picture, s->picture, s->size) || r->frame.idr != s->idr || number != timestamp / XS_VIDEO_FRAME_TICKS + 1) r->wrong++;
    if (r->last >= number) r->wrong++;
    r->last = number;
}

// Sends everything, one packet a millisecond, with [loss] of a thousand packets lost; a request brings one back after [rtt] ms, or never
static void run(const char *name, int loss, int rtt, bool repairs, int gap_from, int gap_to, receiver *r, xs_video *v) {
    static int64_t due[MOST];
    static uint8_t *payloads;
    if (!payloads) payloads = malloc((size_t)XS_VIDEO_WINDOW * XS_VIDEO_PAYLOAD);
    memset(r, 0, sizeof(*r));
    xs_video_init(v);
    xs_video_round_trip(v, rtt);
    v->sink = (xs_video_sink){on_payload, on_frame, r, payloads};
    memset(due, 0, sizeof(due));
    int64_t now = 1000;
    for (int i = 0; i < count + 300; i++, now++) {
        xs_rtp_packet p;
        #define SEND(n) do { const packet *k = &packets[n]; p = (xs_rtp_packet){.marker = k->marker, .sequence = (uint16_t)(65000 + (n)), .timestamp = k->timestamp, \
            .ssrc = 1, .payload = k->data, .payload_size = k->size}; xs_video_packet(v, &p, k->size + 12, now); } while (0)
        if (i < count) {
            bool lost = rand() % 1000 < loss || (i >= gap_from && i < gap_to);
            if (!lost) SEND(i);
            if (!lost && rand() % 50 == 0) SEND(i); // twice
        }
        for (int n = i > 2000 ? i - 2000 : 0; n < i && n < count; n++) if (due[n] == now) SEND(n);
        uint16_t asked[64];
        size_t n = xs_video_nacks(v, asked, 64, now);
        for (size_t k = 0; k < n; k++) {
            int index = (uint16_t)(asked[k] - 65000);
            while (index + 65536 <= i) index += 65536;
            if (repairs && rand() % 1000 >= loss) due[index] = now + rtt;
        }
        xs_video_tick(v, now);
    }
    printf("media_test: %s: %d whole, %d broken, %llu packets lost, %llu repaired\n", name, r->whole, r->broken,
           (unsigned long long)v->totals.packets_lost, (unsigned long long)v->totals.packets_recovered);
    CHECK(name, r->wrong == 0);
    xs_h264_free(&r->frame);
}

static void test_pictures(void) {
    static xs_video v;
    receiver r;
    make();
    run("clean", 0, 5, true, 0, 0, &r, &v);
    CHECK("clean", r.whole == FRAMES && r.broken == 0 && v.totals.sps.width == 1280);
    run("3 % lost and repaired", 30, 8, true, 0, 0, &r, &v);
    CHECK("repaired", r.whole >= FRAMES - 6 && v.totals.packets_recovered > 20);
    run("3 % lost for good", 30, 8, false, 0, 0, &r, &v);
    CHECK("not repaired", r.broken > 20 && r.whole > 100 && r.whole + r.broken <= FRAMES);
    run("a long outage", 0, 8, false, 600, 600 + 700, &r, &v);
    CHECK("outage", r.whole > 100 && v.totals.packets_lost == 700 && v.wants_keyframe == false);
    run("an outage beyond the window", 0, 8, false, 100, 100 + XS_VIDEO_WINDOW + 200, &r, &v);
    CHECK("long outage", r.whole > 100 && v.totals.packets_lost == XS_VIDEO_WINDOW + 200);
}

static void test_units(void) {
    xs_h264 f;
    xs_h264_init(&f);
    const struct { const char *name; uint8_t data[8]; size_t size; bool whole; } rows[] = {
        {"slice", {0x41, 1, 2}, 3, true},
        {"delimiter alone", {0x09, 0x10}, 2, false},
        {"IDR without parameter sets", {0x65, 1}, 2, false},
        {"fragment without its start", {0x7C, 0x01, 1}, 3, false},
        {"fragment without its end", {0x7C, 0x81, 1}, 3, false},
        {"fragment cut short", {0x7C, 0x81}, 2, false},
        {"aggregate with a wrong length", {24, 0, 9, 0x41, 1}, 5, false},
        {"aggregate cut in the length", {24, 0, 2, 0x41, 1, 0}, 6, false},
        {"aggregate", {24, 0, 2, 0x41, 1}, 5, true},
        {"interleaved mode", {25, 0, 2, 0x41, 1}, 5, false},
    };
    for (size_t i = 0; i < sizeof(rows) / sizeof(rows[0]); i++) {
        uint8_t *exact = malloc(rows[i].size);
        memcpy(exact, rows[i].data, rows[i].size);
        xs_h264_begin(&f);
        xs_h264_add(&f, exact, rows[i].size);
        CHECK(rows[i].name, xs_h264_complete(&f) == rows[i].whole);
        free(exact);
    }
    // Noise never writes or reads past an end (the sanitizers watch)
    for (int i = 0; i < 200000; i++) {
        size_t size = (size_t)(rand() % 60);
        uint8_t *noise = malloc(size ? size : 1);
        for (size_t k = 0; k < size; k++) noise[k] = (uint8_t)rand();
        if (size && i % 2) noise[0] = i % 4 == 1 ? 24 : 28;
        if (i % 5 == 0) xs_h264_begin(&f);
        xs_h264_add(&f, noise, size);
        free(noise);
    }
    xs_h264_free(&f);
}

static void test_rate(void) {
    xs_rate r;
    xs_rate_init(&r, 20000000, false, true);
    CHECK("fixed", xs_rate_second(&r, 1000, 500, 0) == 20000000);
    xs_rate_init(&r, 20000000, true, true);
    CHECK("clean", xs_rate_second(&r, 1000, 0, 0) == 20000000);
    CHECK("repaired loss does not count", xs_rate_second(&r, 1000, 0, 200) == 20000000);
    CHECK("gives way", xs_rate_second(&r, 1000, 100, 0) == 16000000);
    CHECK("holds", xs_rate_second(&r, 1000, 30, 0) == 16000000);
    CHECK("an outage without a packet says nothing", xs_rate_second(&r, 0, 0, 0) == 16000000);
    CHECK("comes back", xs_rate_second(&r, 1000, 0, 0) == 17000000);
    for (int i = 0; i < 50; i++) xs_rate_second(&r, 100, 100, 0);
    CHECK("never below the least", r.current == XS_RATE_LEAST);
    for (int i = 0; i < 50; i++) xs_rate_second(&r, 1000, 0, 0);
    CHECK("never above the player's", r.current == 20000000);
    xs_rate_init(&r, 20000000, true, false);
    CHECK("all loss counts", xs_rate_second(&r, 1000, 0, 200) == 16000000);
    xs_rate_init(&r, 1000000, true, true);
    CHECK("a ceiling under the least", xs_rate_second(&r, 100, 100, 0) == 1000000);
}

int main(void) {
    test_pictures();
    test_units();
    test_rate();
    for (int i = 0; i < FRAMES; i++) free(sources[i].picture);
    if (failures == 0) printf("media_test: all passed\n");
    return failures != 0;
}
