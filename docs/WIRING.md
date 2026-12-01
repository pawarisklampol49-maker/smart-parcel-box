# Wiring guide: every wire, board by board

Follow the sections in order. Each wire gets a number, so you can tick them off as you go.
The pin tables and the reasoning are in [MANUAL-STEPS.md](MANUAL-STEPS.md) sections 5–7; this file is the drawing-only companion.

## 0. The big picture

```
        ┌─────────────── THE BOX ────────────────┐
        │ KY-013  KY-018 (lid light)  KY-033     │   KY-013, KY-018 and KY-033
        │    │        │      (parcel inside)     │   are wired to the ESP32-S3.
        │  [ ESP32-S3 ]──USB power               │
        └─────┬──────────────────────────────────┘
              │ (HC-SR04 outside, MPU tilt, camera, servo)
        ┌─────┴─────────── electronics corner ───┐      HC-SR04, MPU6050, camera,
        │ [ Raspberry Pi ] ── servo lock         │   servo are wired to the Pi.
        │   camera inside, looks at the parcel   │
        │   HC-SR04 outside on the front wall    │
        └─────┬──────────────────────────────────┘
              │ Wi-Fi (phone hotspot, 2.4 GHz)  ← NO wire between Pi and ESP32!
              │ (lid and parcel inside travel over MQTT: node/lid, node/tracking)
        ┌─────┴──────────────────────────────────┐
        │ [ Laptop ]  Mosquitto broker (docker)  │   Every message goes through
        │             InfluxDB + Grafana         │   the broker on the laptop.
        │             vision service (OCR)       │
        └────────────────────────────────────────┘
```

Rules that prevent burned boards:

1. **Pi GPIO pins are 3.3 V only.** A 5 V signal on a Pi GPIO kills the Pi — the HC-SR04's Echo **needs the 1 kΩ/2 kΩ divider**.
2. **ESP32-S3 3V3 pin = 3.3 V** for the KY-013, KY-018 and KY-033. 3.3 V keeps the KY-018's output inside the ADC's range. Nothing uses the ESP32-S3's 5 V pin. **The servo takes 5 V from an external supply** (section 2), and its ground joins the Pi's.
3. Wire colours (suggestion): red = +, black = GND, yellow/blue/green = signals.
4. Wire everything with power **unplugged**, then plug in.

## 1. ESP32-S3 Sensor Node (breadboard)

Parts: KY-013 (temperature), KY-018 (lid light), KY-033 (parcel inside). 9 wires. The board runs on USB power and has no actuator.
The board must be an ESP32-S3. On a classic ESP32, GPIO6 to GPIO11 are wired to the flash chip.

```
                    ESP32-S3 DevKit
                   ┌───────────────┐
        KY-013 S ──┤ GPIO8         │
   KY-013 mid(+) ──┤ 3V3           │
      KY-013 (−) ──┤ GND       GND ├── GND rail → KY-013 −, KY-018 −, KY-033 GND
       KY-018 AO ──┤ GPIO6         │
      KY-033 OUT ──┤ GPIO7         │
                   └───────────────┘
```

