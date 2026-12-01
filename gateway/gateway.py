import argparse
import base64
import importlib
import io
import json
import os
import queue
import struct
import sys
import time

from logic import (
    Approval, Capture, Command, Config, Event, Face, Lid, Machine, Motion, Owner, Slot, Tick, Vision,
    is_alarm, slot_present, step, tilt_deg,
)

MPU_ADDR = 0x68
LOOP_SECONDS = 0.2
PUBLISH_EVERY = 2.0
CALIBRATE_SAMPLES = 20


def env(name, default):
    return os.environ.get(name, str(default))


def need(module):
    try:
        return importlib.import_module(module)
    except ImportError:
        sys.exit(
            f"Hardware library '{module}' is missing. On the Pi run: "
            "sudo apt install python3-opencv python3-picamera2 python3-gpiozero, "
            "and create the venv with --system-site-packages."
        )


def read_accel(bus):
    bus.write_byte_data(MPU_ADDR, 0x6B, 0)  # PWR_MGMT_1 = 0 wakes the chip
    raw = bus.read_i2c_block_data(MPU_ADDR, 0x3B, 6)  # ACCEL_XOUT_H .. ACCEL_ZOUT_L
    ax, ay, az = struct.unpack(">hhh", bytes(raw))  # big-endian signed 16-bit
    return ax / 16384, ay / 16384, az / 16384  # 16384 LSB per g at +-2 g


def calibrate(bus):
    print("Calibrating MPU6050: keep the box still for 2 seconds...", flush=True)
    samples = []
    for _ in range(CALIBRATE_SAMPLES):
        try:
            samples.append(read_accel(bus))
        except OSError:
            pass  # a dropped I2C read is fine while the bus settles; keep going
        time.sleep(2 / CALIBRATE_SAMPLES)
    if len(samples) < CALIBRATE_SAMPLES // 2:
        sys.exit(
            "MPU6050 calibration failed: too many I2C errors. "
            "Check its 4 wires (VCC pin 1, GND pin 6, SDA pin 3, SCL pin 5) "
            "and run i2cdetect -y 1 (it must show 68)."
        )
    baseline = tuple(sum(axis) / len(samples) for axis in zip(*samples))
    print(f"Calibrated from {len(samples)}/{CALIBRATE_SAMPLES} samples. "
          "Resting gravity vector: (%.2f, %.2f, %.2f) g" % baseline, flush=True)
    return baseline


def open_camera(spec):
    """Return a function that takes one photo and returns JPEG bytes."""
    if spec == "picamera2":
        picamera2 = need("picamera2")
        try:
            cam = picamera2.Picamera2()
            cam.configure(cam.create_still_configuration(main={"size": (1280, 960)}))
            cam.start()
        except Exception as e:
            sys.exit(f"Pi camera not available ({e}). Check the ribbon cable: rpicam-hello --list-cameras")
        time.sleep(1)  # auto exposure needs a moment before the first photo

        def capture():
            buf = io.BytesIO()
            cam.capture_file(buf, format="jpeg")
            return buf.getvalue()

        return capture

    cv2 = need("cv2")
    cap = cv2.VideoCapture(int(spec) if spec.isdigit() else spec)
    if not cap.isOpened():
        sys.exit(f"Cannot open camera '{spec}'. Check `ls /dev/video*` or the stream URL.")

    def capture():
        for _ in range(5):  # drop buffered frames, they are older than the slot trigger
            cap.read()
        ok, frame = cap.read()
        if not ok:
            raise RuntimeError("camera returned no frame")
        return cv2.imencode(".jpg", frame)[1].tobytes()

    return capture


def open_imu():
    smbus2 = need("smbus2")
    try:
        return smbus2.SMBus(1)
    except OSError as e:
        sys.exit(f"I2C bus 1 not available ({e}). Run: sudo raspi-config nonint do_i2c 0, then reboot.")


def open_slot_sensor():
    gpiozero = need("gpiozero")
    trig, echo = int(env("SLOT_TRIG_PIN", 17)), int(env("SLOT_ECHO_PIN", 4))
    try:
        return gpiozero.DistanceSensor(echo=echo, trigger=trig, max_distance=2.0)
    except Exception as e:
        sys.exit(
            f"HC-SR04 on trig GPIO{trig} / echo GPIO{echo} failed ({e}). "
            "Check the wiring: VCC 5V, Echo needs the 1k/2k divider."
        )


