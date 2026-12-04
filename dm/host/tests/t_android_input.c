// The Android host's pure input part (android/input_map.c), on the Mac: gamepad key and axis mapping, the on-screen controls and touchscreen routing, the sensor frame, shakes
#include "android/input_map.c"
#include "../../gfx/vk_android/vka_present_fit.h"
#include <stdio.h>

static int fails;
#define CHECK(c, ...) do { if (!(c)) { fails++; printf("FAIL %s:%d: ", __FILE__, __LINE__); printf(__VA_ARGS__); printf("\n"); } } while (0)

static void t_keys(void) {
    // by position: Android's bottom / right / left / top are the Switch's B / A / Y / X
    CHECK(nxin_key_button(AK_BUTTON_A, 0) == DM_BTN_B && nxin_key_button(AK_BUTTON_B, 0) == DM_BTN_A, "A / B by position");
    CHECK(nxin_key_button(AK_BUTTON_X, 0) == DM_BTN_Y && nxin_key_button(AK_BUTTON_Y, 0) == DM_BTN_X, "X / Y by position");
    CHECK(nxin_key_button(AK_BUTTON_A, 1) == DM_BTN_A && nxin_key_button(AK_BUTTON_Y, 1) == DM_BTN_Y, "by label");
    CHECK(nxin_key_button(AK_BUTTON_A, 2) == DM_BTN_A && nxin_key_button(AK_BUTTON_B, 2) == DM_BTN_B
          && nxin_key_button(AK_BUTTON_X, 2) == DM_BTN_Y && nxin_key_button(AK_BUTTON_Y, 2) == DM_BTN_X, "A / B by label, X / Y by position");
    static const struct { int k; uint64_t b; } m[] = {
        {AK_BUTTON_L1, DM_BTN_L}, {AK_BUTTON_R1, DM_BTN_R}, {AK_BUTTON_L2, DM_BTN_ZL}, {AK_BUTTON_R2, DM_BTN_ZR}, {AK_BUTTON_THUMBL, DM_BTN_LS}, {AK_BUTTON_THUMBR, DM_BTN_RS},
        {AK_BUTTON_START, DM_BTN_PLUS}, {AK_BUTTON_SELECT, DM_BTN_MINUS}, {AK_DPAD_UP, DM_BTN_UP}, {AK_DPAD_DOWN, DM_BTN_DOWN}, {AK_DPAD_LEFT, DM_BTN_LEFT}, {AK_DPAD_RIGHT, DM_BTN_RIGHT},
        {AK_BUTTON_MODE, 0}, {AK_BACK, 0}, {AK_BUTTON_C, 0}, {29 /* KEYCODE_A, a keyboard letter */, 0},
    };
    for (size_t i = 0; i < sizeof m / sizeof *m; i++) CHECK(nxin_key_button(m[i].k, 0) == m[i].b, "keycode %d → %#llx", m[i].k, (unsigned long long)nxin_key_button(m[i].k, 0));
    // every button bit is reached exactly once
    uint64_t all = 0; for (int k = 0; k < 300; k++) { uint64_t b = nxin_key_button(k, 0); CHECK(!(all & b), "bit %#llx twice", (unsigned long long)b); all |= b; }
    CHECK(all == 0xffff, "all sixteen buttons: %#llx", (unsigned long long)all);
}
// PEANUTS(upstream-candidate) begin
// anti-deadzone: inside dz stays 0, just past dz jumps to anti_dz, full tilt stays DM_STICK_MAX
static void t_anti_dz(void) {
    int32_t ax, ay;
    nxin_stick_ex(0.01f, 0, 0.02f, 0.30f, &ax, &ay); CHECK(ax == 0 && ay == 0, "anti-dz inside dz: %d %d", ax, ay);
    nxin_stick_ex(0.03f, 0, 0.02f, 0.30f, &ax, &ay); CHECK(ax > DM_STICK_MAX * 0.29 && ax < DM_STICK_MAX * 0.33 && ay == 0, "anti-dz just past dz: %d %d", ax, ay);
    nxin_stick_ex(1.0f, 0, 0.02f, 0.30f, &ax, &ay); CHECK(ax == DM_STICK_MAX && ay == 0, "anti-dz full tilt: %d %d", ax, ay);
}
// PEANUTS(upstream-candidate) end
static void t_pad(void) {
    nxin_pad p = {0}; uint64_t b; int32_t lx, ly, rx, ry;
    nxin_pad_key(&p, AK_BUTTON_B, 1, 0); nxin_pad_key(&p, AK_BUTTON_R1, 1, 0);
    nxin_pad_axis(&p, AA_X, 1); nxin_pad_axis(&p, AA_Y, -1);   // left stick right and up (Android y is down)
    nxin_pad_axis(&p, AA_Z, -0.5f); nxin_pad_axis(&p, AA_RZ, 0.05f);
    nxin_pad_out(&p, 0.1f, &b, &lx, &ly, &rx, &ry);
    CHECK(b == (DM_BTN_A | DM_BTN_R), "buttons %#llx", (unsigned long long)b);
    CHECK(lx == 23170 && ly == 23170, "a diagonal at full tilt stays on the circle: %d %d", lx, ly);
    CHECK(rx < 0 && rx > -DM_STICK_MAX / 2 && ry < 0, "right stick rescaled past the dead zone (y down on Android is y down here too): %d %d", rx, ry);
    nxin_pad_axis(&p, AA_Z, 0.05f); nxin_pad_axis(&p, AA_RZ, -0.05f); nxin_pad_out(&p, 0.1f, &b, &lx, &ly, &rx, &ry);
    CHECK(rx == 0 && ry == 0, "inside the dead zone: %d %d", rx, ry);
    nxin_pad_axis(&p, AA_X, 1); nxin_pad_axis(&p, AA_Y, 0); nxin_pad_out(&p, 0.1f, &b, &lx, &ly, &rx, &ry);
    CHECK(lx == DM_STICK_MAX && ly == 0, "full right: %d %d", lx, ly);
    nxin_pad_key(&p, AK_BUTTON_B, 0, 0);
    // triggers: on above 0.5, off below 0.4; the gas / brake axes count too
    nxin_pad_axis(&p, AA_LTRIGGER, 0.45f); nxin_pad_out(&p, 0.1f, &b, &lx, &ly, &rx, &ry); CHECK(!(b & DM_BTN_ZL), "ZL off at 0.45");
    nxin_pad_axis(&p, AA_LTRIGGER, 0.6f); nxin_pad_out(&p, 0.1f, &b, &lx, &ly, &rx, &ry); CHECK(b & DM_BTN_ZL, "ZL on at 0.6");
    nxin_pad_axis(&p, AA_LTRIGGER, 0.45f); nxin_pad_out(&p, 0.1f, &b, &lx, &ly, &rx, &ry); CHECK(b & DM_BTN_ZL, "ZL holds at 0.45");
    nxin_pad_axis(&p, AA_LTRIGGER, 0.3f); nxin_pad_out(&p, 0.1f, &b, &lx, &ly, &rx, &ry); CHECK(!(b & DM_BTN_ZL), "ZL off at 0.3");
    nxin_pad_axis(&p, AA_GAS, 1); nxin_pad_out(&p, 0.1f, &b, &lx, &ly, &rx, &ry); CHECK(b & DM_BTN_ZR, "gas is ZR");
    // the hat is the D-pad
    nxin_pad_axis(&p, AA_HAT_X, -1); nxin_pad_axis(&p, AA_HAT_Y, 1); nxin_pad_out(&p, 0.1f, &b, &lx, &ly, &rx, &ry);
    CHECK((b & (DM_BTN_LEFT | DM_BTN_DOWN | DM_BTN_UP | DM_BTN_RIGHT)) == (DM_BTN_LEFT | DM_BTN_DOWN), "hat left + down: %#llx", (unsigned long long)b);
    CHECK(!nxin_pad_axis(&p, 32 /* AXIS_GENERIC_1 */, 1), "an unknown axis is not used");
    {   // a batch with Z / RZ keeps RX / RY off the right stick; without Z / RZ, RX / RY are the right stick
        nxin_pad q = {0}; int ax[4] = {AA_Z, AA_RZ, AA_RX, AA_RY}; float v[4] = {0.9f, -0.9f, 0, 0};
        CHECK(nxin_pad_axes(&q, ax, v, 4) && q.rx == 0.9f && q.ry == -0.9f, "Z / RZ win: %f %f", q.rx, q.ry);
        float v2[2] = {0.3f, 0.4f};
        CHECK(nxin_pad_axes(&q, ax + 2, v2, 2) && q.rx == 0.3f && q.ry == 0.4f, "RX / RY alone: %f %f", q.rx, q.ry);
        int bad[1] = {40}; CHECK(!nxin_pad_axes(&q, bad, v, 1), "no used axis");
    }
    CHECK(nxin_pad_axis(&p, AA_X, 0.0f / 0.0f) && p.lx == 0, "NaN reads 0");
}
static int ctl(const nxin_touch *t, uint64_t b) { for (int i = 0; i < t->n; i++) if (t->c[i].kind == NXT_BUTTON && t->c[i].buttons == b) return i; return -1; }
static int stick(const nxin_touch *t, int s) { for (int i = 0; i < t->n; i++) if (t->c[i].kind == NXT_STICK && t->c[i].stick == s) return i; return -1; }
static void t_touch(void) {
    nxin_touch t; nxin_touch_init(&t);
    uint64_t b; int32_t lx, ly, rx, ry; nxin_finger f[16];
    // the default layout has every button once, inside the screen, and no two controls overlap
    uint64_t all = 0;
    for (int i = 0; i < t.n; i++) {
        const nxhost_touch_control *c = &t.c[i]; all |= c->buttons;
        CHECK(c->x > 0 && c->x < 1 && c->y > 0 && c->y < 1 && c->r > 0, "control %d inside the screen", i);
        for (int j = 0; j < i; j++) { float dx, dy, d = dist(&t, &t.c[j], c->x, c->y, &dx, &dy); CHECK(d >= c->r + t.c[j].r - 1e-4f, "controls %s and %s overlap (%.3f < %.3f)", c->label, t.c[j].label, d, c->r + t.c[j].r); }
    }
    CHECK((all & 0xffff) == (0xffff & ~(DM_BTN_LS | DM_BTN_RS)), "every button but the stick clicks: %#llx", (unsigned long long)all);
    CHECK(stick(&t, 0) >= 0 && stick(&t, 1) >= 0, "two sticks");
    // press A, hold the left stick to the right, touch the picture with a third finger
    const nxhost_touch_control *A = &t.c[ctl(&t, DM_BTN_A)], *L = &t.c[stick(&t, 0)];
    CHECK(nxin_touch_event(&t, AM_DOWN, 7, A->x, A->y) == 1, "A down drives the pad");
    float a = t.sw / t.sh;
    CHECK(nxin_touch_event(&t, AM_POINTER_DOWN, 3, L->x + L->r * 0.3f / a, L->y) == 1, "stick grabbed");
    nxin_touch_event(&t, AM_MOVE, 3, L->x + L->r * 2 / a, L->y);   // dragged past the ring: full tilt
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK(b == DM_BTN_A && lx == DM_STICK_MAX && ly == 0 && rx == 0, "A + stick right: %#llx %d %d", (unsigned long long)b, lx, ly);
    nxin_touch_event(&t, AM_MOVE, 3, L->x, L->y - L->r * 0.4f);   // up, half of full tilt (full at 0.8 r)
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK(lx == 0 && ly > DM_STICK_MAX * 0.45 && ly < DM_STICK_MAX * 0.55, "stick up half: %d %d", lx, ly);
    CHECK(nxin_touch_event(&t, AM_POINTER_DOWN, 9, 0.5f, 0.45f) == 2, "a touch in the open is the touchscreen");
    int n = nxin_touch_fingers(&t, f, 16);
    CHECK(n == 1 && f[0].id == 0 && fabsf(f[0].x - 0.5f) < 1e-5f && fabsf(f[0].y - 0.45f) < 1e-5f, "one finger in slot 0: %d", n);
    CHECK(nxin_touch_event(&t, AM_POINTER_DOWN, 11, 0.55f, 0.5f) == 2 && nxin_touch_fingers(&t, f, 16) == 2 && f[1].id == 1, "the second finger takes slot 1");
    nxin_touch_event(&t, AM_POINTER_UP, 9, 0.5f, 0.45f);
    CHECK(nxin_touch_event(&t, AM_POINTER_DOWN, 12, 0.4f, 0.5f) == 2 && nxin_touch_fingers(&t, f, 16) == 2 && (f[0].id == 0 || f[1].id == 0), "a freed slot is reused");
    nxin_touch_event(&t, AM_POINTER_UP, 7, A->x, A->y);
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry); CHECK(b == 0 && ly > 0, "A released, the stick still held");
    nxin_touch_event(&t, AM_CANCEL, 0, 0, 0);
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK(b == 0 && lx == 0 && ly == 0 && nxin_touch_fingers(&t, f, 16) == 0 && t.np == 0, "cancel lets everything go");
    // the D-pad by direction, with a dead spot in its centre
    int di = -1; for (int i = 0; i < t.n; i++) if (t.c[i].kind == NXT_DPAD) di = i;
    const nxhost_touch_control *D = &t.c[di];
    nxin_touch_event(&t, AM_DOWN, 1, D->x, D->y); nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry); CHECK(b == 0, "D-pad centre is nothing");
    nxin_touch_event(&t, AM_MOVE, 1, D->x + D->r * 0.7f / a, D->y + D->r * 0.7f); nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK(b == (DM_BTN_RIGHT | DM_BTN_DOWN), "D-pad down-right: %#llx", (unsigned long long)b);
    nxin_touch_event(&t, AM_MOVE, 1, D->x, D->y - D->r * 0.8f); nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry); CHECK(b == DM_BTN_UP, "slides to up: %#llx", (unsigned long long)b);
    nxin_touch_event(&t, AM_UP, 1, 0, 0);
    // a letterboxed picture: touches map into it, touches in the bars outside any control are dropped
    t.gx = 0.125f; t.gw = 0.75f;
    nxin_touch_event(&t, AM_DOWN, 2, 0.5f, 0.3f); n = nxin_touch_fingers(&t, f, 16);
    CHECK(n == 1 && fabsf(f[0].x - 0.5f) < 1e-5f, "picture coordinates: %.3f", n ? f[0].x : -1);
    nxin_touch_event(&t, AM_MOVE, 2, 0.05f, 0.3f); nxin_touch_fingers(&t, f, 16); CHECK(f[0].x == 0, "a finger that slides off stays on the edge");
    nxin_touch_event(&t, AM_UP, 2, 0, 0);
    CHECK(nxin_touch_event(&t, AM_DOWN, 4, 0.06f, 0.35f) == 0 && nxin_touch_fingers(&t, f, 16) == 0, "a touch in the bar is dropped");
    nxin_touch_event(&t, AM_UP, 4, 0, 0);
    // controls off: a touch on A is a finger
    t.enabled = 0; t.gx = 0; t.gw = 1;
    CHECK(nxin_touch_event(&t, AM_DOWN, 5, A->x, A->y) == 2, "controls off: touchscreen only");
    nxin_touch_event(&t, AM_UP, 5, 0, 0);
}
// The launcher's own layout: its controls drive the pad, a stick click is a button, a held touch is let go when the layout changes, n <= 0 brings the default back
static void t_layout(void) {
    nxin_touch t; nxin_touch_init(&t); uint64_t b; int32_t lx, ly, rx, ry; int kept = -1;
    CHECK(nxin_touch_event(&t, AM_DOWN, 1, t.c[ctl(&t, DM_BTN_A)].x, t.c[ctl(&t, DM_BTN_A)].y) == 1, "A held on the default layout");
    nxhost_touch_control c[3] = {{NXT_STICK, 0, 1, 0.9f, 0.8f, 0.1f, "R"}, {NXT_BUTTON, DM_BTN_RS, 0, 0.8f, 0.6f, 0.04f, "R3"}, {NXT_BUTTON, DM_BTN_B, 7, 0.1f, 0.1f, 0.05f, "B"}};
    CHECK(nxin_touch_set_layout(&t, c, 3, &kept) == 1 && kept == 3 && t.np == 0, "the held A is let go: %d", kept);
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry); CHECK(b == 0, "nothing held after the change");
    CHECK(t.c[2].stick == 0, "a button's stick index is normalised");
    CHECK(nxin_touch_event(&t, AM_DOWN, 2, 0.8f, 0.6f) == 1, "R3 pressed");
    nxin_touch_event(&t, AM_POINTER_DOWN, 3, 0.9f, 0.8f - 0.1f);   // right stick, pushed up past full tilt
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK(b == DM_BTN_RS && rx == 0 && ry == DM_STICK_MAX && lx == 0, "R3 + right stick up: %#llx %d %d", (unsigned long long)b, rx, ry);
    CHECK(nxin_touch_event(&t, AM_POINTER_DOWN, 4, 0.5f, 0.5f) == 2, "the open picture is still the touchscreen");
    CHECK(nxin_touch_set_layout(&t, NULL, 0, &kept) == 3 && kept == 13 && ctl(&t, DM_BTN_A) >= 0, "the default layout back: %d", kept);
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry); CHECK(b == 0 && rx == 0 && ry == 0, "and nothing held");
}
static void t_motion(void) {
    float acc[3], rot[3];
    // lying face up: +9.81 m/s² on z is gravity (0, 0, -1) in the Switch frame
    nxin_motion_to_switch(0, (float[]){0, 0, 9.80665f}, (float[]){0, 0, 0}, acc, rot);
    CHECK(fabsf(acc[2] + 1) < 1e-5f && fabsf(acc[0]) < 1e-6f, "face up: %f %f %f", acc[0], acc[1], acc[2]);
    // ROTATION_90: landscape with the phone's top to the left; held upright, gravity points to the phone's -x, which is the picture's down (-y)... the phone's +x is the picture's up
    nxin_motion_to_switch(1, (float[]){9.80665f, 0, 0}, (float[]){0, 0.5f, 0}, acc, rot);
    CHECK(fabsf(acc[1] + 1) < 1e-5f && fabsf(acc[0]) < 1e-6f, "ROTATION_90 upright: %f %f %f", acc[0], acc[1], acc[2]);
    CHECK(fabsf(rot[0] + 0.5f) < 1e-6f, "ROTATION_90: the phone's y turn is the picture's -x: %f %f %f", rot[0], rot[1], rot[2]);
    nxin_motion_to_switch(3, (float[]){-9.80665f, 0, 0}, (float[]){0, 0, 0}, acc, rot);
    CHECK(fabsf(acc[1] + 1) < 1e-5f, "ROTATION_270 upright: %f %f %f", acc[0], acc[1], acc[2]);
    nxin_motion_to_switch(2, (float[]){0, -9.80665f, 0}, (float[]){0, 0, 0}, acc, rot);
    CHECK(fabsf(acc[1] + 1) < 1e-5f, "ROTATION_180 upright: %f %f %f", acc[0], acc[1], acc[2]);
}
static void t_shake(void) {
    nxin_shake s = {.thr = 1.5f}; uint64_t t = 1000000000ull; int on = 0;
    for (int i = 0; i < 100; i++, t += 10000000) on |= nxin_shake_feed(&s, (float[]){0, 0, -1}, t);
    CHECK(!on, "still: no shake");
    CHECK(nxin_shake_feed(&s, (float[]){2.5f, 0, -1}, t), "a 2.5 G jolt is a shake"); t += 10000000;
    CHECK(nxin_shake_feed(&s, (float[]){0, 0, -1}, t + 50000000), "still shaking 60 ms later");
    CHECK(!nxin_shake_feed(&s, (float[]){0, 0, -1}, t + 200000000), "over 120 ms after the last hit");
    CHECK(!nxin_shake_feed(&s, (float[]){0.8f, 0, -1}, t + 210000000), "0.8 G is no shake");
}
static void t_map(void) {
    nxin_map m; char bad[64];
    CHECK(nxin_map_parse(&m, "BUTTON_A=A, BUTTON_B=B,BUTTON_L2=NONE,BUTTON_C=ZR,BUTTON_Q=A,DPAD_UP=xx", bad, sizeof bad) == 4, "four entries");
    CHECK(!strcmp(bad, "BUTTON_Q=A"), "the first unreadable entry: %s", bad);
    nxin_pad p = {.map = &m}; uint64_t b; int32_t lx, ly, rx, ry;
    CHECK(nxin_pad_button(&p, AK_BUTTON_A, 0) == DM_BTN_A && nxin_pad_button(&p, AK_BUTTON_B, 0) == DM_BTN_B, "A / B by the map, not by position");
    CHECK(nxin_pad_button(&p, AK_BUTTON_X, 0) == DM_BTN_Y && nxin_pad_button(&p, AK_DPAD_UP, 0) == DM_BTN_UP, "unmapped keys keep the default");
    CHECK(nxin_pad_button(&p, AK_BUTTON_A, 2) == DM_BTN_A && nxin_pad_button(&p, AK_BUTTON_X, 1) == DM_BTN_X, "the map wins over labelled; the rest follow it");
    CHECK(nxin_pad_key(&p, AK_BUTTON_L2, 1, 0) == 1 && p.keys == 0, "NONE: consumed, nothing pressed");
    CHECK(nxin_pad_key(&p, AK_BUTTON_C, 1, 0) == 1 && p.keys == DM_BTN_ZR, "BUTTON_C mapped to ZR");
    nxin_pad_key(&p, AK_BUTTON_C, 0, 0); CHECK(p.keys == 0, "released");
    CHECK(nxin_pad_key(&p, AK_BUTTON_Z, 1, 0) == 0, "BUTTON_Z unmapped: not the pad's");
    nxin_pad_axis(&p, AA_LTRIGGER, 1); nxin_pad_axis(&p, AA_RTRIGGER, 1); nxin_pad_out(&p, 0.1f, &b, &lx, &ly, &rx, &ry);
    CHECK(b == DM_BTN_ZR, "the analog L2 follows BUTTON_L2=NONE, R2 stays ZR: %#llx", (unsigned long long)b);
    nxin_map_parse(&m, "DPAD_LEFT=Y,BUTTON_R2=MINUS", bad, sizeof bad);
    nxin_pad q = {.map = &m}; nxin_pad_axis(&q, AA_HAT_X, -1); nxin_pad_axis(&q, AA_RTRIGGER, 1); nxin_pad_out(&q, 0.1f, &b, &lx, &ly, &rx, &ry);
    CHECK(b == (DM_BTN_Y | DM_BTN_MINUS) && !*bad, "the hat and the analog trigger by the map: %#llx", (unsigned long long)b);
    CHECK(nxin_map_parse(&m, "", bad, sizeof bad) == 0 && m.set == 0 && nxin_map_parse(&m, NULL, NULL, 0) == 0, "empty");
    for (int i = 0; i < NXIN_SRC_N; i++) CHECK(nxin_src_of_key(src_keys[i]) == i, "source %s", nxin_src_names[i]);
    for (int i = 0; i < 16; i++) { char spec[32]; snprintf(spec, sizeof spec, "BUTTON_A=%s", nxin_switch_names[i]); nxin_map_parse(&m, spec, bad, sizeof bad); CHECK(m.to[0] == 1ull << i, "%s", spec); }
}
static void t_fit(void) {
    int r[4];
    vka_fit_rect(2400, 1080, 1920, 1080, 0, 100, 5000, 5000, r); CHECK(r[0] == 240 && r[1] == 0 && r[2] == 1920 && r[3] == 1080, "fit, centred: %d %d %d %d", r[0], r[1], r[2], r[3]);
    vka_fit_rect(2400, 1080, 1920, 1080, 0, 100, 0, 5000, r); CHECK(r[0] == 0, "placed left");
    vka_fit_rect(1200, 900, 1920, 1080, 0, 100, 5000, 5000, r); CHECK(r[0] == 0 && r[1] == 112 && r[2] == 1200 && r[3] == 675, "4:3, bars top and bottom: %d %d %d %d", r[0], r[1], r[2], r[3]);
    vka_fit_rect(1200, 900, 1920, 1080, 1, 100, 5000, 5000, r); CHECK(r[0] == 0 && r[1] == 0 && r[2] == 1200 && r[3] == 900, "stretch fills");
    vka_fit_rect(1920, 1080, 0, 0, 0, 100, 5000, 5000, r); CHECK(r[2] <= 1920 && r[3] <= 1080, "no crop: inside the display");
    // Picture size: a share of the fitted (or stretched) rectangle, its aspect kept, placed in the larger free space (PictureFit.rect is the launcher's twin)
    vka_fit_rect(2400, 1080, 1920, 1080, 0, 80, 5000, 5000, r); CHECK(r[0] == 432 && r[1] == 108 && r[2] == 1536 && r[3] == 864, "80 %%, centred: %d %d %d %d", r[0], r[1], r[2], r[3]);
    vka_fit_rect(2400, 1080, 1920, 1080, 0, 80, 5000, 0, r); CHECK(r[1] == 0 && r[0] == 432, "80 %%, top: %d %d", r[0], r[1]);
    vka_fit_rect(1200, 900, 1920, 1080, 1, 50, 5000, 5000, r); CHECK(r[0] == 300 && r[1] == 225 && r[2] == 600 && r[3] == 450, "stretch at 50 %%: %d %d %d %d", r[0], r[1], r[2], r[3]);
    vka_fit_rect(2400, 1080, 1920, 1080, 0, 10, 5000, 5000, r); CHECK(r[2] == 960 && r[3] == 540, "below 50 %% reads as 50: %d %d", r[2], r[3]);
    vka_fit_rect(2400, 1080, 1920, 1080, 0, 0, 5000, 5000, r); CHECK(r[2] == 1920 && r[3] == 1080, "0 (unset) reads as 100");
}
// PEANUTS(touch-game): the phone-first layout — a floating left stick and a look area on the right, and the rules that keep them out of the buttons' way
static void t_touch_mobile(void) {
    nxin_touch t; nxin_touch_init(&t);
    uint64_t b; int32_t lx, ly, rx, ry; nxin_finger f[16];
    float a = t.sw / t.sh;
    // A: the floating stick. Its centre is wherever the thumb lands, so a landing off the layout's place still has the whole ring to push in
    nxhost_touch_control c[3]; memset(c, 0, sizeof c);
    c[0].kind = NXT_STICK_DYNAMIC; c[0].buttons = DM_BTN_B; c[0].stick = 0; c[0].x = 0.30f; c[0].y = 0.72f; c[0].r = 0.30f;
    c[1].kind = NXT_BUTTON; c[1].buttons = DM_BTN_A; c[1].stick = 0; c[1].x = 0.91f; c[1].y = 0.80f; c[1].r = 0.05f;
    c[2].kind = NXT_BUTTON; c[2].buttons = DM_BTN_Y; c[2].stick = 0; c[2].x = 0.73f; c[2].y = 0.80f; c[2].r = 0.04f;
    nxin_touch_set_layout(&t, c, 3, NULL);
    // landed away from the layout's centre (its ring still covers the thumb): the stick starts from the finger, so a nudge walks
    CHECK(nxin_touch_event(&t, AM_DOWN, 1, 0.20f, 0.60f) == 1, "a landing in the floating stick's ring takes it");
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK(b == 0 && lx == 0 && ly == 0, "landing alone is no push");
    nxin_touch_event(&t, AM_MOVE, 1, 0.20f + NXT_DYNAMIC_FULL / a * 2, 0.60f);   // twice the full-tilt distance to the right
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK(lx == DM_STICK_MAX && ly == 0 && b == DM_BTN_B, "pushed out: full right and the sprint it carries (%d %d %#llx)", lx, ly, (unsigned long long)b);
    nxin_touch_event(&t, AM_MOVE, 1, 0.20f + NXT_DYNAMIC_FULL / a * 0.5f, 0.60f);   // half way: below the sprint's threshold
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK(lx > DM_STICK_MAX * 0.4f && lx < DM_STICK_MAX * 0.6f && (b & DM_BTN_B) == 0, "half out: half tilt, no sprint (%d %#llx)", lx, (unsigned long long)b);
    nxin_touch_event(&t, AM_UP, 1, 0.20f, 0.60f);
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK(lx == 0 && ly == 0 && b == 0, "letting go stops the walk");
    // B: a button inside the ring keeps its own touch — the ring must never steal the D-pad or L / ZL that sit near it
    nxhost_touch_control d[2]; memset(d, 0, sizeof d);
    d[0].kind = NXT_STICK_DYNAMIC; d[0].buttons = 0; d[0].stick = 0; d[0].x = 0.30f; d[0].y = 0.72f; d[0].r = 0.40f;   // a ring that covers the button
    d[1].kind = NXT_BUTTON; d[1].buttons = DM_BTN_L; d[1].stick = 0; d[1].x = 0.10f; d[1].y = 0.72f; d[1].r = 0.03f;
    nxin_touch_set_layout(&t, d, 2, NULL);
    CHECK(nxin_touch_event(&t, AM_DOWN, 2, 0.10f, 0.72f) == 1, "a touch on L inside the ring");
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK(b == DM_BTN_L && lx == 0 && ly == 0, "L is pressed, the stick not moved (%#llx %d %d)", (unsigned long long)b, lx, ly);
    nxin_touch_event(&t, AM_CANCEL, 0, 0, 0);
    // C: the look area — a drag turns the right stick by how fast the finger moves, and the finger may leave the rectangle while it is down
    nxin_touch_set_layout(&t, c, 3, NULL);
    nxin_touch_event(&t, AM_CANCEL, 0, 0, 0);
    nxin_touch_set_look(&t, 0.58f, 0, 0.42f, 0.55f);
    CHECK(nxin_touch_event(&t, AM_DOWN, 5, 0.80f, 0.30f) == 1, "a finger in the look area turns the camera");
    CHECK(nxin_touch_fingers(&t, f, 16) == 0, "a look finger is not the touchscreen's");
    nxin_touch_event(&t, AM_MOVE, 5, 0.70f, 0.30f);   // moved a tenth of the width left in 1/60 s
    CHECK(nxin_touch_tick(&t, 1.0f / 60) == 1, "the frame takes the movement");
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK(rx < 0, "a leftward drag turns the camera left (%d)", rx);
    nxin_touch_tick(&t, 1.0f / 60);   // a still frame: no movement left to spend
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK(rx == 0 && ry == 0, "a still finger stops the camera (%d %d)", rx, ry);
    nxin_touch_event(&t, AM_MOVE, 5, 0.50f, 0.30f);
    CHECK(nxin_touch_tick(&t, 1.0f / 60) == 1 && nxin_touch_fingers(&t, f, 16) == 0, "it kept turning outside the rectangle, and is still no finger of the game's");
    nxin_touch_event(&t, AM_UP, 5, 0.50f, 0.30f);
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK(rx == 0 && ry == 0, "letting go stops it at once");
    // D: without a look area the same touch is the game's touchscreen, as it has always been
    nxin_touch_set_look(&t, 0, 0, 0, 0);
    CHECK(nxin_touch_event(&t, AM_DOWN, 6, 0.80f, 0.30f) == 2, "no look area: the touchscreen");
    nxin_touch_event(&t, AM_CANCEL, 0, 0, 0);
    // E: a look area is never reached while the controls are off
    nxin_touch_set_look(&t, 0.58f, 0, 0.42f, 0.55f);
    t.enabled = 0;   // nxhost_touch_controls_enable does this on the device
    CHECK(    nxin_touch_event(&t, AM_DOWN, 8, 0.80f, 0.30f) == 2, "controls off: the look area is the touchscreen's");
    t.enabled = 1;
}
// PEANUTS(touch-game): the feel knobs the in-game panel turns — the stick's full-tilt distance and sprint threshold, and the look area's speed
static void t_touch_tune(void) {
    nxin_touch t; nxin_touch_init(&t);
    uint64_t b; int32_t lx, ly, rx, ry;
    float a = t.sw / t.sh;
    nxhost_touch_control c[1]; memset(c, 0, sizeof c);
    c[0].kind = NXT_STICK_DYNAMIC; c[0].buttons = DM_BTN_B; c[0].stick = 0; c[0].x = 0.30f; c[0].y = 0.72f; c[0].r = 0.35f;
    nxin_touch_set_layout(&t, c, 1, NULL);
    // A: a short full-tilt distance (a small circle) reaches full tilt sooner; a long one needs a further push, and the same push is then a partial tilt
    CHECK(nxin_touch_tune(&t, NXT_DYNAMIC_FULL, 0, 0, 0) == 0, "the compiled values change nothing");
    nxin_touch_tune(&t, 0.30f, 0, 0, 0);
    CHECK(nxin_touch_tune(&t, 0.10f, 0, 0, 0) == 1, "a new full-tilt distance changes the feel");
    nxin_touch_event(&t, AM_DOWN, 1, 0.30f, 0.50f);
    nxin_touch_event(&t, AM_MOVE, 1, 0.30f + 0.12f / a, 0.50f);
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK(lx == DM_STICK_MAX, "0.12 h is full tilt at 0.10 (%d)", lx);
    nxin_touch_tune(&t, 0.30f, 0, 0, 0);
    nxin_touch_event(&t, AM_MOVE, 1, 0.30f + 0.12f / a, 0.50f);
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK(lx > DM_STICK_MAX * 0.3f && lx < DM_STICK_MAX * 0.5f, "the same push is 40 %% at 0.30 (%d)", lx);
    nxin_touch_event(&t, AM_UP, 1, 0.30f, 0.50f);
    // B: the sprint, in two stages. It is ON on the very frame the push reaches the knob (a short platform must be jumpable), then it survives the thumb coming
    //    back in to steer (down to keep × the knob), and only the dead zone or lifting ends it. A guard (ZL / ZR) never starts one
    nxin_touch_tune(&t, 0.20f, 0.90f, 0.65f, 0);
    nxin_touch_event(&t, AM_DOWN, 2, 0.30f, 0.50f);
    nxin_touch_event(&t, AM_MOVE, 2, 0.30f + 0.20f * 0.89f / a, 0.50f);   // just under the knob
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK((b & DM_BTN_B) == 0, "0.89 is still a walk (%#llx)", (unsigned long long)b);
    nxin_touch_event(&t, AM_MOVE, 2, 0.30f + 0.20f * 0.90f / a, 0.50f);   // the knob: ON this very frame, no hold time
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK((b & DM_BTN_B) != 0, "0.90 is a run the frame it is asked for (%#llx)", (unsigned long long)b);
    nxin_touch_event(&t, AM_MOVE, 2, 0.30f + 0.20f * 0.70f / a, 0.50f);   // in off the rim to steer
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK((b & DM_BTN_B) != 0, "0.70 keeps the run: the thumb comes in to steer (%#llx)", (unsigned long long)b);
    nxin_touch_event(&t, AM_MOVE, 2, 0.30f + 0.20f * 0.55f / a, 0.50f);   // under keep × the knob
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK((b & DM_BTN_B) == 0, "under the keep point it walks again (%#llx)", (unsigned long long)b);
    nxin_touch_event(&t, AM_MOVE, 2, 0.30f + 0.20f * 0.95f / a, 0.50f);
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK((b & DM_BTN_B) != 0, "out again still runs (%#llx)", (unsigned long long)b);
    nxin_touch_event(&t, AM_MOVE, 2, 0.30f, 0.50f);   // back to the centre: the dead zone ends it, so the thumb can stop without running in place
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK((b & DM_BTN_B) == 0 && lx == 0 && ly == 0, "the dead zone ends the run (%#llx %d %d)", (unsigned long long)b, lx, ly);
    nxin_touch_event(&t, AM_UP, 2, 0.30f, 0.50f);
    // C: the look area's speed. The same drag over the same frame is a full stick at a low look_full and a partial one at a high look_full
    nxin_touch_set_look(&t, 0.58f, 0, 0.42f, 0.55f);
    nxin_touch_tune(&t, 0, 0, 0, 0.10f);
    nxin_touch_event(&t, AM_DOWN, 3, 0.80f, 0.40f);
    nxin_touch_event(&t, AM_MOVE, 3, 0.80f, 0.38f);   // 0.02 of the height in 0.1 s: 0.2 heights a second
    nxin_touch_tick(&t, 0.1f);
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK(ry == DM_STICK_MAX, "0.2 heights a second is full at 0.10 (%d)", ry);
    nxin_touch_tune(&t, 0, 0, 0, 0.50f);
    nxin_touch_event(&t, AM_MOVE, 3, 0.80f, 0.36f);   // the same speed again
    nxin_touch_tick(&t, 0.1f);
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK(ry > DM_STICK_MAX / 4 && ry < DM_STICK_MAX / 2, "the same speed is 40 %% of the stick at 0.50 (%d)", ry);
    nxin_touch_event(&t, AM_UP, 3, 0.80f, 0.36f);
    // D: a held guard (ZL / ZR) never starts a sprint: a raised shield is a walk in the game, and the shield stays up while the same thumb walks the stick
    nxhost_touch_control g[2]; memset(g, 0, sizeof g);
    g[0].kind = NXT_STICK_DYNAMIC; g[0].buttons = DM_BTN_B; g[0].stick = 0; g[0].x = 0.30f; g[0].y = 0.72f; g[0].r = 0.35f;
    g[1].kind = NXT_BUTTON; g[1].buttons = DM_BTN_ZL; g[1].stick = 0; g[1].x = 0.05f; g[1].y = 0.20f; g[1].r = 0.04f;
    nxin_touch_set_layout(&t, g, 2, NULL);
    nxin_touch_tune(&t, 0.20f, 0.90f, 0.65f, 0);
    nxin_touch_event(&t, AM_DOWN, 6, 0.05f, 0.20f);   // the shield up
    nxin_touch_event(&t, AM_DOWN, 7, 0.30f, 0.50f);
    nxin_touch_event(&t, AM_MOVE, 7, 0.30f + 0.20f / a, 0.50f);   // the stick all the way out
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK((b & DM_BTN_ZL) != 0 && (b & DM_BTN_B) == 0 && lx == DM_STICK_MAX, "shield up: the full stick walks, no sprint (%#llx %d)", (unsigned long long)b, lx);
    nxin_touch_event(&t, AM_UP, 6, 0.05f, 0.20f);   // the shield down, the same stick still out: another push starts the run
    nxin_touch_event(&t, AM_MOVE, 7, 0.30f + 0.20f * 0.99f / a, 0.50f);
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK((b & DM_BTN_ZL) == 0 && (b & DM_BTN_B) != 0, "shield down: the same push runs (%#llx)", (unsigned long long)b);
    // a guard raised while already running ends the run at once: shield up is a walk, never a stuttering half-run
    nxin_touch_event(&t, AM_DOWN, 9, 0.05f, 0.20f);
    nxin_touch_event(&t, AM_MOVE, 7, 0.30f + 0.20f * 0.995f / a, 0.50f);
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK((b & DM_BTN_ZL) != 0 && (b & DM_BTN_B) == 0 && lx > DM_STICK_MAX * 0.9f, "shield raised mid-run: the run ends, the stick still walks (%#llx %d)",
            (unsigned long long)b, lx);
    nxin_touch_event(&t, AM_UP, 9, 0.05f, 0.20f);
    nxin_touch_event(&t, AM_UP, 7, 0.30f, 0.50f);
    // E: the latch — a held button stays held with no finger on it (the panel's tap on ZL / ZR), and the stick then walks with it up
    nxin_touch_set_layout(&t, g, 2, NULL);
    CHECK(nxin_touch_latch(&t, 1, 1) == 1 && nxin_touch_latched(&t, 1) == 1, "the guard latches");
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK((b & DM_BTN_ZL) != 0, "a latched guard is held with no finger on it (%#llx)", (unsigned long long)b);
    nxin_touch_event(&t, AM_DOWN, 8, 0.30f, 0.50f);
    nxin_touch_event(&t, AM_MOVE, 8, 0.30f + 0.20f / a, 0.50f);
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK((b & DM_BTN_B) == 0 && lx == DM_STICK_MAX && (b & DM_BTN_ZL) != 0, "latched: a walk with the shield up (%#llx %d)", (unsigned long long)b, lx);
    nxin_touch_event(&t, AM_UP, 8, 0.30f, 0.50f);
    CHECK(nxin_touch_latch(&t, 1, 0) == 1, "the latch lets go");
    nxin_touch_pad(&t, &b, &lx, &ly, &rx, &ry);
    CHECK((b & DM_BTN_ZL) == 0, "let go: the guard is up no more (%#llx)", (unsigned long long)b);
    CHECK(nxin_touch_latch(&t, 1, 0) == 0, "letting go twice changes nothing");
    CHECK(nxin_touch_latch(&t, 0, 1) == 0, "a stick has no latch");
}
int main(void) {
    t_map(); t_fit();
    t_keys(); t_pad(); t_anti_dz(); t_touch(); t_layout(); t_motion(); t_shake();   // PEANUTS(upstream-candidate)
    t_touch_mobile();   // PEANUTS(touch-game)
    t_touch_tune();     // PEANUTS(touch-game)
    if (fails) { printf("t_android_input: %d failures\n", fails); return 1; }
    printf("t_android_input: ok\n");
    return 0;
}