| # | From | To | Note |
|---|---|---|---|
| 1 | KY-013 **S** | ESP32-S3 **GPIO8** | analog input on ADC1, which keeps working while Wi-Fi is on |
| 2 | KY-013 **middle (+)** | ESP32-S3 **3V3** | |
| 3 | KY-013 **−** | breadboard GND rail | rail ties to ESP32-S3 **GND** |
| 4 | KY-018 **AO** | ESP32-S3 **GPIO6** | lid light, ADC1; module powered at 3.3 V (#5) keeps AO in range |
| 5 | KY-018 **middle (+)** | ESP32-S3 **3V3** | not 5 V, to protect the ADC pin |
| 6 | KY-018 **−** | breadboard GND rail | |
| 7 | KY-033 **+** | ESP32-S3 **3V3** | some boards label the pins G, V+ and S |
| 8 | KY-033 **GND** | breadboard GND rail | |
| 9 | KY-033 **OUT** | ESP32-S3 **GPIO7** | digital input; OUT changes level when a parcel lies on the sensor |

How lid and parcel-inside detection work. The KY-018 (photoresistor) measures light. At boot (box locked, lid closed) the firmware records the **closed baseline** ([`calibrateLid()`](../firmware/sensor_node/sensor_node.ino)). When the light changes by more than `LID_ADC_DELTA`, the lid counts as open. The KY-033 lies on the floor of the parcel side, facing up. Its infrared reflects off a parcel within about 1 cm, and OUT changes level. A black surface reflects no infrared, so the KY-033 misses black parcels. The ESP32 publishes the lid on `parcelbox/node/lid` and the parcel on `parcelbox/node/tracking` (`{"present": 0|1, "raw": 0|1}`), **at once on change** and every 2 s. The dashboard and the apps also accept the older name `parcelbox/node/inside`.

- Flash the sensor teammate's sketch, which uses these pins. The copy in `firmware/sensor_node/` is older and uses other pins. Put a `config.h` next to the sketch (`firmware/sensor_node/config.example.h` shows the format), and fill in `WIFI_SSID`, `WIFI_PASS` (hotspot) and `LAPTOP_IP` (the laptop's IP on the hotspot). In Arduino IDE, select the board **ESP32S3 Dev Module**. `LID_ADC_DELTA` (default 600) may need tuning for your room.
- **Verify.** Boot prints a KY-018 calibration line. Keep the box closed then. Serial Monitor at 115200 then prints a line every 2 s with the temperature, the lid state and whether a parcel is inside. Blank? See the last row of section 5.
  - Pinch the KY-013. The temperature goes **up**. If it goes down, set `KY013_FLIP 1` and reflash.
  - Open the lid. The lid change prints at once.
  - Lay a white card on the KY-033's two eyes. The parcel-inside state changes at once, and changes back when you lift the card. No change? Turn the KY-033 potentiometer.

## 2. Raspberry Pi — Gateway

Parts: HC-SR04 (someone nearby), MPU6050 (tilt), servo (the lock), camera. 12 wires plus the camera cable. The table uses physical pin numbers. Pin 1 is the corner pin next to the SD-card slot.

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
| — | camera | CSI ribbon (Pi camera) or USB | inside the box, looking down at the KY-033 |

The MPU6050 connects with 4 female–female jumpers **directly to the header** (a breadboard is optional, only as a pass-through). Before the box build it lives loose on the desk; in the box it is **glued flat** to an inside wall or the floor so it tilts with the box, and its wires run out to the Pi. At box-build time the HC-SR04 moves onto the outside of the front wall, facing the person who walks up.

**The HC-SR04 tells that someone is near.** Someone within `SLOT_NEAR_CM` (20 cm) counts as nearby, and as gone again at `SLOT_FAR_CM` (30 cm) or more. With nobody there it reads well over 50 cm. The gateway publishes `parcelbox/gw/slot` (`{"present": 0|1, "distance_cm": number}`). It is status only. It takes no photo and never locks or unlocks the box. The pins are settings too, `SLOT_TRIG_PIN` (17) and `SLOT_ECHO_PIN` (4).

**The camera is inside the box.** When the KY-033 first sees a parcel, the gateway takes one photo at once, while the lid is still open. `CAPTURE_DELAY` (0 s by default) can add a wait.

**The lid and the parcel-inside sensor are not wired to the Pi.** The KY-018 on the ESP32 reports the lid on `parcelbox/node/lid`, and the gateway forwards it as `parcelbox/gw/lid`. The KY-033 on the ESP32 reports whether a parcel is inside on `parcelbox/node/tracking`.

- One-time: `sudo raspi-config nonint do_i2c 0`, reboot, then `sudo apt install -y i2c-tools python3-gpiozero python3-opencv python3-picamera2`.
- **Verify:** `i2cdetect -y 1` shows `68` (69? tie MPU6050 AD0 to GND). `rpicam-hello --list-cameras` (or `ls /dev/video*`). Then from the repo with the venv active: `export CAMERA=picamera2 && python gateway/gateway.py --check` →
  - tilt the wiring bundle → `tilt` climbs past 15°
  - `check.jpg` saved → open it, the label would be readable at that angle and light
  - to test the HC-SR04 by itself, stop the gateway, run `python gateway/hcsr04_check.py`, and hold your hand about 15 cm in front of the sensor. The distance reads close to 15 cm. `no echo` means the divider or a wire is wrong
  - to tune **Someone nearby**, run `python gateway/hcsr04_check.py` and read the distance with nobody in front of the box, then with someone standing at it. Set `SLOT_NEAR_CM` and `SLOT_FAR_CM` between the two readings (defaults 20 and 30), as in `export SLOT_NEAR_CM=20 SLOT_FAR_CM=30` before you start the gateway
  - to test the servo, stop the gateway and run `python gateway/servo_check.py`. The arm swings between lock (0°) and unlock (90°) every 2 s. Backwards for your latch? Swap the angles, as in `python gateway/servo_check.py 18 90 0`

