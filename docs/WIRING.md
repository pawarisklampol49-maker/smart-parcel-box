# Wiring guide: every wire, board by board

Follow the sections in order. Each wire gets a number, so you can tick them off as you go.
The pin tables and the reasoning are in [MANUAL-STEPS.md](MANUAL-STEPS.md) sections 5–7; this file is the drawing-only companion.

## 0. The big picture

```
        ┌─────────────── THE BOX ────────────────┐
        │ KY-013  KY-018 (lid light)  KY-032     │   KY-013, KY-018, KY-032 are
        │    │        │            │    (slot)   │   wired to the ESP32.
        │  [ ESP32 ]──USB power                  │
        └─────┬──────────────────────────────────┘
              │ wires run out of the box (HC-SR04, MPU tilt, servo, camera)
        ┌─────┴─────────── next to the box ──────┐      HC-SR04, MPU6050, servo,
        │ [ Raspberry Pi ] ── camera looks at slot│   camera are wired to the Pi.
        └─────┬──────────────────────────────────┘
              │ Wi-Fi (phone hotspot, 2.4 GHz)  ← NO wire between Pi and ESP32!
              │ (lid and slot state also travel over MQTT: node/lid, node/slot)
        ┌─────┴──────────────────────────────────┐
        │ [ Laptop ]  Mosquitto broker (docker)  │   Every message goes through
        │             InfluxDB + Grafana         │   the broker on the laptop.
        │             vision service (OCR)       │
        └────────────────────────────────────────┘
```

Rules that prevent burned boards:

