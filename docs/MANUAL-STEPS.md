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

You have: ESP32-S3, Raspberry Pi, camera, servo motor, Ultrasonic (HC-SR04), MPU6050, KY-013, KY-018, KY-033, breadboard.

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
  `docker compose -f server/docker-compose.yml exec mosquitto mosquitto_sub -v -t 'parcelbox/#' -T parcelbox/gw/snapshot -T parcelbox/gw/parcel`

**Stop the simulator before the real demo.** Otherwise fake and real data mix.

To wipe all stored data and start clean, stop the simulator first. Then run:

```sh
docker compose -f server/docker-compose.yml down -v
docker compose -f server/docker-compose.yml up -d
```

### Phone app

The broker also serves a small web app for the owner's phone. Connect the phone to the hotspot and open `http://LAPTOP_IP:9001`. To use it like an app, choose **Add to Home Screen** (the Chrome menu on Android, the Share button in Safari on iPhone).

It shows the **Lock**, **Lid**, **Parcel inside**, **Someone nearby**, **Temperature** and **Theft alarm** tiles, and the latest events. When a parcel arrives, a **Parcel arrived** card shows the photo, the name read from the label, and **On your allow list** or **Not on your allow list**. The allow list is `OWNER_KEYWORDS` (section 4). If OCR found no name, the card says **Name not readable**. The card stays until the parcel is taken out. The app only shows the alert. It never opens the box.

### Android app (APK)

The Android app does the same job with real notifications, so it alerts you even when the phone is in your pocket. It also adds face unlock (section 4).

