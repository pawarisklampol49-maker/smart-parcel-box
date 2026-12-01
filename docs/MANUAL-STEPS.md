# Manual steps: what the team has to do by hand

Slides **and** video are due in myCourseVille by **9:00 AM, Dec 2, 2026**.

The code is done (GitHub: `pawarisklampol49-maker/smart-parcel-box`). This file covers the work only people can do:
wiring, flashing, building the box, testing, taking photos, recording and the slides.
Slide text is drafted in [`slides-content.md`](slides-content.md).

## 0. Who does what, and when

| Person | Job | Sections |
|---|---|---|
| A | ESP32 Sensor Node: wire, flash, test | 5 |
| B | Raspberry Pi Gateway: wire, set up, test | 6 |
| C | Server laptop, Gemini key, evaluation photos | 1, 2, 3, 4, 9 |
| D | Box build, screenshots, video, slides | 7, 10, 11, 12 |

Sections 2, 3, 4 and 9 run on C's laptop, which is the server.
A can flash the ESP32 from any computer with Arduino IDE, and B works on the Pi itself.
Both boards connect to C's laptop over the hotspot, so `LAPTOP_IP` is always the IP address of **C's laptop**.

| When | Goal |
|---|---|
| Nov 30 evening | Server running (sections 2–4). ESP32 wired and publishing (section 5) |
| Dec 1 morning | Pi wired and publishing (section 6), box built (section 7) |
| Dec 1 afternoon | Full system test (section 8), evaluation photos (section 9) |
| Dec 1 evening | Screenshots, video, slides (sections 10–12) |
| Dec 2 before 9:00 | Upload slides + video to myCourseVille |

## 1. Parts checklist

You have: ESP32, Raspberry Pi, camera, servo motor, Ultrasonic (HC-SR04), MPU6050, KY-013, KY-018, KY-032, KY-033, breadboard.

The servo is the lock. It is the only part that counts as an actuator. A buzzer or an LED does **not** count.
The servo is wired to the Pi. Power it from an external 5 V supply (section 6). A Pi 5 V pin is fine only for a small SG90.

Also get:
- [ ] **Good light near the box.** The KY-018 lid sensor works by light: opening the lid must change how much light reaches it. No magnet is needed.
- [ ] **1 kΩ and 2 kΩ resistors.** They make a voltage divider for the ultrasonic Echo pin, which is wired to the Pi (section 6). Skip them if your ultrasonic module is a 3.3 V type (HC-SR04P or RCWL-1601).
- [ ] Jumper wires (male–female and male–male).
- [ ] A box with a lid (plastic or thick cardboard), plus tape and hot glue.
- [ ] **Power.** A USB cable for the ESP32, the Pi's own power supply, and a phone with a hotspot.
- [ ] Printed or hand-written **test labels** (section 9).
- [ ] **Masking tape and spare cardboard.** They hold the borrowed boards and sensors without glue (section 7).

## 2. Network (do this first)

Campus Wi-Fi usually blocks devices from talking to each other, and **the ESP32 only works on 2.4 GHz**.

1. Turn on a **phone hotspot**. On an iPhone, enable **Maximize Compatibility** (forces 2.4 GHz).
   Use the same phone every time. Flashing builds the hotspot name and password into the ESP32.
2. Connect **C's laptop**, the **Raspberry Pi** and the **ESP32** to that hotspot.
3. On C's laptop, find its IP address and send it to A and B. All the steps below call it `LAPTOP_IP`.
   - Linux: `ip route get 1.1.1.1` (the address after `src`)
   - Windows: `ipconfig` (the IPv4 address under **Wireless LAN adapter Wi-Fi**)
   - Mac: `ipconfig getifaddr en0`
4. If the laptop runs a firewall, allow ports 1883 (MQTT), 3000 (Grafana) and 9001 (phone app).
   For example, on Linux: `sudo ufw allow 1883/tcp && sudo ufw allow 3000/tcp && sudo ufw allow 9001/tcp`. On Windows, click **Allow** when Docker asks.

## 3. Server laptop: MQTT + InfluxDB + Grafana

