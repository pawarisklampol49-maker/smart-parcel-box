# Wiring guide: every wire, board by board

Follow the sections in order. Each wire gets a number, so you can tick them off as you go.
The pin tables and the reasoning are in [MANUAL-STEPS.md](MANUAL-STEPS.md) sections 5–7; this file is the drawing-only companion.

## 0. The big picture

```
        ┌─────────────── THE BOX ────────────────┐
        │ KY-013  KY-018 (lid light)  KY-033     │   KY-013, KY-018, KY-032 and
        │                (parcel inside, floor)  │   KY-033 are wired to the ESP32.
        │  [ ESP32 ]──USB power                  │
        │ HC-SR04 at the top, facing down (fill) │
        │ KY-032 low on the front wall (slot)    │
        └─────┬──────────────────────────────────┘
              │ wires run out of the box (HC-SR04, MPU tilt, camera, servo)
        ┌─────┴─────────── next to the box ──────┐      HC-SR04, MPU6050, camera,
        │ [ Raspberry Pi ] ── servo lock         │   servo are wired to the Pi.
        │   camera looks down at the drop zone   │
        └─────┬──────────────────────────────────┘
              │ Wi-Fi (phone hotspot, 2.4 GHz)  ← NO wire between Pi and ESP32!
              │ (lid, slot and parcel inside travel over MQTT: node/lid, node/slot, node/inside)
        ┌─────┴──────────────────────────────────┐
        │ [ Laptop ]  Mosquitto broker (docker)  │   Every message goes through
        │             InfluxDB + Grafana         │   the broker on the laptop.
        │             vision service (OCR)       │
        └────────────────────────────────────────┘
```

Rules that prevent burned boards:

1. **Pi GPIO pins are 3.3 V only.** A 5 V signal on a Pi GPIO kills the Pi — the HC-SR04's Echo **needs the 1 kΩ/2 kΩ divider**.
2. **ESP32 3V3 pin = 3.3 V** for the KY-013, KY-018, KY-032 and KY-033. 3.3 V keeps the KY-018's output inside the ADC's range. Nothing uses the ESP32's 5 V pin. **The servo takes 5 V from an external supply** (section 2), and its ground joins the Pi's.
3. Wire colours (suggestion): red = +, black = GND, yellow/blue/green = signals.
4. Wire everything with power **unplugged**, then plug in.

## 1. ESP32 Sensor Node (breadboard)

Parts: KY-013 (temperature), KY-018 (lid light), KY-032 (slot IR), KY-033 (parcel inside). 12 wires. The board runs on USB power and has no actuator.

```
                    ESP32 DevKit
                   ┌───────────────┐
        KY-013 S ──┤ GPIO34        │
   KY-013 mid(+) ──┤ 3V3           │
      KY-013 (−) ──┤ GND       GND ├── GND rail → KY-013 −, KY-018 −, KY-032 GND, KY-033 GND
       KY-018 AO ──┤ GPIO32        │
      KY-032 OUT ──┤ GPIO26        │
      KY-033 OUT ──┤ GPIO7         │
                   └───────────────┘
```

