package dev.nxnative.android;

import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.InputDevice;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A gamepad's own motion sensors (a DualSense's gyroscope and accelerometer) as the player's six-axis sensor: InputDevice.getSensorManager() of the pad (Android 12+; the
 * launcher's minSdk is 33), the samples to Native.padMotion (host: nxhost_input_motion, which takes the gyro's rest offset off and hands them to the six-axis sensor). Nothing
 * of the phone's own sensors is touched (the host's motion thread does that). A pad that gives no gyroscope (the kernel driver of its Bluetooth link does not expose it, or the
 * pad has none) is logged once and left alone: the phone's sensors stay player 1's until controller motion arrives. Sensors run only while the screen is resumed and the game
 * is not paused, as the phone's do (GameActivity). Registered at 200 Hz, the most Android gives an app without the high-sampling-rate permission.
 */
final class PadMotion {
    private static final int PERIOD_US = 5000;
    // PEANUTS begin: Nintendo's controllers (USB vendor 0x057e: Pro Controller, Joy-Con) through the kernel's hid-nintendo report the controller's own IMU frame: X toward
    // the triggers (forward, away from the player), Y to the left, Z up out of the buttons (the driver turns the right Joy-Con to match). The six-axis sensor wants x right,
    // y forward (away), z up. So hid (x, y, z) -> switch (-y, x, z): yaw alone was right, but pitch and roll were swapped and inverted (issue #117). The old fix negated X
    // and Y only (a half turn about Z), which leaves the pitch/roll axes exchanged: a nod then moved the "right" axis instead of the "forward" one, so leaning the pad back
    // and forth did almost nothing in game. This is a signed permutation of determinant +1 (a proper rotation), so acceleration and rotation are mapped alike and gravity
    // stays consistent with the gyro (motion_fusion.h's motion_map_apply applies the same map to both)
    static final int NINTENDO_VENDOR = 0x057e;
    static boolean nintendoFrame(int vendorId) { return vendorId == NINTENDO_VENDOR; }
    // PEANUTS end
    private final Map<Integer, Pad> pads = new HashMap<>();   // main thread only
    private volatile HandlerThread thread;
    private volatile Handler handler;   // read by the sensor thread too
    private boolean on;

    /** One pad: its sensors, and the last accelerometer sample (the gyroscope sample is sent with it) */
    private final class Pad implements SensorEventListener {
        final int id; final String name; final SensorManager sm; final Sensor acc, gyro;
        final boolean nintendo;   // PEANUTS: hid-nintendo's frame: map (-y, x, z) instead of (x, y, z)
        private final float[] a = new float[3]; private boolean haveA, dead;   // handler thread
        private volatile boolean registered;
        Pad(int id, String name, SensorManager sm, Sensor acc, Sensor gyro, boolean nintendo) { this.id = id; this.name = name; this.sm = sm; this.acc = acc; this.gyro = gyro; this.nintendo = nintendo; }

        /**
         * PEANUTS: the controller's frame to the six-axis sensor's (acc and gyro alike). hid-nintendo: x = forward, y = left, z = up; the sensor wants x = right, y = forward,
         * z = up, i.e. switch = (-hidY, +hidX, +hidZ). Anyone else's pad is taken as already being in the sensor's frame.
         */
        private void mapIn(float[] v) {
            if (!nintendo) return;
            float x = v[0], y = v[1];
            v[0] = -y; v[1] = x;
        }

        @Override public void onSensorChanged(SensorEvent e) {
            if (dead) return;
            if (e.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
                a[0] = e.values[0]; a[1] = e.values[1]; a[2] = e.values[2];
                mapIn(a);   // PEANUTS
                haveA = true;
            } else if (e.sensor.getType() == Sensor.TYPE_GYROSCOPE && haveA) {
                float[] g = { e.values[0], e.values[1], e.values[2] };
                mapIn(g);   // PEANUTS
                if (!Native.padMotion(id, a[0], a[1], a[2], g[0], g[1], g[2])) {
                    dead = true;   // the host takes no controller motion: stop asking
                    if (handler != null) handler.post(() -> unregister(this));
                }
            }
        }
        @Override public void onAccuracyChanged(Sensor s, int accuracy) {}
    }

    /** A gamepad with a player (GameActivity.padConnected) */
    void attach(int deviceId) {
        if (pads.containsKey(deviceId)) return;
        InputDevice d = InputDevice.getDevice(deviceId);
        if (d == null) return;
        SensorManager sm = d.getSensorManager();
        Sensor acc = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER), gyro = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        if (acc == null || gyro == null) {
            List<Sensor> all = sm == null ? null : sm.getSensorList(Sensor.TYPE_ALL);
            Native.note("padmotion: " + d.getName() + " 没有 " + (gyro == null ? "gyroscope" : "accelerometer") + " through Android (sensors: " + (all == null || all.isEmpty() ? "none" : all.size()) + ")");
            pads.put(deviceId, null);   // asked once
            return;
        }
        boolean turn = nintendoFrame(d.getVendorId());   // PEANUTS
        Pad p = new Pad(deviceId, d.getName(), sm, acc, gyro, turn);
        pads.put(deviceId, p);
        Native.note("padmotion: " + p.name + ": gyroscope " + gyro.getName() + ", accelerometer " + acc.getName()
                + (turn ? "; Nintendo controller: hid-nintendo's frame (x forward, y left, z up) mapped to the six-axis sensor's (-y, x, z)" : ""));   // PEANUTS
        if (on) register(p);
    }

    /** A gamepad is gone (GameActivity.onInputDeviceRemoved) */
    void detach(int deviceId) {
        Pad p = pads.remove(deviceId);
        if (p != null) unregister(p);
    }

    /** The screen is resumed and the game runs: the sensors on */
    void resume() {
        if (on) return;
        on = true;
        for (Pad p : pads.values()) if (p != null) register(p);
    }

    /** The screen pauses or the game is paused: the sensors off */
    void pause() {
        if (!on) return;
        on = false;
        for (Pad p : pads.values()) if (p != null) unregister(p);
    }

    /** The screen goes */
    void release() {
        pause(); pads.clear();
        if (thread != null) { thread.quitSafely(); thread = null; handler = null; }
    }

    private void register(Pad p) {
        if (p.registered) return;
        if (thread == null) { thread = new HandlerThread("pad motion"); thread.start(); handler = new Handler(thread.getLooper()); }
        boolean a = p.sm.registerListener(p, p.acc, PERIOD_US, 0, handler), g = p.sm.registerListener(p, p.gyro, PERIOD_US, 0, handler);
        p.registered = a || g;
        if (!a || !g) Native.note("padmotion: " + p.name + ": the sensors did not register (accelerometer " + a + ", gyroscope " + g + ")");
    }

    private void unregister(Pad p) {
        p.sm.unregisterListener(p);
        p.registered = false;
    }
}