def read_slot_cm(sensor):
    """Distance in cm; None when the echo failed, which gpiozero reports as max_distance."""
    try:
        m = sensor.distance
    except Exception:
        return None
    return None if m >= sensor.max_distance else m * 100.0


def open_servo():
    gpiozero = need("gpiozero")
    pin = int(env("SERVO_PIN", 18))
    lock_angle = int(env("LOCK_ANGLE", 90))
    unlock_angle = int(env("UNLOCK_ANGLE", 0))
    try:
        servo = gpiozero.AngularServo(
            pin, min_angle=0, max_angle=180, min_pulse_width=0.5 / 1000, max_pulse_width=2.5 / 1000
        )
    except Exception as e:
        sys.exit(f"Servo on GPIO{pin} failed ({e}). Check the wiring and the servo power supply.")
    return servo, lock_angle, unlock_angle


def run_check(camera_spec):
    capture = open_camera(camera_spec)
    with open("check.jpg", "wb") as f:
        f.write(capture())
    print("Saved check.jpg. Open it and check the label would be readable.", flush=True)
    bus = open_imu()
    baseline = calibrate(bus)
    slot_sensor = open_slot_sensor()
    print("lid lives on the ESP32; it appears here over MQTT in a real run.", flush=True)
    while True:
        tilt = tilt_deg(read_accel(bus), baseline)
        cm = read_slot_cm(slot_sensor)
        print(f"tilt={tilt:.1f} slot={'no echo' if cm is None else f'{cm:.1f} cm'}", flush=True)
        time.sleep(0.5)