## 3. How the Pi and ESP32 "connect": they don't — by wire

Both join the same **phone hotspot (2.4 GHz; iPhone: Maximize Compatibility)**, together with the laptop:

```
phone hotspot ── laptop (broker, LAPTOP_IP) ── Raspberry Pi ── ESP32
```

1. `ipconfig` (Windows) / `hostname -I` (Linux) on the laptop → that's `LAPTOP_IP`
2. Laptop: `cd server && cp .env.example .env && docker compose up -d`; allow port 1883 in the firewall
3. ESP32: `LAPTOP_IP` in `config.h` (already done in section 1)
4. Pi: `export MQTT_HOST=<LAPTOP_IP>` then `python gateway/gateway.py` (keep it still 2 s for MPU calibration)

**Verify both boards talk:** `docker compose -f server/docker-compose.yml exec mosquitto mosquitto_sub -v -t 'parcelbox/#' -T parcelbox/gw/snapshot -T parcelbox/gw/parcel` → ESP32 lines (`parcelbox/node/env`, `node/lid`, `node/tracking`) and Pi lines (`parcelbox/node/lock`, `parcelbox/gw/...`) interleave. `mqtt failed` on either board = wrong `LAPTOP_IP`, devices on different networks, or the firewall.

## 4. When the box is built (section 7)

- servo glued inside, under the lid edge, with a tab on the lid it catches at 0° (lock). Its wires run to the Pi
- KY-018: inside the box near the lid seam, so opening the lid lets light in and closing leaves it dark
- KY-033: flat on the floor of the parcel side, its two eyes facing up, where a parcel lands. Tape over any small LED on its board, never over the two eyes at its tip
- camera: inside the box on a cardboard tray at the top of a wall, just under the lid edge, looking down at the floor of the parcel side where the KY-033 lies. Its 20 cm ribbon runs to the Pi. Not on the lid, because the photo is taken while the lid is open. Hold it with masking tape, no glue
- HC-SR04: outside on the front wall, facing the person who walks up. Someone within 20 cm shows as **Someone nearby**. With nobody there it reads well over 30 cm. Tune `SLOT_NEAR_CM` and `SLOT_FAR_CM` on the Pi from `hcsr04_check.py` readings
- KY-013: inside the box. MPU6050: flat inside, under masking tape. ESP32: inside the box. Pi: on its small cardboard box in the electronics corner
- Power: ESP32 on USB, Pi on its own PSU, servo on an external 5 V supply, laptop on mains

## 5. If something doesn't work

| Symptom | Check |
|---|---|
| ESP32 stuck at `wifi...` | hotspot must be 2.4 GHz; SSID/password in `config.h` |
| either board: `mqtt failed` | wrong `LAPTOP_IP`, different network, firewall on 1883 |
| `i2cdetect` shows nothing | I2C not enabled or SDA/SCL swapped; after a fix, reboot |
| `i2cdetect` shows `68` but tilt never moves | VCC/GND loose — `imu read failed` in the gateway log means the same |
| Someone nearby never says Yes | someone at the box must read closer than `SLOT_NEAR_CM` (20 cm), and nobody farther than `SLOT_FAR_CM` (30 cm). Run `python gateway/hcsr04_check.py` and set the two values between your readings. `no echo` means the HC-SR04 divider is missing or swapped (Echo must arrive ≤ 3.3 V) |
| no photo when a parcel goes in | the photo waits for the KY-033, so Parcel inside must turn Yes. Take the parcel out and put it back |
| `lid: open` all the time | a lamp shines into the box, or `LID_ADC_DELTA` too low — raise it in `config.h` |
| `lid` never goes `open` | the KY-018 sees the same light either way — point it at the lid seam, add light, or set `LID_ADC_BASELINE` to your closed-box ADC count |
| Parcel inside never says Yes | the parcel must lie on the KY-033 (it sees about 1 cm) and must not be black; check OUT is on GPIO7 and + is on 3V3; turn the KY-033 potentiometer |
| servo backwards | swap the angles, as in `python gateway/servo_check.py 18 90 0` |
| Pi resets on servo move | power the servo from an external 5 V supply, not pin 4; join its − to a Pi GND |
| dashboard empty | is anything publishing? run the `mosquitto_sub` command above; `docker compose logs telegraf` |
| Serial Monitor is blank on an S3 board | use the USB port labelled COM or UART, or set Tools → USB CDC On Boot → Enabled and upload again |