You need Docker (Docker Desktop on Windows/Mac), git and [uv](https://docs.astral.sh/uv/getting-started/installation/).

```sh
git clone https://github.com/pawarisklampol49-maker/smart-parcel-box.git
cd smart-parcel-box/server
cp .env.example .env          # Windows: copy .env.example .env
docker compose up -d
```

Check it works with fake data:

```sh
cd ..
uv run --with paho-mqtt python tools/simulate.py      # leave it running, Ctrl+C to stop
```

- Open **http://localhost:3000**, log in as `admin` / `admin`, and skip the password change. The **Smart Parcel Box** dashboard should fill with data within about 10 seconds.
- Open **http://localhost:8086** and log in as `admin` / `parcelbox123`. That's the InfluxDB UI, which you'll need for a screenshot.
- To watch all MQTT messages live:
  `docker compose -f server/docker-compose.yml exec mosquitto mosquitto_sub -v -t 'parcelbox/#' -T parcelbox/gw/snapshot`

**Stop the simulator before the real demo.** Otherwise fake and real data mix.

To wipe all stored data and start clean, stop the simulator first. Then run:

```sh
docker compose -f server/docker-compose.yml down -v
docker compose -f server/docker-compose.yml up -d
```

### Phone app

The broker also serves a small web app for the owner's phone. Connect the phone to the hotspot and open `http://LAPTOP_IP:9001`. To use it like an app, choose **Add to Home Screen** (the Chrome menu on Android, the Share button in Safari on iPhone).

It shows the lock, lid, fill level, **Parcel inside** (Yes or No), temperature and theft alarm, and the latest events. When a label has readable text but no name from the allow list (`OWNER_KEYWORDS`, section 4), the box stays locked and the app shows the photo with **Open box** and **Keep locked**. You have 60 seconds. **Open box** unlocks the box. **Keep locked**, or no answer, keeps it locked. To change the 60 seconds, set `APPROVAL_TIMEOUT` on the Pi before you start the gateway.

### Android app (APK)

The Android app does the same job with real notifications, so it alerts you even when the phone is in your pocket. It also adds face unlock (section 4).

1. On the phone, open the [latest release](https://github.com/pawarisklampol49-maker/smart-parcel-box/releases/latest) and download the `.apk` file under **Assets**. To build it yourself instead, run this on C's laptop. It needs the Android SDK in `~/Android/Sdk` and Java. The first build downloads the MQTT library.

   ```sh
   bash android/build.sh          # makes android/build/parcelbox.apk
   ```

2. Open the APK on the phone. If you built it, copy `android/build/parcelbox.apk` to the phone first (USB cable, or send it to yourself in a chat app). Allow **Install unknown apps** when Android asks.
3. Open **Parcel Box**. In the **Connection** card, type `LAPTOP_IP`, tap **Start listening**, and allow notifications. The chip at the top turns **Live**, and a quiet "listening" notification stays while it runs. **Stop** ends it.
4. The state card at the top reads **Locked**, **Unlocked**, **Theft alarm**, **Not connected**, **Connecting** or **Waiting**. The **Status** tiles show **Lid** and **Parcel inside**, a full-width **Fill** meter, then **Temperature** and **Theft alarm**. At 85 % full or more the Fill label reads **Fill · box is full**. **Recent activity** lists the latest events.
5. When a label names someone who is not on the allow list, the phone shows the photo with **Allow** and **Deny**, and the app shows a **Delivery waiting** card with a countdown. **Open my box** takes a selfie for face unlock.

If alerts stop when the screen is off, set the app's battery use to **Unrestricted** in Android settings.

## 4. Gemini key + vision service (on C's laptop)

1. Go to **https://aistudio.google.com/apikey** and create an API key. Never put the key in git.
2. Install the vision service. It needs **Python 3.12** (PyTorch has no wheels for the newest Python yet). With `uv`:

   ```sh
   cd smart-parcel-box/vision
   uv venv -p 3.12 .venv
   source .venv/bin/activate          # fish shell: source .venv/bin/activate.fish
                                      # Windows: .venv\Scripts\activate
   uv pip install torch torchvision --index-url https://download.pytorch.org/whl/cpu
   uv pip install -r requirements.txt
   pytest -q                          # 6 passed
   ```

3. Run it. `OWNER_KEYWORDS` is the allow list. Each name in it opens the box by itself. Use English and Thai spellings, separated by commas. A label with any other name goes to the phone app (section 3) for you to approve. Then start the service:

   ```sh
   export GEMINI_API_KEY=your-key
   export OWNER_KEYWORDS="SOMCHAI,สมชาย"
   python vision_service.py
   ```

   On Windows, use `set GEMINI_API_KEY=...` instead of `export`.

   The first start downloads the OCR models (~100 MB). Wait for `connected, waiting for snapshots`.

   If you see `gemini failed: 404`, the model name changed. Copy the current "Flash" model name from AI Studio and run `export GEMINI_MODEL=<that name>`.

### Face unlock (owner)

The owner can open the box with a selfie from the Android app. The laptop checks it with OpenCV's pretrained face models: YuNet finds the face, and SFace compares it with the owner's photos. Only the owner's own photos are stored, in `vision/owner_faces/`, which git ignores. The selfies being checked are never saved.

1. Enroll once. In the vision venv, run:

   ```sh
   python vision/face_service.py --enroll 5
   ```

   The first start downloads the two models (about 38 MB). Tap **Open my box** in the Android app 5 times, facing the camera in normal light. The terminal prints `enrolled, 4 left` and so on. The box does not open while you enroll.
2. After the fifth photo it starts checking faces by itself. Next time, start it without `--enroll`: `python vision/face_service.py`. Keep it running in its own terminal next to `vision_service.py`.
3. A score of 0.363 or more counts as a match. To make it stricter, set `OWNER_FACE_THRESHOLD`, for example `export OWNER_FACE_THRESHOLD=0.45`.

## 5. ESP32 Sensor Node (temperature, lid light, slot sensor, parcel-inside sensor)

### Wiring

| Part | Part pin | ESP32 pin |
|---|---|---|
| KY-013 temperature | S | GPIO34 |
| KY-013 | middle pin (+) | 3V3 |
| KY-013 | − | GND |
| KY-018 light (lid) | S (AO) | GPIO32 |
| KY-018 | middle pin (+) | 3V3 |
| KY-018 | − | GND |
| KY-033 IR (parcel inside) | + | 3V3 |
| KY-033 | GND | GND |
| KY-033 | OUT | GPIO7 |
| KY-032 IR (slot) | + | 3V3 |
| KY-032 | GND | GND |
| KY-032 | OUT | GPIO26 |

GPIO34 and GPIO32 are ADC1 pins, so the two analog sensors keep working while Wi-Fi is on.
GPIO6 to GPIO11 on a classic ESP32 are wired to its flash chip, so GPIO7 works for the KY-033 only on an ESP32-S3. On a classic ESP32, move the KY-033 OUT wire to a free pin and change `PIN_INSIDE` in `sensor_node.ino` to match.
Some KY-033 boards label their pins G, V+ and S. They are GND, + and OUT.
The ESP32 has only these four sensors and runs on USB power. The servo is on the Pi (section 6).

### Flash

1. Install **Arduino IDE 2**.
2. Add the ESP32 boards. Under **File → Preferences → Additional boards manager URLs**, add
   `https://espressif.github.io/arduino-esp32/package_esp32_index.json`, then in **Boards Manager** install **esp32 by Espressif**.
3. In **Library Manager**, install **PubSubClient** (by Nick O'Leary).
4. In `firmware/sensor_node/`, copy `config.example.h` to **`config.h`**. Fill in your hotspot name, password and `LAPTOP_IP` (C's laptop, not the computer you flash from).
   For the KY-018, `LID_ADC_BASELINE 0` measures the closed-box light level at boot (keep the box closed then, like the MPU6050 keep-still step), and `LID_ADC_DELTA` (600 by default) is how much the light must change before the lid counts as open. Raise it if a bright room causes false `lid: open`.
   For the KY-032, `SLOT_ACTIVE_LOW 1` matches the usual module, whose OUT is LOW with a parcel in front. `INSIDE_ACTIVE_LOW` does the same for the KY-033.
5. Open `firmware/sensor_node/sensor_node.ino`, select board **ESP32 Dev Module** (**ESP32S3 Dev Module** for an S3), choose the port, then click **Upload**.
   If the upload hangs at `Connecting...`, hold the **BOOT** button on the ESP32 until it starts.
6. Open **Serial Monitor** at **115200**. Boot prints the KY-018 calibration line, then reports Wi-Fi and MQTT connected. After that it prints a line every 2 s like `temp 29.8 C  lid closed  slot 0  inside 0`.
   If Serial Monitor stays blank on an S3 board, plug the USB cable into the port labelled **COM** or **UART**, or set **Tools → USB CDC On Boot → Enabled** and upload again.

### Test

- **Temperature.** Pinch the KY-013 between your fingers. The temperature must go **up**.
  If it goes down, set `KY013_FLIP 1` in `config.h` and upload again.
- **Lid light.** Open the lid or cover the KY-018 with your hand. Serial Monitor prints `lid: open`, and `lid: closed` a moment after closing. If a bright lamp keeps it `lid: open`, raise `LID_ADC_DELTA` in `config.h`.
- **Parcel-inside sensor.** Lay a white card flat on the KY-033's two sensor eyes. Serial Monitor reports a parcel inside, and no parcel when you lift the card. The KY-033 sees only about 1 cm, and black surfaces do not reflect its infrared, so test with something light and close. If it never changes, turn the small potentiometer on the KY-033. Flipped? Set `INSIDE_ACTIVE_LOW 0` in `config.h`.
- **Slot sensor.** Hold your hand 5–10 cm in front of the KY-032. Serial Monitor prints `slot: parcel at slot`, and `slot: empty` when you move away. Flipped? Set `SLOT_ACTIVE_LOW 0` in `config.h`. Wrong range? Turn the KY-032 potentiometer.

## 6. Raspberry Pi Gateway (fill level, tilt, camera, servo lock)

Use Raspberry Pi OS (Bookworm) and connect the Pi to the hotspot.

### Enable I2C (and the camera, if you use a Pi camera)

```sh
sudo raspi-config nonint do_i2c 0
sudo apt update && sudo apt install -y i2c-tools python3-gpiozero python3-opencv python3-picamera2 git
sudo reboot
```

### Wiring

The table uses physical pin numbers. Pin 1 is the corner pin next to the SD card side. Use **3.3 V only**. A 5 V signal on a GPIO pin kills the Pi.

| Part | Part pin | Pi pin |
|---|---|---|
| MPU6050 (I2C) | VCC | pin 1 (3.3 V) |
| MPU6050 | GND | pin 6 (GND) |
| MPU6050 | SDA | pin 3 (GPIO2) |
| MPU6050 | SCL | pin 5 (GPIO3) |
| HC-SR04 (fill) | VCC | pin 2 (5 V) |
| HC-SR04 | Trig | pin 11 (GPIO17) |
| HC-SR04 | Echo | **Echo → 1 kΩ → pin 7 (GPIO4)**, and **pin 7 → 2 kΩ → GND** (the divider turns 5 V into about 3.3 V) |
| HC-SR04 | GND | pin 9 (GND) |
| Servo (lock) | signal (orange or yellow) | pin 12 (GPIO18) |
| Servo | + (red) | + of an external 5 V supply. Only a small SG90 may use pin 4 (5 V) instead |
| Servo | − (brown or black) | pin 14 (GND), together with the external supply's − |
| Camera | ribbon to the CSI port (Pi camera), or USB | |

The HC-SR04 hangs at the top of the left wall and points down at the parcels. The gateway reads it, turns the distance into the fill level with `BOX_DEPTH_CM` (below) and publishes `parcelbox/node/fill`. At 85 % full or more (`FULL_PCT`) the box refuses new parcels, and Events shows `denied_full`.
The servo is the lock, and the gateway moves it itself. It reports the lock state on `parcelbox/node/lock`. A stall on pin 4 can pull the Pi's 5 V down and reset the Pi, so give the servo an external 5 V supply unless it is a small SG90. The servo, its supply and the Pi must share one ground.
The lid, slot and parcel-inside sensors are not wired to the Pi. The KY-018, KY-032 and KY-033 on the ESP32 report them on `parcelbox/node/lid`, `parcelbox/node/slot` and `parcelbox/node/inside`, and the gateway forwards the lid and slot as `parcelbox/gw/lid` and `parcelbox/gw/slot`. A parcel that newly appears at the KY-032 slot sensor makes the gateway take the photo.

To check the MPU6050, run `i2cdetect -y 1`. It must show **68**.

Check the camera:
- Pi camera: `rpicam-hello --list-cameras`
- USB camera: `ls /dev/video*`

### Install and test

```sh
git clone https://github.com/pawarisklampol49-maker/smart-parcel-box.git
cd smart-parcel-box
python3 -m venv --system-site-packages .venv
source .venv/bin/activate
pip install -r gateway/requirements.txt
pytest -q gateway                      # logic tests, no hardware needed
```

Set where the camera is (`picamera2` for a Pi camera, `0` for a USB camera, or a stream URL), then run the sensor check:

```sh
export CAMERA=picamera2
python gateway/gateway.py --check
```

`--check` saves one photo as `check.jpg` (open it and check the label would be readable), then prints the sensors every half second:

- **Lid, slot and parcel inside** are not checked here. The KY-018, KY-032 and KY-033 on the ESP32 own them. Test them there (section 5). They reach the dashboard once both boards run with MQTT.
- **Motion.** Tilt the board and `tilt` should rise above 15°.

To test the HC-SR04 by itself, stop the gateway and run `python gateway/hcsr04_check.py`. It prints the distance every half second. Hold your hand about 15 cm in front of the sensor, and the reading must be close to 15 cm. `no echo` means the Echo divider or a wire is wrong.

To test the servo, stop the gateway and run `python gateway/servo_check.py`. The arm swings between the lock angle (90°) and the unlock angle (0°) every 2 seconds, and the terminal prints `locked (90°)` and `unlocked (0°)`. Ctrl+C stops it. The optional arguments are the pin, the lock angle and the unlock angle. If locked and unlocked come out backwards for your latch, swap the angles, as in `python gateway/servo_check.py 18 0 90`.

Then run it for real (Ctrl+C to stop):

```sh
export MQTT_HOST=LAPTOP_IP        # replace with C's laptop IP, for example 192.168.1.50
export BOX_DEPTH_CM=27            # cm from the HC-SR04 down to the empty box floor; measure after section 7
export SERVO_PIN=18               # the lock servo's signal pin
export LOCK_ANGLE=90              # from your servo_check.py travel test; catches the tab
export UNLOCK_ANGLE=0             # swings clear of the tab
python gateway/gateway.py
```

At start the gateway calibrates the MPU6050 and the ESP32 calibrates the KY-018, so **keep the box still and closed for 2 seconds**.

## 7. Build the box

The ESP32, the Pi and the sensors go back to the teacher, so **don't glue them**.
Glue only your own things: the servo, the cardboard tab, the camera post and the cardboard wall.
No glue doesn't mean everything goes on the floor. Many parts can sit on the floor of the electronics corner.
The parts that must be high or outside sit in a cardboard holder that you glue to the box, or under masking tape. Both leave the part clean.
Don't stick double-sided tape or Velcro on the boards or sensors.

- **Electronics corner.** Glue a cardboard wall about 10 cm tall (half the box depth) across the box, about 8 cm behind the front wall. Both boards, the power banks and the MPU6050 sit on the floor of this front strip, so parcels never land on them. Parcels go in the bigger part behind it.
- **Lock.** Glue the servo inside the front wall, in the middle, just under the lid edge. With the arm at 90° (lock) it should sit under a cardboard tab glued to the lid, so the lid can't lift. At 0° (unlock) it should swing clear. Its wires run to the Pi. Run `python gateway/servo_check.py` on the Pi while you place the tab.
- **Lid sensor.** Glue a small cardboard pocket to the top of the front wall near the lid seam, and tape the KY-018 into it, so opening the lid lets light in and closing leaves it dark. Its wires go to the ESP32. The 10 cm wall doesn't block the boards' own light, so cover the ESP32's red power LED and the Pi's LEDs with masking tape.
- **Pi and camera.** The camera has to be outside to see the label, and its ribbon is only 20 cm. So the Pi can't lie on the floor itself. Set it on a small cardboard box (about 12 cm tall) at the right end of the electronics corner, with a strip of masking tape so it can't slide. Pass the ribbon through a thin slit near the top of the front wall. Glue a short post to the outside of the front wall so the camera sits about 8 cm above the top edge, looking down. Lay the camera face down on a cardboard tray glued to the post, with a hole for the lens, and hold it with a strip of masking tape. Keep tape off the lens. Don't fold the ribbon sharply.
- **Drop zone.** Mark a square on the floor in front of the box with tape. The courier puts the parcel there with the label facing up, about 20 cm below the camera. Light the label well. OCR fails in the dark.
- **Slot sensor.** Tape the KY-032 low on the outside of the front wall (about 6 cm up), pointing at the drop zone. A parcel on the drop zone, 5–10 cm in front of it, triggers the photo. Keep its two LEDs uncovered. Pass its wires through a small hole. They run to the ESP32.
- **Parcel-inside sensor.** Tape the KY-033 flat on the floor of the parcel side, in the middle, with its two sensor eyes facing up. It sees only about 1 cm, so a parcel must lie right on it. Black surfaces do not reflect its infrared. If the KY-033 board has a small LED, cover it with masking tape, because its light reaches the KY-018 like the boards' LEDs do. Keep tape off the two sensor eyes at its tip. Its wires run to the ESP32.
- **ESP32.** Lay its breadboard flat on the floor of the electronics corner, left half. If the breadboard is borrowed too, don't peel off its sticky back. The lid-light, slot-sensor and parcel-inside wires run to it.
- **Fill level.** Cut two holes in a cardboard strip, so the ultrasonic's two round sensors push through and hold. The 10 cm cardboard wall is too low to hang it from, so glue the strip to the top of the left wall, sticking out over the parcels, pointing **down**. Its wires run to the Pi. Measure the distance from the sensor to the floor in cm, and set `BOX_DEPTH_CM` on the Pi (section 6).
- **Temperature.** Tape the KY-013 low on the cardboard wall, on the parcel side. The boards and power banks warm up the electronics corner.
- **MPU6050.** Lay it flat on the floor of the electronics corner and put masking tape over both ends, so it can't slide and moves with the box.
- **Power.** A USB power bank on the corner floor can power the ESP32. The Pi needs a strong supply. Use its own charger through a small hole if you can, because a weak power bank makes it restart. The servo gets its own 5 V supply (section 6).
- **Wires.** Each sensor connects only to its own board. Tape the wires flat to the walls, and wrap each jumper joint in tape so it can't slip off.

## 8. Full system test (this is also the video demo)

Run all four pieces: the server (section 3, **without** the simulator), the vision service (section 4), the ESP32 (section 5) and the gateway (section 6).
Use light-coloured parcels. The KY-033 cannot see black.
If a test leaves the parcel on the drop zone, lift it off before the next one.
Then go through this list:

1. **Right recipient:** put a parcel with the owner name on the drop zone, label facing up. Within about 10 seconds the dashboard shows the OCR text (OCR takes about 5 s per photo on a laptop CPU), the lock goes **UNLOCKED** and Events shows `unlocked`.
2. Open the lid, put the parcel in and close the lid. The box locks itself about 3 seconds after the lid closes, and Events shows `locked`. **Parcel inside** says **Yes**.
3. **Unknown name:** do the same with another name on the label. The box stays locked, and the phone app shows the photo. Tap **Keep locked**, and Events shows `denied_by_owner`.
4. **Owner approves:** try another unknown name and tap **Open box** in the app. The box unlocks, and it locks again about 3 seconds after the lid closes.
5. **No lid opened:** unlock with a right label but don't open the lid. It relocks after 30 s.
6. **Box full:** put enough in that fill reaches 85 % or more, then try a right label again. Events shows `denied_full`, and the Android app's Fill tile reads **Fill · box is full**.
7. **Parcel inside:** after a delivery, **Parcel inside** says **Yes** on the web phone app, the Android app and the Grafana dashboard. Open the box with face unlock (step 9), take the parcel out and close the lid. All three now say **No**.
8. **Theft:** tilt or lift the box. Theft alarm turns red, and Events shows `theft_alarm`.
9. **Owner face unlock:** in the Android app tap **Open my box** and take a selfie. The box unlocks, and Events shows `owner_unlocked`. Someone else's selfie gives `face_denied`.

If a step fails, see **Troubleshooting** at the bottom.

## 9. Evaluation photos (rubric 9.1 and 9.2)

1. Make **at least 40 labels**: 20 with the owner name (some English, some Thai, some printed, some hand-written) and 20 with other names.
   Include hard cases on purpose, such as a blurry label, one far away, one in dim light, one tilted, one crumpled or one half covered. Those become your "unsuccessful cases".
2. Take the photos with the **real box camera**. Run the full system and put each label face up on the drop zone. Stick it on a small box so the KY-032 sees it, and lift it off after each photo.
   Every photo is saved on C's laptop in `vision/captures/`.
3. Copy the photos into `eval/images/` and create `eval/images/labels.csv`:

   ```csv
   file,expected
   20261201-140512.jpg,1
   20261201-140530.jpg,0
   ```

   Use `1` if the label is addressed to the owner, `0` if not.
4. Run (in the vision venv, with `OWNER_KEYWORDS` set):

   ```sh
   python vision/evaluate.py eval/images
   ```

   You get accuracy, precision, recall and fps, plus `eval/out/report.md` with every case. The photos are sorted into `eval/out/success/` and `eval/out/failure/`.
   If Gemini returns `429` (free-tier rate limit), add `--no-ai` for the numbers. Then show a few Gemini captions from live captures instead.

## 10. Screenshots for the slides

| Slide | Screenshot |
|---|---|
| 1 (6 sensors) | Photo of each sensor + the SG90 |
| 2 (I2C) | Photo of the MPU6050 wiring + the `read_accel` function in `gateway/gateway.py` + the `i2cdetect -y 1` output |
| 3 (Sensor Node) | Arduino Serial Monitor showing the temperature, lid, slot and parcel-inside readings |
| 4 (Gateway) | Terminal running `gateway.py --check` or `gateway.py` |
| 5 (actuator) | Photo of the servo latch, locked and unlocked |
| 6 (camera) | A capture from `vision/captures/` |
| 7.1 / 7.2 | Vision service terminal showing OCR text + Gemini caption |
| 7.1 (face) | The face service terminal with a match score, and the Android app showing **Face matched, box unlocked** |
| 8 | The phone app asking about an unknown name, and Dashboard Events showing `approval_requested`, then `unlocked` or `denied_by_owner` |
| 9.1 / 9.2 | The metric table + a few success/failure photos from `eval/out/` |
| 10 (MQTT) | **MQTT Explorer** app (mqtt-explorer.com) connected to `LAPTOP_IP:1883`, showing the `parcelbox/...` topics |
| 11 (server) | `docker compose -f server/docker-compose.yml ps` output |
| 12 (database) | InfluxDB Data Explorer (http://localhost:8086) with a query |
| 13 (dashboard) | The Grafana dashboard with the fill gauge and **Parcel inside** in the live top row, and the Android app's status screen with the **Fill** meter |

## 11. Record the video (~5 min, rubric 15)

| Time | Show |
|---|---|
| 0:00–0:30 | Problem (stolen / lost parcels) and what the box does |
| 0:30–1:30 | Hardware tour: each sensor, which board it's on (Sensor Node vs Gateway), the camera above the drop zone, the KY-032 low on the front wall, the ultrasonic over the parcels, the KY-033 on the floor, the I2C MPU6050, the servo lock on the Pi |
| 1:30–2:45 | Live demo: steps 1, 2, 3, 4, 6, 7, 8 and 9 of section 8, with the dashboard and the phone visible |
| 2:45–3:45 | System: MQTT Explorer topics → InfluxDB → Grafana live + history |
| 3:45–4:30 | Vision: OCR text + Gemini caption, then the evaluation numbers and success/fail cases |
| 4:30–5:00 | Strengths, limitations, wrap-up |

To earn the quality point, record the screen with OBS and the hardware with a phone on a stand. Use a quiet room, add subtitles, and edit in CapCut.

## 12. Slides

Copy the text from [`slides-content.md`](slides-content.md) into the course template, add the screenshots from section 10, put in your group number and names, then **upload slides + video before 9:00 AM Dec 2**.

## Troubleshooting

| Problem | Fix |
|---|---|
| ESP32 stuck at `wifi...` | Hotspot must be 2.4 GHz. Check the SSID and password in `config.h` |
| ESP32 or gateway: `mqtt failed` | Wrong `LAPTOP_IP` (it can change, so check it again on C's laptop), C's laptop is on a different network, or a firewall blocks port 1883 |
| Dashboard is empty | Is anything publishing? Run the `mosquitto_sub` command (section 3). Check `docker compose -f server/docker-compose.yml logs telegraf` |
| Fill gauge stuck at 0 | HC-SR04 divider missing or swapped, or `BOX_DEPTH_CM` not set on the Pi. Stop the gateway and run `python gateway/hcsr04_check.py`. `no echo` means the Echo divider or a wire is wrong |
| No photo when a parcel is put on the drop zone | Watch `slot` in the ESP32 Serial Monitor. The parcel must sit 5–10 cm in front of the KY-032, so turn its potentiometer. Lift the parcel off and put it back, because the photo fires only when something newly appears. If `slot` is backwards, set `SLOT_ACTIVE_LOW 0` in `config.h` and upload again |
| **Parcel inside** never says Yes | The parcel must lie right on the KY-033, which sees about 1 cm, and must not be black. Check OUT is on GPIO7 and + is on 3V3, then turn the KY-033 potentiometer |
| Serial Monitor is blank on an S3 board | Use the USB port labelled **COM** or **UART**, or set **Tools → USB CDC On Boot → Enabled** and upload again |
| `lid: open` never clears | A lamp shines into the box, or `LID_ADC_DELTA` is too low — raise it in `config.h` |
| Lid never shows `lid: open` | KY-018 sees the same light either way — aim it at the lid seam, add light, or set `LID_ADC_BASELINE` to the closed-box ADC count |
| Box locks while the lid is still open | The KY-018 read dark for 3 s, for example under a shadow. Keep the room bright, or raise `LID_CLOSED_SECONDS` (default 3) on the Pi before you start the gateway. It must be longer than the 2 s between the ESP32's lid readings |
| Box never locks after a delivery | The KY-018 still sees light with the lid closed. Cover light leaks and the boards' LEDs inside the box |
| Phone app says `reconnecting` | The phone must be on the hotspot. Open `http://LAPTOP_IP:9001`, allow port 9001 in the firewall (section 2), and check the server is running |
| Phone app never asks | It asks only when OCR read some text but no allowed name. Check the OCR text in the vision terminal |
| Face never matches | Delete `vision/owner_faces/` and enroll again in the light you'll use. Check the score in the face service terminal. A slightly lower `OWNER_FACE_THRESHOLD` (0.33) helps, but lets look-alikes in more easily |
| No alert on the phone | Allow notifications for Parcel Box, keep **Start listening** on, and set its battery use to **Unrestricted** |
| Box never unlocks | Check the vision terminal: is the owner name in the OCR text, and is `OWNER_KEYWORDS` set? |
| OCR text is garbage | Better light, camera closer, bigger/bolder label text |
| `gemini failed: 429` | Free-tier rate limit. Wait a minute. The lock still works without Gemini |
| Pi resets when the servo moves | Power the servo from an external 5 V supply instead of pin 4, and join that supply's − to a Pi GND |
| Gateway prints `imu read failed` | An MPU6050 wire is loose. The box keeps working, but theft detection is off until you fix the wire |