def run_gateway(camera_spec, cfg):
    import paho.mqtt.client as mqtt

    host, port = env("MQTT_HOST", "localhost"), int(env("MQTT_PORT", 1883))
    capture = open_camera(camera_spec)
    bus = open_imu()
    baseline = calibrate(bus)
    slot_sensor = open_slot_sensor()
    servo, lock_angle, unlock_angle = open_servo()

    inbox = queue.Queue()
    client = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2)
    client.on_connect = lambda c, u, f, rc, p: c.subscribe(
        [("parcelbox/vision/result", 1), ("parcelbox/vision/face", 1), ("parcelbox/cmd/approve", 1),
         ("parcelbox/node/lid", 0)]
    )
    client.on_message = lambda c, u, msg: inbox.put((msg.topic, msg.payload))
    try:
        client.connect(host, port, keepalive=30)
    except OSError as e:
        sys.exit(
            f"mqtt failed: cannot reach broker at {host}:{port} ({e}). "
            "Check MQTT_HOST, that both machines are on the same network, and the firewall."
        )
    client.loop_start()
    servo.angle = lock_angle  # the box boots locked, like the node did
    client.publish(
        "parcelbox/gw/approval", json.dumps({"pending": 0, "result": "restart"}), qos=1, retain=True
    )
    client.publish("parcelbox/node/lock", json.dumps({"locked": 1}), retain=True)
    print(f"Gateway running, broker {host}. Ctrl+C to stop.", flush=True)

    def publish_json(topic, payload):
        client.publish(topic, json.dumps(payload))

    last_sent = {}
    last_jpeg = b""
    last_label = {}

    def publish_state(topic, key, payload, now):
        prev = last_sent.get(topic)
        if prev is None or prev[0] != key or now - prev[1] >= PUBLISH_EVERY:
            publish_json(topic, payload)
            last_sent[topic] = (key, now)

    def execute(actions):
        nonlocal last_jpeg
        for action in actions:
            if isinstance(action, Capture):
                try:
                    jpeg = capture()
                except Exception as e:
                    print(f"capture failed: {e}", flush=True)
                    continue
                last_jpeg = jpeg
                client.publish("parcelbox/gw/snapshot", jpeg, qos=1)
                print(f"snapshot sent ({len(jpeg) // 1024} KB), waiting for vision...", flush=True)
            elif isinstance(action, Command):
                locked_now = action.name == "lock"
                servo.angle = lock_angle if locked_now else unlock_angle
                publish_json("parcelbox/node/lock", {"locked": int(locked_now)})
                print(f"command: {action.name} (servo -> {servo.angle:.0f} degrees)", flush=True)
            elif isinstance(action, Approval):
                if action.pending:
                    payload = {
                        "pending": 1, "since": int(time.time()), "timeout_s": int(cfg.approval_timeout),
                        "ocr_text": last_label.get("ocr_text", ""), "caption": last_label.get("caption", ""),
                        "photo": base64.b64encode(last_jpeg).decode("ascii"),
                    }
                    print("approval requested", flush=True)
                else:
                    payload = {"pending": 0, "result": action.result}
                    print(f"approval closed: {action.result}", flush=True)
                client.publish("parcelbox/gw/approval", json.dumps(payload), qos=1, retain=True)
            elif isinstance(action, Event):
                publish_json("parcelbox/gw/event", {"event": action.name})
                print(f"EVENT {action.name}", flush=True)

    def parse(topic, payload):
        if topic == "parcelbox/cmd/approve":
            answer = payload.decode(errors="replace").strip()
            if answer in ("approve", "deny"):
                return Owner(answer == "approve")
            print(f"ignored bad message on {topic}: {answer!r}", flush=True)
            return None
        try:
            data = json.loads(payload)
            match topic:
                case "parcelbox/vision/result":
                    vision = Vision(bool(data["match"]), data.get("ocr_text", ""))
                    last_label.update(ocr_text=vision.text, caption=data.get("caption", ""))
                    return vision
                case "parcelbox/vision/face":
                    return Face(bool(data["match"]))
                case "parcelbox/node/lid":
                    return Lid(bool(data["open"]))
        except (ValueError, KeyError, TypeError) as e:
            print(f"ignored bad message on {topic}: {e}", flush=True)

    machine = Machine()
    last_lid = None   # latest lid level from the ESP32, republished as gw/lid
    try:
        while True:
            now = time.monotonic()
            events = []
            while not inbox.empty():
                event = parse(*inbox.get())
                if isinstance(event, Lid):
                    last_lid = event.open
                if event:
                    events.append(event)

            try:
                accel = read_accel(bus)
            except OSError as e:
                print(f"imu read failed: {e}", flush=True)
                accel = None
            if last_lid is not None:
                publish_state("parcelbox/gw/lid", last_lid, {"open": int(last_lid)}, now)
            cm = read_slot_cm(slot_sensor)
            present = slot_present(cm, machine.slot_present, cfg)
            if present != machine.slot_present:
                events.append(Slot(present))
            if cm is not None:
                publish_state(
                    "parcelbox/gw/slot", present, {"present": int(present), "distance_cm": round(cm, 1)}, now
                )
            if accel is not None:
                alarm = is_alarm(accel, baseline, cfg)
                publish_state(
                    "parcelbox/gw/motion",
                    alarm,
                    {
                        "ax": round(accel[0], 3), "ay": round(accel[1], 3), "az": round(accel[2], 3),
                        "tilt_deg": round(tilt_deg(accel, baseline), 1), "alarm": int(alarm),
                    },
                    now,
                )
                events.append(Motion(alarm))
            events.append(Tick())
            for event in events:
                machine, actions = step(machine, event, now, cfg)
                execute(actions)
            time.sleep(LOOP_SECONDS)
    except KeyboardInterrupt:
        print("Stopping.", flush=True)
    finally:
        client.loop_stop()
        client.disconnect()


def main():
    parser = argparse.ArgumentParser(description="Smart Parcel Box gateway")
    parser.add_argument("--check", action="store_true", help="test sensors and camera, no MQTT")
    args = parser.parse_args()
    cfg = Config(
        slot_near_cm=float(env("SLOT_NEAR_CM", 20)),
        slot_far_cm=float(env("SLOT_FAR_CM", 30)),
        relock_seconds=float(env("RELOCK_SECONDS", 30)),
        vision_timeout=float(env("VISION_TIMEOUT", 20)),
        tilt_alarm_deg=float(env("TILT_ALARM_DEG", 15)),
        accel_alarm_g=float(env("ACCEL_ALARM_G", 0.35)),
        lid_closed_seconds=float(env("LID_CLOSED_SECONDS", 3)),
        approval_timeout=float(env("APPROVAL_TIMEOUT", 60)),
    )
    camera = env("CAMERA", "picamera2")
    try:
        run_check(camera) if args.check else run_gateway(camera, cfg)
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