1. **Pi GPIO pins are 3.3 V only.** A 5 V signal on a Pi GPIO kills the Pi — the HC-SR04's Echo **needs the 1 kΩ/2 kΩ divider**.
2. **Pi pin 2 = 5 V** (that's what the HC-SR04 VCC uses; the servo prefers its own 5 V supply). **Pi pins 1/17 = 3.3 V** (MPU6050 VCC).
3. **ESP32 VIN pin = 5 V, 3V3 pin = 3.3 V** (KY-013 and KY-018 — 3.3 V keeps the KY-018's output inside the ADC's range; the KY-032 also runs fine on 3.3 V).
4. Wire colours (suggestion): red = +, black = GND, yellow/blue/green = signals.
5. Wire everything with power **unplugged**, then plug in.

## 1. ESP32 — Sensor Node (breadboard)

Parts: KY-013 (temperature), KY-018 (lid light), KY-032 (slot IR). 9 wires.

```
                    ESP32 DevKit
                   ┌───────────────┐
        KY-013 S ──┤ GPIO34        │
   KY-013 mid(+) ──┤ 3V3           │
     KY-013 (−) ───┤ GND           │
        KY-018 AO ──┤ GPIO32        │
       KY-032 OUT ──┤ GPIO26        │
                   └───────────────┘
```

| # | From | To | Note |
|---|---|---|---|
| 1 | KY-013 **S** | ESP32 **GPIO34** | analog input; ADC1 only (ADC2 dies when Wi-Fi is on) |
| 2 | KY-013 **middle (+)** | ESP32 **3V3** | |
| 3 | KY-013 **−** | breadboard GND rail | rail ties to ESP32 **GND** |
| 4 | KY-018 **AO** | ESP32 **GPIO32** | lid light, ADC1; module powered at 3.3 V (#5) keeps AO in range |
| 5 | KY-018 **middle (+)** | ESP32 **3V3** | not 5 V — protects the ADC pin |
| 6 | KY-018 **−** | breadboard GND rail | |
| 7 | KY-032 **+** | ESP32 **3V3** | the module also accepts 5 V, but 3.3 V keeps OUT at logic-safe levels |
| 8 | KY-032 **GND** | breadboard GND rail | leave the **EN jumper** on the module |
| 9 | KY-032 **OUT** | ESP32 **GPIO26** | digital input; OUT is LOW when a parcel is in front (config: `SLOT_ACTIVE_LOW`) |

How lid and slot detection work: the KY-018 (photoresistor) measures light — at boot (box locked, lid closed) the firmware records the **closed baseline** ([`calibrateLid()`](../firmware/sensor_node/sensor_node.ino)); opening the lid changes the light by more than `LID_ADC_DELTA` → `lid open`. The KY-032's comparator output is read directly: a parcel at 5–10 cm pulls OUT low → `slot present`. Both publish on `parcelbox/node/lid` and `parcelbox/node/slot` **instantly on change** (plus every 2 s).

- Flash it: copy `config.example.h` → `config.h`, fill `WIFI_SSID`, `WIFI_PASS` (hotspot) and `LAPTOP_IP` (laptop's IP on the hotspot). `LID_ADC_DELTA` (default 600) may need tuning for your room; `SLOT_ACTIVE_LOW 1` matches the usual KY-032.
- **Verify:** boot prints `Calibrating KY-018: keep the box closed...` — keep the box closed. Serial Monitor 115200 then shows every 2 s `temp … lid closed  slot 0`. Pinch the KY-013 → temp goes **up** (down? set `KY013_FLIP 1`, reflash). Open the lid → `lid: open` prints at once. Hold your hand 5–10 cm in front of the KY-032 → `slot: parcel at slot` prints; move away → `slot: empty` (flipped? set `SLOT_ACTIVE_LOW 0`, reflash; wrong range → turn the KY-032 potentiometer).

## 2. Raspberry Pi — Gateway

Parts: HC-SR04 (fill level), MPU6050 (tilt), servo (the lock), camera. 12 wires. Physical pin numbers — pin 1 is the corner pin next to the SD-card slot.

Where they land on the header (● = used):

```
        (corner by SD card)
 pin 1  ● 3V3          5V ●  pin 2     ← HC-SR04 VCC (+ servo + for a small SG90)
 pin 3  ● SDA (GPIO2)  5V ○  pin 4     ← MPU6050 SDA
 pin 5  ● SCL (GPIO3) GND ●  pin 6     ← SCL / MPU6050 GND / HC-SR04 GND / servo −
 pin 7  ● GPIO4      GPIO14 ○ pin 8    ← HC-SR04 Echo (through the divider)
 pin 9  ● GND        GPIO15 ○ pin 10
 pin 11 ● GPIO17     GPIO18 ●  pin 12  ← HC-SR04 Trig / Servo signal
```

| # | From | To | Note |
|---|---|---|---|
| 10 | MPU6050 **VCC** | Pi **pin 1** (3.3 V) | never 5 V |
| 11 | MPU6050 **GND** | Pi **pin 6** | |
| 12 | MPU6050 **SDA** | Pi **pin 3** (GPIO2) | I2C data |
| 13 | MPU6050 **SCL** | Pi **pin 5** (GPIO3) | I2C clock; **AD0 stays unconnected** → address 68 |
| 14 | HC-SR04 **VCC** | Pi **pin 2** (5 V) | the only 5 V wire on the Pi |
| 15 | HC-SR04 **Trig** | Pi **pin 11** (GPIO17) | |
| 16 | HC-SR04 **Echo** → **1 kΩ** | Pi **pin 7** (GPIO4) | the divider: Echo—1 kΩ—GPIO4 |
| 17 | Pi **pin 7** (GPIO4) → **2 kΩ** | Pi **pin 9** (GND) | …and GPIO4—2 kΩ—GND. The divider is **mandatory**: Echo idles at 5 V |
| 18 | HC-SR04 **GND** | Pi **pin 9** (GND) | |
| 19 | servo **signal** (orange/yellow) | Pi **pin 12** (GPIO18) | config: `SERVO_PIN` |
| 20 | servo **+** (red) | **external 5 V supply** | Pi pin 2 works for a small SG90; a stall there can reset the Pi |
| 21 | servo **−** (brown/black) | Pi **pin 9** (GND) | **shared** with the servo supply's GND |
| — | camera | CSI ribbon (Pi camera) or USB | points at the slot from 20–30 cm |

The MPU6050 connects with 4 female–female jumpers **directly to the header** (a breadboard is optional, only as a pass-through). Before the box build it lives loose on the desk; in the box it is **glued flat** to an inside wall or the floor so it tilts with the box, and its wires run out to the Pi. The HC-SR04 also moves into the box (pointing down at the floor) at box-build time.

**The servo is wired here and driven directly by the lock state machine** — no MQTT hop for the actuator. Set its geometry before starting: `export SERVO_PIN=18`, `export LOCK_ANGLE=<°>`, `export UNLOCK_ANGLE=<°>` (defaults 90/0; calibrate with `python gateway/servo_check.py sweep`).

**The lid and slot are not wired to the Pi** — the KY-018 and KY-032 on the ESP32 report them on `parcelbox/node/lid` and `parcelbox/node/slot`, and the gateway forwards them as `parcelbox/gw/lid` and `parcelbox/gw/slot`. The **fill sensor is wired here**: the gateway reads the HC-SR04 and publishes `parcelbox/node/fill` itself. Set the floor distance with `export BOX_DEPTH_CM=<cm>` (default 30).

- One-time: `sudo raspi-config nonint do_i2c 0`, reboot, then `sudo apt install -y i2c-tools python3-gpiozero python3-opencv python3-picamera2`.
- **Verify:** `i2cdetect -y 1` shows `68` (69? tie MPU6050 AD0 to GND). `rpicam-hello --list-cameras` (or `ls /dev/video*`). Then from the repo with the venv active:
  - `python gateway/hcsr04_check.py` → stable floor distance; hand at 10 cm → ≈ `10.0 cm`
  - `python gateway/servo_check.py sweep` → the arm walks 0 → 90 → 180, 2 s per stop (brief buzz at the ends is the mechanical stop)
  - `export CAMERA=picamera2 && python gateway/gateway.py --check` → tilt the bundle, `tilt` climbs past 15°; `check.jpg` shows the slot readably

## 3. How the Pi and ESP32 "connect": they don't — by wire

Both join the same **phone hotspot (2.4 GHz; iPhone: Maximize Compatibility)**, together with the laptop:

```
phone hotspot ── laptop (broker, LAPTOP_IP) ── Raspberry Pi ── ESP32
```

1. `ipconfig` (Windows) / `hostname -I` (Linux) on the laptop → that's `LAPTOP_IP`
2. Laptop: `cd server && cp .env.example .env && docker compose up -d`; allow port 1883 in the firewall
3. ESP32: `LAPTOP_IP` in `config.h` (already done in section 1)
4. Pi: `export MQTT_HOST=<LAPTOP_IP>` then `python gateway/gateway.py` (keep it still 2 s for MPU calibration)

**Verify both boards talk:** `docker compose -f server/docker-compose.yml exec mosquitto mosquitto_sub -v -t 'parcelbox/#' -T parcelbox/gw/snapshot` → ESP32 lines (`parcelbox/node/env`, `node/lid`, `node/slot`) and Pi lines (`parcelbox/node/fill`, `node/lock`, `parcelbox/gw/...`) interleave. `mqtt failed` on either board = wrong `LAPTOP_IP`, devices on different networks, or the firewall.

## 4. When the box is built (section 7)

- servo glued inside, under the lid edge, with a tab on the lid it catches at `LOCK_ANGLE`
- KY-018: inside the box near the lid seam, so opening the lid lets light in and closing leaves it dark
- KY-032: outside "drop zone", pointing at the courier's hands
- camera: 20–30 cm from the slot, good light (OCR fails in the dark)
- HC-SR04: inside top wall, pointing **down** at the floor → measure that distance → `export BOX_DEPTH_CM=<cm>` on the Pi
- KY-013: inside the box. MPU6050: glued flat inside. ESP32: inside the box. Pi: next to the box with its wires in
- Power: ESP32 on USB, Pi on its own PSU, laptop on mains

## 5. If something doesn't work

| Symptom | Check |
|---|---|
| ESP32 stuck at `wifi...` | hotspot must be 2.4 GHz; SSID/password in `config.h` |
| either board: `mqtt failed` | wrong `LAPTOP_IP`, different network, firewall on 1883 |
| `i2cdetect` shows nothing | I2C not enabled or SDA/SCL swapped; after a fix, reboot |
| `i2cdetect` shows `68` but tilt never moves | VCC/GND loose — `imu read failed` in the gateway log means the same |
| fill gauge stuck at 0 | HC-SR04 divider missing or swapped (Echo must arrive ≤ 3.3 V), `BOX_DEPTH_CM` not set, or the sensor is pointing at a wall closer than the floor |
| `lid: open` all the time | a lamp shines into the box, or `LID_ADC_DELTA` too low — raise it in `config.h` |
| `lid` never goes `open` | the KY-018 sees the same light either way — point it at the lid seam, add light, or set `LID_ADC_BASELINE` to your closed-box ADC count |
| `slot` backwards | set `SLOT_ACTIVE_LOW 0` in `config.h` and reflash |
| `slot` never sees the parcel | turn the KY-032 potentiometer (target 5–10 cm); check OUT really is on GPIO26 and + is on 3V3 |
| servo doesn't move | test it alone with `python gateway/servo_check.py sweep`; check signal on GPIO18 and the shared GND |
| servo backwards or off-position | change `LOCK_ANGLE`/`UNLOCK_ANGLE` on the Pi |
| Pi reboots when the servo moves | power the servo from a separate 5 V supply with a shared GND — pin 2 only for a small SG90 |
| dashboard empty | is anything publishing? run the `mosquitto_sub` command above; `docker compose logs telegraf` |