| # | From | To | Note |
|---|---|---|---|
| 1 | KY-013 **S** | ESP32 **GPIO34** | analog input on ADC1, which keeps working while Wi-Fi is on |
| 2 | KY-013 **middle (+)** | ESP32 **3V3** | |
| 3 | KY-013 **−** | breadboard GND rail | rail ties to ESP32 **GND** |
| 4 | KY-018 **AO** | ESP32 **GPIO32** | lid light, ADC1. The module powered at 3.3 V (#5) keeps AO in range |
| 5 | KY-018 **middle (+)** | ESP32 **3V3** | not 5 V, to protect the ADC pin |
| 6 | KY-018 **−** | breadboard GND rail | |
| 7 | KY-033 **+** | ESP32 **3V3** | some boards label the pins G, V+ and S |
| 8 | KY-033 **GND** | breadboard GND rail | |
| 9 | KY-033 **OUT** | ESP32 **GPIO7** | digital input. OUT changes level when a parcel lies on the sensor. See the note under this table |
| 10 | KY-032 **+** | ESP32 **3V3** | the module also accepts 5 V, but 3.3 V keeps OUT at logic-safe levels |
| 11 | KY-032 **GND** | breadboard GND rail | leave the **EN jumper** on the module |
| 12 | KY-032 **OUT** | ESP32 **GPIO26** | digital input. OUT is LOW when a parcel is held at the slot (config: `SLOT_ACTIVE_LOW`) |

GPIO6 to GPIO11 on a classic ESP32 are wired to its flash chip, so GPIO7 works for the KY-033 only on an ESP32-S3. On a classic ESP32, move wire #9 to a free pin and change `PIN_INSIDE` in `sensor_node.ino` to match.

How lid, slot and parcel-inside detection work. The KY-018 (photoresistor) measures light. At boot (box locked, lid closed) the firmware records the **closed baseline** ([`calibrateLid()`](../firmware/sensor_node/sensor_node.ino)). When the light changes by more than `LID_ADC_DELTA`, the lid counts as open. The KY-033 lies on the floor of the parcel side, facing up. Its infrared reflects off a parcel within about 1 cm, and OUT changes level. A black surface reflects no infrared, so the KY-033 misses black parcels. The KY-032 watches the drop zone. A parcel 5–10 cm in front of it pulls its OUT low, and the gateway takes the photo when the slot newly reads present. The ESP32 publishes the lid on `parcelbox/node/lid`, the slot on `parcelbox/node/slot` and the parcel on `parcelbox/node/inside`, **at once on change** and every 2 s.

- Flash it: copy `config.example.h` to `config.h`, and fill in `WIFI_SSID`, `WIFI_PASS` (hotspot) and `LAPTOP_IP` (the laptop's IP on the hotspot). In Arduino IDE, select the board **ESP32 Dev Module** (**ESP32S3 Dev Module** for an S3). `LID_ADC_DELTA` (default 600) may need tuning for your room.
- **Verify.** Boot prints a KY-018 calibration line. Keep the box closed then. Serial Monitor at 115200 then prints a line every 2 s with the temperature, the lid, the slot and whether a parcel is inside. Blank on an S3 board? See the last row of section 5.
  - Pinch the KY-013. The temperature goes **up**. If it goes down, set `KY013_FLIP 1` and reflash.
  - Open the lid. The lid change prints at once.
  - Lay a white card on the KY-033's two eyes. The parcel-inside state changes at once, and changes back when you lift the card. No change? Turn the KY-033 potentiometer.
  - Hold your hand 5–10 cm in front of the KY-032. `slot: parcel at slot` prints; move away → `slot: empty` (flipped? set `SLOT_ACTIVE_LOW 0`, reflash; wrong range → turn the KY-032 potentiometer).

## 2. Raspberry Pi — Gateway

Parts: HC-SR04 (fill level), MPU6050 (tilt), servo (the lock), camera. 12 wires plus the camera cable. The table uses physical pin numbers. Pin 1 is the corner pin next to the SD-card slot.

Where they land on the header (● = used):

```
                      (corner by SD card)
       MPU6050 VCC →  pin 1  ● 3V3             5V ●  pin 2   ← HC-SR04 VCC
       MPU6050 SDA →  pin 3  ● SDA (GPIO2)     5V ○  pin 4   ← servo + (small SG90 only)
       MPU6050 SCL →  pin 5  ● SCL (GPIO3)    GND ●  pin 6   ← MPU6050 GND
HC-SR04 Echo, 1 kΩ →  pin 7  ● GPIO4       GPIO14 ○  pin 8
 HC-SR04 GND, 2 kΩ →  pin 9  ● GND         GPIO15 ○  pin 10
      HC-SR04 Trig →  pin 11 ● GPIO17      GPIO18 ●  pin 12  ← servo signal
                      pin 13 ○                GND ●  pin 14  ← servo −, external supply −
```

| # | From | To | Note |
|---|---|---|---|
| 10 | MPU6050 **VCC** | Pi **pin 1** (3.3 V) | never 5 V |
| 11 | MPU6050 **GND** | Pi **pin 6** | |
| 12 | MPU6050 **SDA** | Pi **pin 3** (GPIO2) | I2C data |
| 13 | MPU6050 **SCL** | Pi **pin 5** (GPIO3) | I2C clock; **AD0 stays unconnected** → address 68 |
| 14 | HC-SR04 **VCC** | Pi **pin 2** (5 V) | |
| 15 | HC-SR04 **Trig** | Pi **pin 11** (GPIO17) | |
| 16 | HC-SR04 **Echo** → **1 kΩ** | Pi **pin 7** (GPIO4) | the divider: Echo—1 kΩ—GPIO4 |
| 17 | Pi **pin 7** (GPIO4) → **2 kΩ** | Pi **pin 9** (GND) | …and GPIO4—2 kΩ—GND. The divider is **mandatory**: Echo idles at 5 V |
| 18 | HC-SR04 **GND** | Pi **pin 9** (GND) | |
| 19 | servo **signal** (orange/yellow) | Pi **pin 12** (GPIO18) | the lock. The gateway moves it and publishes `parcelbox/node/lock` |
| 20 | servo **+** (red) | **+ of an external 5 V supply** | a small SG90 may use Pi **pin 4** (5 V) instead. A stall there can reset the Pi |
| 21 | servo **−** (brown/black) and the external supply's **−** | Pi **pin 14** (GND) | one shared ground. Join the two on a breadboard rail, then one wire to pin 14 |
| — | camera | CSI ribbon (Pi camera) or USB | on its post, looking down at the drop zone |

The MPU6050 connects with 4 female–female jumpers **directly to the header** (a breadboard is optional, only as a pass-through). Before the box build it lives loose on the desk; in the box it is **glued flat** to an inside wall or the floor so it tilts with the box, and its wires run out to the Pi. At box-build time the HC-SR04 moves to the top of the left wall, pointing down at the parcels.

**The HC-SR04 measures the fill level.** The gateway turns its distance into a fill percentage and refuses new parcels at 85 % full or more (`FULL_PCT`, event `denied_full`).

**The lid, slot and parcel-inside sensors are not wired to the Pi.** The KY-018, KY-032 and KY-033 on the ESP32 report them on `parcelbox/node/lid`, `parcelbox/node/slot` and `parcelbox/node/inside`, and the gateway forwards the lid and slot as `parcelbox/gw/lid` and `parcelbox/gw/slot`. The **fill sensor is wired here**: the gateway reads the HC-SR04 and publishes `parcelbox/node/fill` itself. Set the floor distance with `export BOX_DEPTH_CM=<cm>` before starting it (default 30).

- One-time: `sudo raspi-config nonint do_i2c 0`, reboot, then `sudo apt install -y i2c-tools python3-gpiozero python3-opencv python3-picamera2`.
- **Verify:** `i2cdetect -y 1` shows `68` (69? tie MPU6050 AD0 to GND). `rpicam-hello --list-cameras` (or `ls /dev/video*`). Then from the repo with the venv active: `export CAMERA=picamera2 && python gateway/gateway.py --check` →
  - tilt the wiring bundle → `tilt` climbs past 15°
  - `check.jpg` saved → open it, the label would be readable at that angle and light
  - to test the HC-SR04 by itself, stop the gateway, run `python gateway/hcsr04_check.py`, and hold your hand about 15 cm in front of the sensor. The distance reads close to 15 cm. `no echo` means the divider or a wire is wrong
  - to test the servo, stop the gateway and run `python gateway/servo_check.py`. The arm swings between lock (90°) and unlock (0°) every 2 s. Backwards for your latch? Swap the angles, as in `python gateway/servo_check.py 18 0 90`

## 3. How the Pi and ESP32 "connect": they don't — by wire

Both join the same **phone hotspot (2.4 GHz; iPhone: Maximize Compatibility)**, together with the laptop:

```
phone hotspot ── laptop (broker, LAPTOP_IP) ── Raspberry Pi ── ESP32
```

1. `ipconfig` (Windows) / `hostname -I` (Linux) on the laptop → that's `LAPTOP_IP`
2. Laptop: `cd server && cp .env.example .env && docker compose up -d`; allow port 1883 in the firewall
3. ESP32: `LAPTOP_IP` in `config.h` (already done in section 1)
4. Pi: `export MQTT_HOST=<LAPTOP_IP>` then `python gateway/gateway.py` (keep it still 2 s for MPU calibration)

**Verify both boards talk:** `docker compose -f server/docker-compose.yml exec mosquitto mosquitto_sub -v -t 'parcelbox/#' -T parcelbox/gw/snapshot` → ESP32 lines (`parcelbox/node/env`, `node/lid`, `node/slot`, `node/inside`) and Pi lines (`parcelbox/node/fill`, `node/lock`, `parcelbox/gw/...`) interleave. `mqtt failed` on either board = wrong `LAPTOP_IP`, devices on different networks, or the firewall.

## 4. When the box is built (section 7)

- servo glued inside, under the lid edge, with a tab on the lid it catches at 90° (lock). Its wires run to the Pi
- KY-018: inside the box near the lid seam, so opening the lid lets light in and closing leaves it dark
- KY-033: flat on the floor of the parcel side, its two eyes facing up, where a parcel lands. Tape over any small LED on its board, never over the two eyes at its tip
- camera: on a post outside the front wall, looking down at the drop zone, good light (OCR fails in the dark)
- KY-032: low on the outside of the front wall, pointing at the drop zone. A parcel 5–10 cm in front of it triggers the photo. Its wires run to the ESP32
- HC-SR04: at the top of the left wall, sticking out over the parcels, pointing **down** → measure that distance → `export BOX_DEPTH_CM=<cm>` on the Pi
- KY-013: inside the box. MPU6050: glued flat inside. ESP32: inside the box. Pi: next to the box with its wires in
- Power: ESP32 on USB, Pi on its own PSU, servo on an external 5 V supply, laptop on mains

## 5. If something doesn't work

| Symptom | Check |
|---|---|
| ESP32 stuck at `wifi...` | hotspot must be 2.4 GHz; SSID/password in `config.h` |
| either board: `mqtt failed` | wrong `LAPTOP_IP`, different network, firewall on 1883 |
| `i2cdetect` shows nothing | I2C not enabled or SDA/SCL swapped; after a fix, reboot |
| `i2cdetect` shows `68` but tilt never moves | VCC/GND loose — `imu read failed` in the gateway log means the same |
| `lid: open` all the time | a lamp shines into the box, or `LID_ADC_DELTA` too low — raise it in `config.h` |
| `lid` never goes `open` | the KY-018 sees the same light either way — point it at the lid seam, add light, or set `LID_ADC_BASELINE` to your closed-box ADC count |
| Parcel inside never says Yes | the parcel must lie on the KY-033 (it sees about 1 cm) and must not be black; check OUT is on GPIO7 and + is on 3V3; turn the KY-033 potentiometer |
| Fill gauge stuck at 0 | HC-SR04 divider missing or swapped (Echo must arrive ≤ 3.3 V), or `BOX_DEPTH_CM` not set on the Pi. Run `python gateway/hcsr04_check.py`. `no echo` means a wire or the divider is wrong |
| no photo when a parcel is on the drop zone, or `slot` never sees it | watch `slot` in the ESP32 Serial Monitor. The photo fires only when something newly appears, so lift the parcel off and put it back. Turn the KY-032 potentiometer (target 5–10 cm); check OUT is on GPIO26 and + is on 3V3; `slot` backwards? set `SLOT_ACTIVE_LOW 0` in `config.h` |
| servo backwards | swap the angles, as in `python gateway/servo_check.py 18 0 90` |
| Pi resets on servo move | power the servo from an external 5 V supply, not pin 4; join its − to a Pi GND |
| dashboard empty | is anything publishing? run the `mosquitto_sub` command above; `docker compose logs telegraf` |
| Serial Monitor is blank on an S3 board | use the USB port labelled COM or UART, or set Tools → USB CDC On Boot → Enabled and upload again |