1. On the phone, open the [latest release](https://github.com/pawarisklampol49-maker/smart-parcel-box/releases/latest) and download the `.apk` file under **Assets**. To build it yourself instead, run this on C's laptop. It needs the Android SDK in `~/Android/Sdk` and Java. The first build downloads the MQTT library.

   ```sh
   bash android/build.sh          # makes android/build/parcelbox.apk
   ```

2. Open the APK on the phone. If you built it, copy `android/build/parcelbox.apk` to the phone first (USB cable, or send it to yourself in a chat app). Allow **Install unknown apps** when Android asks.
3. Open **Parcel Box**. In the **Connection** card, type `LAPTOP_IP`, tap **Start listening**, and allow notifications. The chip at the top turns **Live**, and a quiet "listening" notification stays while it runs. **Stop** ends it.
4. The state card at the top reads **Locked**, **Unlocked**, **Theft alarm**, **Not connected**, **Connecting** or **Waiting**. The **Status** tiles show **Lid**, **Parcel inside**, **Someone nearby**, **Temperature** and **Theft alarm**. **Recent activity** lists the latest events.
5. When a parcel arrives, the phone shows a **Parcel arrived** notification with the photo and the name. The app shows a **Parcel arrived** card with the photo, the name, and **On your allow list** or **Not on your allow list**. **Open my box** takes a selfie for face unlock.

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

3. Run it. `OWNER_KEYWORDS` is the allow list. Use English and Thai spellings, separated by commas. The **Parcel arrived** alert says whether the name on the label is on the list. The list never opens or locks the box. Then start the service:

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

## 5. ESP32-S3 Sensor Node (temperature, lid light, parcel-inside sensor)

The board is an **ESP32-S3**. On a classic ESP32, GPIO6 to GPIO11 are wired to the flash chip, so this wiring needs the S3.

### Wiring

| Part | Part pin | ESP32-S3 pin |
|---|---|---|
| KY-013 temperature | S | GPIO8 |
| KY-013 | middle pin (+) | 3V3 |
| KY-013 | − | GND |
| KY-018 light (lid) | S (AO) | GPIO6 |
| KY-018 | middle pin (+) | 3V3 |
| KY-018 | − | GND |
| KY-033 IR (parcel inside) | + | 3V3 |
| KY-033 | GND | GND |
| KY-033 | OUT | GPIO7 |

GPIO8 and GPIO6 are ADC1 pins on the S3, so the two analog sensors keep working while Wi-Fi is on.
Some KY-033 boards label their pins G, V+ and S. They are GND, + and OUT.
The ESP32-S3 has only these three sensors and runs on USB power. It has no actuator and subscribes to no topic. The servo is on the Pi (section 6).

### Flash

The board already runs the sensor teammate's sketch, which uses the pins in the table above. The copy in `firmware/sensor_node/` is older and uses other pins, so flash the teammate's sketch.

1. Install **Arduino IDE 2**.
2. Add the ESP32 boards. Under **File → Preferences → Additional boards manager URLs**, add
   `https://espressif.github.io/arduino-esp32/package_esp32_index.json`, then in **Boards Manager** install **esp32 by Espressif**.
3. In **Library Manager**, install **PubSubClient** (by Nick O'Leary).
4. Put a **`config.h`** next to the sketch. If the teammate has none, copy `firmware/sensor_node/config.example.h`. Fill in your hotspot name, password and `LAPTOP_IP` (C's laptop, not the computer you flash from).
   For the KY-018, `LID_ADC_BASELINE 0` measures the closed-box light level at boot (keep the box closed then, like the MPU6050 keep-still step), and `LID_ADC_DELTA` (600 by default) is how much the light must change before the lid counts as open. Raise it if a bright room causes false `lid: open`.
5. Open the sketch, select board **ESP32S3 Dev Module**, choose the port, then click **Upload**.
   If the upload hangs at `Connecting...`, hold the **BOOT** button on the ESP32-S3 until it starts.
6. Open **Serial Monitor** at **115200**. Boot prints the KY-018 calibration line, then reports Wi-Fi and MQTT connected. After that it prints a line every 2 s with the temperature, the lid state and whether a parcel is inside.
   If Serial Monitor stays blank, plug the USB cable into the port labelled **COM** or **UART**, or set **Tools → USB CDC On Boot → Enabled** and upload again.

### Test

- **Temperature.** Pinch the KY-013 between your fingers. The temperature must go **up**.
  If it goes down, set `KY013_FLIP 1` in `config.h` and upload again.
- **Lid light.** Open the lid or cover the KY-018 with your hand. Serial Monitor prints `lid: open`, and `lid: closed` a moment after closing. If a bright lamp keeps it `lid: open`, raise `LID_ADC_DELTA` in `config.h`.
- **Parcel-inside sensor.** Lay a white card flat on the KY-033's two sensor eyes. Serial Monitor reports a parcel inside, and no parcel when you lift the card. The KY-033 sees only about 1 cm, and black surfaces do not reflect its infrared, so test with something light and close. If it never changes, turn the small potentiometer on the KY-033.

## 6. Raspberry Pi Gateway (someone nearby, tilt, camera, servo lock)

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
| HC-SR04 (someone nearby) | VCC | pin 2 (5 V) |
| HC-SR04 | Trig | pin 11 (GPIO17) |
| HC-SR04 | Echo | **Echo → 1 kΩ → pin 7 (GPIO4)**, and **pin 7 → 2 kΩ → GND** (the divider turns 5 V into about 3.3 V) |
| HC-SR04 | GND | pin 9 (GND) |
| Servo (lock) | signal (orange or yellow) | pin 12 (GPIO18) |
| Servo | + (red) | + of an external 5 V supply. Only a small SG90 may use pin 4 (5 V) instead |
| Servo | − (brown or black) | pin 14 (GND), together with the external supply's − |
| Camera | ribbon to the CSI port (Pi camera), or USB | |

The HC-SR04 sits outside the box on the front wall and tells that someone is near. Someone within `SLOT_NEAR_CM` (20 cm) counts as nearby, and as gone again at `SLOT_FAR_CM` (30 cm) or more. With nobody there it reads well over 50 cm. The gateway publishes `parcelbox/gw/slot` with `present` (0 or 1) and `distance_cm`. The HC-SR04 is status only. It takes no photo and never locks or unlocks the box.
The servo is the lock, and the gateway moves it itself. The box stays unlocked while it is empty. It locks when a parcel is inside and the lid has been closed for `LID_CLOSED_SECONDS` (3 s). After that, only the owner's face opens it (section 4). The gateway reports the lock state on `parcelbox/node/lock`. A stall on pin 4 can pull the Pi's 5 V down and reset the Pi, so give the servo an external 5 V supply unless it is a small SG90. The servo, its supply and the Pi must share one ground.
The lid and the parcel-inside sensor are not wired to the Pi. The KY-018 on the ESP32 reports the lid on `parcelbox/node/lid`, and the gateway forwards it as `parcelbox/gw/lid`. The KY-033 on the ESP32 reports whether a parcel is inside on `parcelbox/node/tracking`. The dashboard and the apps also accept the older name `parcelbox/node/inside`.
The camera is inside the box. When the KY-033 first sees a parcel, the gateway takes one photo at once. `CAPTURE_DELAY` (0 s by default) can add a wait. The lid is still open then, so the camera has light. The vision service reads the name, and the gateway sends the **Parcel arrived** alert on `parcelbox/gw/parcel`. The result never locks or unlocks the box.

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

- **Lid and parcel inside** are not checked here. The KY-018 and KY-033 on the ESP32 own them. Test them there (section 5). They reach the dashboard once both boards run with MQTT.
- **Motion.** Tilt the board and `tilt` should rise above 15°.

To test the HC-SR04 by itself, stop the gateway and run `python gateway/hcsr04_check.py`. It prints the distance every half second. Hold your hand about 15 cm in front of the sensor, and the reading must be close to 15 cm. `no echo` means the Echo divider or a wire is wrong.

To tune **Someone nearby** after the box build (section 7), run `python gateway/hcsr04_check.py` again. Read the distance with nobody in front of the box, then with someone standing where a courier would stand. Set `SLOT_NEAR_CM` and `SLOT_FAR_CM` between the two readings, with `SLOT_NEAR_CM` the smaller one. The defaults are 20 and 30.

To test the servo, stop the gateway and run `python gateway/servo_check.py`. The arm swings between the lock angle (0°) and the unlock angle (90°) every 2 seconds, and the terminal prints `locked (0°)` and `unlocked (90°)`. Ctrl+C stops it. The optional arguments are the pin, the lock angle and the unlock angle. If locked and unlocked come out backwards for your latch, swap the angles, as in `python gateway/servo_check.py 18 90 0`.

Then run it for real (Ctrl+C to stop):

```sh
export MQTT_HOST=LAPTOP_IP        # replace with C's laptop IP, for example 192.168.1.50
export SLOT_NEAR_CM=20            # someone closer than this to the HC-SR04 is nearby
export SLOT_FAR_CM=30             # farther than this, nobody is nearby
export SERVO_PIN=18               # the lock servo's signal pin
export LOCK_ANGLE=0               # from your servo_check.py travel test; catches the tab
export UNLOCK_ANGLE=90            # swings clear of the tab
python gateway/gateway.py
```

The HC-SR04 pins are settings too. `SLOT_TRIG_PIN` defaults to 17 and `SLOT_ECHO_PIN` to 4, which match the wiring above.
The timings are settings as well. `LID_CLOSED_SECONDS` (3) is how long the lid must stay closed on a parcel before the box locks. `RELOCK_SECONDS` (30) is how long the owner has to open the lid after a face unlock. `CAPTURE_DELAY` (0) is the wait between the KY-033 seeing a parcel and the photo. `EMPTY_SECONDS` (3) is how long the KY-033 must read empty before the parcel counts as taken out, because the sensor flickers. `VISION_TIMEOUT` (20) is how long the gateway waits for the vision service before it sends the alert without a name.

At start the gateway calibrates the MPU6050 and the ESP32 calibrates the KY-018, so **keep the box still and closed for 2 seconds**.
The servo locks at start. It unlocks as soon as the ESP32 reports that the box is empty.

## 7. Build the box

The ESP32, the Pi and the sensors go back to the teacher, so **don't glue them**.
Glue only your own things: the servo, the cardboard tab, the camera tray and the cardboard wall.
No glue doesn't mean everything goes on the floor. Many parts can sit on the floor of the electronics corner.
The parts that must be high or outside sit in a cardboard holder that you glue to the box, or under masking tape. Both leave the part clean.
Don't stick double-sided tape or Velcro on the boards or sensors.

- **Electronics corner.** Glue a cardboard wall about 10 cm tall (half the box depth) across the box, about 8 cm behind the front wall. Both boards, the power banks and the MPU6050 sit on the floor of this front strip, so parcels never land on them. Parcels go in the bigger part behind it.
- **Lock.** Glue the servo inside the front wall, in the middle, just under the lid edge. With the arm at 0° (lock) it should sit under a cardboard tab glued to the lid, so the lid can't lift. At 90° (unlock) it should swing clear. Its wires run to the Pi. Run `python gateway/servo_check.py` on the Pi while you place the tab.
- **Lid sensor.** Glue a small cardboard pocket to the top of the front wall near the lid seam, and tape the KY-018 into it, so opening the lid lets light in and closing leaves it dark. Its wires go to the ESP32. The 10 cm wall doesn't block the boards' own light, so cover the ESP32's red power LED and the Pi's LEDs with masking tape.
- **Pi and camera.** The camera sits inside the box and looks down at the floor of the parcel side, where the KY-033 lies. Its ribbon is only 20 cm, so the Pi can't lie on the floor itself. Set the Pi on a small cardboard box (about 12 cm tall) at the right end of the electronics corner, with a strip of masking tape so it can't slide. Glue a small cardboard tray to the inside of the right wall, at the top just under the lid edge, a little behind the cardboard wall. Run the ribbon from the Pi over the cardboard wall to the tray. Lay the camera on the tray with the lens pointing down at the KY-033, and hold it with a strip of masking tape. Keep tape off the lens. Don't fold the ribbon sharply. Don't put the camera on the lid. The photo is taken while the lid is still open, so a camera on the lid would point away from the parcel. To aim it, lay a label on the KY-033, run `python gateway/gateway.py --check` with the lid open, and open `check.jpg`.
- **Ultrasonic (someone nearby).** Cut two holes in a cardboard strip, so the ultrasonic's two round sensors push through and hold. Glue the strip to the outside of the front wall, facing the person who walks up to the box. Someone within 20 cm of it shows as **Someone nearby**. With nobody there it must read well over 30 cm, so keep the space in front of it clear. Pass its wires through a small hole. They run to the Pi.
- **Parcel-inside sensor.** Tape the KY-033 flat on the floor of the parcel side, in the middle, with its two sensor eyes facing up. It sees only about 1 cm, so a parcel must lie right on it. The camera takes its photo and the box locks only when the KY-033 sees a parcel. Black surfaces do not reflect its infrared. If the KY-033 board has a small LED, cover it with masking tape, because its light reaches the KY-018 like the boards' LEDs do. Keep tape off the two sensor eyes at its tip. Its wires run to the ESP32.
- **ESP32.** Lay its breadboard flat on the floor of the electronics corner, left half. If the breadboard is borrowed too, don't peel off its sticky back. The lid-light and parcel-inside wires run to it.
- **Temperature.** Tape the KY-013 low on the cardboard wall, on the parcel side. The boards and power banks warm up the electronics corner.
- **MPU6050.** Lay it flat on the floor of the electronics corner and put masking tape over both ends, so it can't slide and moves with the box.
- **Power.** A USB power bank on the corner floor can power the ESP32. The Pi needs a strong supply. Use its own charger through a small hole if you can, because a weak power bank makes it restart. The servo gets its own 5 V supply (section 6).
- **Wires.** Each sensor connects only to its own board. Tape the wires flat to the walls, and wrap each jumper joint in tape so it can't slip off.

## 8. Full system test (this is also the video demo)

Run all four pieces: the server (section 3, **without** the simulator), the vision and face services (section 4), the ESP32 (section 5) and the gateway (section 6).
Use light-coloured parcels. The KY-033 cannot see black.
Put each parcel flat on the KY-033 with the label facing up at the camera.
Then go through this list:

1. **Someone nearby.** Stand in front of the box, within 20 cm of the ultrasonic. **Someone nearby** turns **Yes** on the phone app and on the Grafana dashboard. It turns **No** again when you step away.
2. **Empty box.** With the box empty, the lock shows **Unlocked**. Open the lid and close it again. The box stays unlocked.
3. **Delivery.** Open the lid and put in a parcel with the owner name on the label. Put it down with the label already facing the camera, because the camera takes the photo as soon as the parcel lands. Within about 10 seconds the phone shows **Parcel arrived** with the photo, the name and **On your allow list**, and Events shows `parcel_arrived`. OCR takes about 5 s per photo on a laptop CPU. Close the lid. About 3 seconds later the box locks, Events shows `locked`, and **Parcel inside** says **Yes**.
4. **Name not on the allow list.** Open the box with your face as in step 5, take the parcel out and close the lid. Then do step 3 again with another name on the label. The parcel still arrives and the box still locks. The card says **Not on your allow list**.
5. **Owner face unlock.** In the Android app tap **Open my box** and take a selfie. The box unlocks, and Events shows `owner_unlocked`. Open the lid, take the parcel out and close the lid. The box stays unlocked, and Events shows `emptied`. **Parcel inside** says **No** on the web phone app, the Android app and the Grafana dashboard.
6. **Wrong face.** Put a parcel in and close the lid, so the box locks. Tap **Open my box** and take a photo of someone else. The box stays locked, and Events shows `face_denied`.
7. **No lid opened.** Unlock with your face but don't open the lid. The box locks again after 30 s.
8. **Theft.** Tilt or lift the box. Theft alarm turns red, and Events shows `theft_alarm`.

If a step fails, see **Troubleshooting** at the bottom.

## 9. Evaluation photos (rubric 9.1 and 9.2)

1. Make **at least 40 labels**: 20 with the owner name (some English, some Thai, some printed, some hand-written) and 20 with other names.
   Include hard cases on purpose, such as a blurry label, one far away, one in dim light, one tilted, one crumpled or one half covered. Those become your "unsuccessful cases".
2. Take the photos with the **real box camera**, inside the box. Run the full system and open the lid. Stick each label on a small light-coloured box and lay it on the KY-033, label facing up at the camera. The camera takes the photo at once. Keep the lid open, and take the label out before the next one. The box stays unlocked while the lid is open.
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
| 1 (5 sensors) | Photo of each sensor + the SG90 |
| 2 (I2C) | Photo of the MPU6050 wiring + the `read_accel` function in `gateway/gateway.py` + the `i2cdetect -y 1` output |
| 3 (Sensor Node) | Arduino Serial Monitor showing the temperature, lid and parcel-inside readings |
| 4 (Gateway) | Terminal running `gateway.py --check` or `gateway.py` |
| 5 (actuator) | Photo of the servo latch, locked and unlocked |
| 6 (camera) | A capture from `vision/captures/` |
| 7.1 / 7.2 | Vision service terminal showing OCR text + Gemini caption |
| 7.1 (face) | The face service terminal with a match score, and the Android app showing **Face matched, box unlocked** |
| 8 | The phone showing **Parcel arrived** with the photo, the name and **On your allow list** or **Not on your allow list**, and Dashboard Events showing `parcel_arrived`, `locked` and `owner_unlocked` |
| 9.1 / 9.2 | The metric table + a few success/failure photos from `eval/out/` |
| 10 (MQTT) | **MQTT Explorer** app (mqtt-explorer.com) connected to `LAPTOP_IP:1883`, showing the `parcelbox/...` topics |
| 11 (server) | `docker compose -f server/docker-compose.yml ps` output |
| 12 (database) | InfluxDB Data Explorer (http://localhost:8086) with a query |
| 13 (dashboard) | The Grafana dashboard with **Someone nearby** and **Parcel inside** in the live top row, and the Android app's status screen |

## 11. Record the video (~5 min, rubric 15)

| Time | Show |
|---|---|
| 0:00–0:30 | Problem (stolen / lost parcels) and what the box does |
| 0:30–1:30 | Hardware tour: each sensor, which board it's on (Sensor Node vs Gateway), the camera inside the box above the parcel side, the ultrasonic outside on the front wall, the KY-033 on the floor, the I2C MPU6050, the servo lock on the Pi |
| 1:30–2:45 | Live demo: steps 1, 2, 3, 4, 5, 6 and 8 of section 8, with the dashboard and the phone visible |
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
| **Someone nearby** never says Yes | Stop the gateway and run `python gateway/hcsr04_check.py` on the Pi. With nobody in front of the box it must read more than `SLOT_FAR_CM` (30 cm), and with someone at the box less than `SLOT_NEAR_CM` (20 cm). If not, aim the ultrasonic at where people stand, or set the two values between your readings (section 6). `no echo` means the Echo divider or a wire is wrong |
| **Parcel inside** never says Yes | The parcel must lie right on the KY-033, which sees about 1 cm, and must not be black. Check OUT is on GPIO7 and + is on 3V3, then turn the KY-033 potentiometer |
| Serial Monitor is blank on an S3 board | Use the USB port labelled **COM** or **UART**, or set **Tools → USB CDC On Boot → Enabled** and upload again |
| `lid: open` never clears | A lamp shines into the box, or `LID_ADC_DELTA` is too low — raise it in `config.h` |
| Lid never shows `lid: open` | KY-018 sees the same light either way — aim it at the lid seam, add light, or set `LID_ADC_BASELINE` to the closed-box ADC count |
| Box locks while the lid is still open | The KY-018 read dark for 3 s, for example under a shadow. Keep the room bright, or raise `LID_CLOSED_SECONDS` (default 3) on the Pi before you start the gateway. It must be longer than the 2 s between the ESP32's lid readings |
| Box does not lock | It locks only when **Parcel inside** says **Yes** and the lid has been closed for 3 s. If **Parcel inside** says **No**, see that row. If the lid still shows open, the KY-018 sees light with the lid closed. Cover light leaks and the boards' LEDs inside the box |
| Phone app says `reconnecting` | The phone must be on the hotspot. Open `http://LAPTOP_IP:9001`, allow port 9001 in the firewall (section 2), and check the server is running |
| Face never matches | Delete `vision/owner_faces/` and enroll again in the light you'll use. Check the score in the face service terminal. A slightly lower `OWNER_FACE_THRESHOLD` (0.33) helps, but lets look-alikes in more easily |
| No alert on the phone | The photo waits for the KY-033, so **Parcel inside** must turn **Yes** first. Take the parcel out and put it back to take a new photo. Check that the vision service is running. Allow notifications for Parcel Box, keep **Start listening** on, and set its battery use to **Unrestricted** |
| Box will not unlock | Only the owner's face unlocks a box with a parcel inside. Check that the face service is running, and see **Face never matches**. An empty box that stays locked after the gateway starts has not heard from the ESP32 yet. Check that `parcelbox/node/tracking` arrives in the `mosquitto_sub` output (section 3) |
| Name not readable | The label must face the camera, and the lid must stay open for 2 seconds after the parcel lands so the photo has light. Use better light and bigger, bolder label text. Aim the camera with `check.jpg` (section 7). **Name not read in time** means the vision service did not answer within `VISION_TIMEOUT` (20 s), so check that it is running |
| `gemini failed: 429` | Free-tier rate limit. Wait a minute. Parcel alerts still arrive without the Gemini caption |
| Pi resets when the servo moves | Power the servo from an external 5 V supply instead of pin 4, and join that supply's − to a Pi GND |
| Gateway prints `imu read failed` | An MPU6050 wire is loose. The box keeps working, but theft detection is off until you fix the wire |
