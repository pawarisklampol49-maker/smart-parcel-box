# Slide content

Text for each slide of the course template (`2110575_IoT_Term_Project_Presentation_Outline`), in template order.
Copy it into the slides and add the screenshots listed in [MANUAL-STEPS.md](MANUAL-STEPS.md) section 10.
Replace every `<...>` with your own result.

## 14.1 Project objectives and SDGs

**Smart Parcel Box.** A parcel box that stays open while it is empty, locks itself once a parcel is inside and the lid is closed, and opens again only for the owner's face. A camera inside reads the name on the label and sends the owner a **Parcel arrived** alert. The box also warns the owner if someone tilts or lifts it.

Objectives:

1. Reduce parcel theft at the door.
2. Accept a delivery with no app, code or waiting for the courier. The empty box is open.
3. Show the owner live and past box data: lock, lid, whether a parcel is inside, someone nearby, temperature, and every delivery photo.
4. Tell the owner at once when a parcel arrives, with the photo and the name read from the label.
5. Let the owner open the box with a selfie (face recognition), with no key or code.

SDGs:

| SDG | How the box helps |
|---|---|
| 9. Industry, Innovation and Infrastructure | Low-cost IoT infrastructure for last-mile delivery |
| 11. Sustainable Cities and Communities | Safer homes. Parcels are not left in the open |
| 12. Responsible Consumption and Production | Fewer failed or repeated deliveries, so fewer extra trips and less replacement packaging |

## 14.2 System architecture

Use the diagram [`architecture.png`](architecture.png).

Explanation:

- The **Sensor Node** (ESP32-S3) is inside the box. It reads the temperature (KY-013), the lid light (KY-018) and the parcel-inside sensor (KY-033 IR, on the floor). It moves nothing.
- The **Gateway** (Raspberry Pi) reads the HC-SR04 ultrasonic outside the box (someone nearby), the tilt sensor (MPU6050 over I2C) and the camera inside the box. 1.5 s after the KY-033 sees a new parcel, it photographs the label. It drives the servo lock, receives the lid and parcel-inside states from the Sensor Node and runs the lock state machine.
- Both boards talk only through the **MQTT broker** (Mosquitto) on the server laptop.
- On the server, **Telegraf** copies the readings into **InfluxDB**, and **Grafana** shows them.
- The **vision service** reads each photo with EasyOCR, marks whether the name is on the allow list, and asks Gemini for a caption.
- The **phone app** is a web page that Mosquitto serves on port 9001. It shows live status and a **Parcel arrived** card with the photo and the name.
- The **Android app** gives the same alert as a real **Parcel arrived** notification with the photo and the name, and an **Open my box** button for face unlock.
- The **face service** on the laptop checks the owner's selfie with OpenCV's pretrained YuNet and SFace models.

Discussion:

- MQTT decouples the parts. Each board works on its own, and you can restart the server without reflashing anything.
- The vision service runs on the laptop, not on the Pi. EasyOCR needs PyTorch, which is too slow on a Pi.
- Only the gateway decides when to lock or unlock, and it moves the servo itself. No lock command crosses the network, so two parts can never send opposite commands. The apps only show alerts, and the Android app sends the owner's selfie.
- The lock never waits for OCR. It follows the KY-033 and the lid, so a slow or failed OCR never keeps a courier waiting. If the internet or Gemini is down, the box still works.

## 14.3 Input and output

| Input | Sensor or source | Output it drives |
|---|---|---|
| Someone at the box | HC-SR04 ultrasonic outside the box, within 20 cm | **Someone nearby** Yes or No on the dashboard and both phone apps |
| Parcel put in the box | KY-033 IR on the floor | Camera inside takes a photo 1.5 s later. **Parcel inside** Yes on the dashboard and both phone apps |
| Label text | Camera + EasyOCR | **Parcel arrived** alert on the phone with the name, marked on or not on the allow list |
| Lid closed on a parcel | KY-018 light sensor dark for 3 s, KY-033 sees a parcel | Servo locks |
| Parcel taken out | KY-033 sees nothing, lid closed | Box stays unlocked |
| Box tilted or lifted | MPU6050 (I2C) | `theft_alarm` event on the dashboard |
| Temperature | KY-013 | Temperature chart |
| Owner's selfie | Phone camera + YuNet and SFace face models | Servo unlocks for the owner |
| Delivery photo | Camera + Gemini | Caption in the dashboard table |

## 14.4 Strengths and limitations

Strengths:

- The courier needs no app, account, or code, and never waits. The empty box is open, and the lock does not wait for OCR.
- The box locks itself after every delivery, or 30 s after a face unlock if nobody opens the lid.
- It reads Thai and English labels.
- It keeps working without the internet. Only the Gemini caption needs it.
- The dashboard keeps the full history of every reading and every decision.
- A parcel for a name not on the allow list still goes in. The alert says **Not on your allow list**, so the owner knows.
- The owner opens the box with a selfie. No key, code or label is needed.
- Face recognition only compares against the owner's own photos. Couriers' faces are never recognized or stored.

Limitations:

- Anyone can open the box while it is empty. It protects a parcel only after the lid closes on it.
- The KY-033 sees only what is within about 1 cm, and black surfaces do not reflect its infrared. A parcel it does not see, because it is black or not lying on the sensor, never locks the box.
- The camera inside needs light, so the photo is taken while the lid is still open. The label must face the camera.
- OCR needs good light and a readable label. Accuracy on our test set was `<accuracy>` (section 9.1).
- One photo takes about 5 s to read on a laptop CPU, so the alert comes a few seconds after the parcel.
- The ultrasonic sees any object within range, not only a person, so a bag next to the box also shows as **Someone nearby**. MPU6050 cannot tell a theft from a bump.
- The KY-018 can mistake a shadow over the open lid for a closed lid, so the gateway waits 3 s of darkness before it locks. In a dark room, an open lid looks closed.
- MQTT has no password or encryption. This setup is for a demo on a private network only.
- The server laptop must stay on.
- The phone app has no login. Anyone on the same Wi-Fi could open it and see the delivery photos.
- Face unlock has no liveness check, so a printed photo of the owner could fool it. It was tested on sample portraits, not on many real selfies.

## 14.5 Comparison with commercial products

| | This project | Smart delivery box (for example Yale Smart Delivery Box) | Shared parcel lockers (station lockers) | Doorbell camera (for example Ring) |
|---|---|---|---|---|
| Keeps the parcel locked | Yes | Yes | Yes | No |
| Checks who the parcel is for | Yes, OCR on the label, shown on the owner's phone alert | No | Yes, through the courier's system | No |
| Courier needs an app or code | No | No | Yes | No |
| Detects theft of the box | Yes, tilt and lift | No | Fixed in place | Records video only |
| Parcel-inside and temperature readings | Yes | No | No | No |
| Cost | Parts we already own | Bought product | Free to use, but you travel to the locker | Bought product + subscription |

The product columns come from general product descriptions. Check each product's current web page before you present, and correct any row that changed.

## 1. Five sensor types

| Sensor | What it measures | Board |
|---|---|---|
| HC-SR04 ultrasonic | Distance to a person in front of the box, outside it. Within 20 cm shows **Someone nearby** | Gateway |
| KY-013 | Temperature inside the box (analog NTC) | Sensor Node |
| MPU6050 | Acceleration. Gives tilt and lift (I2C) | Gateway |
| KY-018 | Light level. Lid open lets light in, closed leaves it dark | Sensor Node |
| KY-033 | Infrared reflection from the box floor. Says whether a parcel is inside | Sensor Node |
| Camera | Photo of the parcel label, inside the box | Gateway |

## 2. I2C

The MPU6050 talks I2C at address `0x68` on bus 1 of the Raspberry Pi (SDA on GPIO2, SCL on GPIO3).
The gateway writes `0` to register `0x6B` to wake the chip. Then it reads 6 bytes from register `0x3B`, which are the X, Y and Z acceleration as signed 16-bit values. It divides each value by 16384 to get g.
Code snapshot: the `read_accel` function in `gateway/gateway.py`.

## 3. Sensor Node platform

The ESP32-S3 reads three sensors (KY-013, the KY-018 lid light and the KY-033 parcel-inside sensor) and publishes them to `parcelbox/node/env`, `parcelbox/node/lid` and `parcelbox/node/tracking`. It publishes every 2 s, and the lid and parcel-inside states also at once when they change.
It only reads sensors. It moves nothing and subscribes to no topic.

## 4. Gateway platform

The Raspberry Pi reads the MPU6050, the HC-SR04 outside the box and the camera inside it, and receives the lid and parcel-inside states from the ESP32.
It publishes `parcelbox/gw/motion`, `parcelbox/gw/lid`, `parcelbox/gw/slot`, `parcelbox/gw/snapshot`, `parcelbox/gw/parcel` and `parcelbox/gw/event`. It decides when the box locks and unlocks, moves the servo itself, and reports the lock state on `parcelbox/node/lock`.

## 5. Actuator

A servo motor is the lock. It is wired to the Raspberry Pi (signal on GPIO18). At `LOCK_ANGLE` (0° by default) its arm sits under a tab on the lid, so the lid cannot open. At `UNLOCK_ANGLE` (90°) the arm swings clear.
The gateway moves it directly, with no command over MQTT, and reports the lock state on `parcelbox/node/lock`.
The box stays unlocked while it is empty. The servo locks when a parcel is inside and the lid has been closed for 3 s. Only the owner's face unlocks it again. If the owner unlocks it and never opens the lid, it locks again after 30 s.

## 6. Camera

The camera sits inside the box, at the top of a wall, and looks down at the floor where the KY-033 lies. The courier puts the parcel in with the label facing up. 1.5 s after the KY-033 first sees it, the gateway takes one photo and publishes the JPEG on `parcelbox/gw/snapshot`. The lid is still open then, so the camera has light. The next photo needs the box to be emptied first.
The vision service saves every photo in `vision/captures/`. Show 2 or 3 of them.

## 7.1 Image processing with a pretrained model

EasyOCR is a pretrained deep-learning text reader. It reads Thai and English text on the shipping label.
The service removes spaces, changes the text to upper case, and checks if it contains a name from the allow list (`OWNER_KEYWORDS`).

A second pretrained pair, OpenCV's YuNet (face detection) and SFace (face recognition), checks the owner's selfie for face unlock. It compares the selfie with the owner's enrolled photos, and a cosine similarity of 0.363 or more counts as a match. On sample portraits, another photo of the same person scored 0.77 and different people scored 0.08 to 0.24.

## 7.2 AI service

Google Gemini (`gemini-2.5-flash`) gets the same photo. It returns a one-sentence caption and whether the photo shows a parcel.
The caption appears in the dashboard's vision table, so the owner knows what was delivered.

## 8. The image result changes the system

- The OCR result becomes the **Parcel arrived** alert (`parcel_arrived`). The phone shows the photo, the name and **On your allow list** or **Not on your allow list**. If OCR found no name, the alert says **Name not readable**.
- If the vision service does not answer within 20 s, the alert still goes out without a name (`vision_timeout`).
- The OCR result never locks or unlocks the box. The lock follows the KY-033 and the lid, so the courier never waits for OCR.
- If the owner's selfie matches the enrolled face, the gateway turns the servo to unlock the box (`owner_unlocked`). Otherwise the box stays locked (`face_denied`).
- Every result is stored in InfluxDB and shown on the dashboard.

## 9.1 Quantitative evaluation

Test data: `<N>` photos from the box camera. `<n1>` labels name the owner and `<n0>` labels name someone else. They include blur, distance, dim light, and tilted labels.
Run `python vision/evaluate.py eval/images` and copy the table from `eval/out/report.md`:

| Metric | Value |
|---|---|
| Accuracy | `<...>` |
| Precision (labels marked **On your allow list** that really name the owner) | `<...>` |
| Recall (the owner's labels marked **On your allow list**) | `<...>` |
| Mean OCR time | `<...>` ms |
| Throughput | `<...>` fps |

No OCR result opens the box, so a mistake only mislabels the alert. Precision still matters most. A false **On your allow list** tells the owner that a stranger's parcel is theirs.

A pilot run on 6 generated labels gave 66.7 % accuracy, 100 % precision, 50 % recall, and 0.21 fps on a laptop CPU. The two misses were a blurred label and a small, dark label.

## 9.2 Qualitative evaluation

Show 2 or 3 photos from `eval/out/success/` and 2 or 3 from `eval/out/failure/`, each with its OCR text from the report.
For each failure, say why it failed, for example blur, glare, a small font, or a crumpled label.

## 10. MQTT topics

| Topic | Source | Purpose |
|---|---|---|
| `parcelbox/node/env` | ESP32, KY-013 | Temperature inside the box |
| `parcelbox/node/lock` | Pi, servo | Actual lock state |
| `parcelbox/node/lid` | ESP32, KY-018 | Lid light level, open or closed |
| `parcelbox/node/tracking` | ESP32, KY-033 | Parcel inside the box: `present` and `raw`, each 0 or 1. The dashboard and the apps also accept the older name `parcelbox/node/inside` |
| `parcelbox/gw/lid` | Pi, from the node | Lid open or closed, forwarded |
| `parcelbox/gw/slot` | Pi, HC-SR04 | Someone nearby: `present` (0 or 1) and `distance_cm`. Status only |
| `parcelbox/gw/motion` | Pi, MPU6050 | Acceleration, tilt, theft alarm |
| `parcelbox/gw/snapshot` | Pi, camera | JPEG photo for the vision service, one per parcel |
| `parcelbox/gw/parcel` | Pi, state machine | The **Parcel arrived** alert: photo, OCR text, caption and allow-list `match`, or `inside` 0 once the parcel is taken out. Retained, so a phone that opens late still sees it |
| `parcelbox/gw/event` | Pi, state machine | Events: `parcel_arrived`, `vision_timeout`, `locked`, `owner_unlocked`, `face_denied`, `unlocked`, `emptied`, `theft_alarm` |
| `parcelbox/owner/face` | Android app | The owner's selfie (JPEG) for face unlock |
| `parcelbox/vision/face` | Face service | Face result: match, score and faces found |
| `parcelbox/vision/result` | Vision service | OCR text, allow-list match, Gemini caption, timings |

AI in the system: EasyOCR and Gemini run in the vision service, which subscribes to `parcelbox/gw/snapshot` and publishes `parcelbox/vision/result`. The face service runs YuNet and SFace on `parcelbox/owner/face` and publishes `parcelbox/vision/face`.

## 11. Server

On-premise. The message queue (Mosquitto), Telegraf, InfluxDB and Grafana run as Docker containers on the team's laptop. Mosquitto also serves the phone app and MQTT over WebSockets on port 9001.
`docker compose up -d` in `server/` starts all four from `docker-compose.yml`. The ESP32 and the Pi connect to the laptop's IP address on port 1883.

## 12. Time-series database

InfluxDB 2 stores every reading as one measurement, `parcelbox`, with the MQTT topic as a tag. The fields are the JSON values, for example `temp_c`, `present`, `distance_cm`, `tilt_deg`, `ocr_text`, and `event`.
Photos are not stored.
Grafana reads the history with Flux queries, for example:

```flux
from(bucket: "parcelbox")
  |> range(start: v.timeRangeStart, stop: v.timeRangeStop)
  |> filter(fn: (r) => r.topic == "parcelbox/node/env" and r._field == "temp_c")
  |> aggregateWindow(every: v.windowPeriod, fn: last)
```

## 13. Dashboard

Grafana refreshes every 5 seconds.

- **Real-time row.** Temperature, lock, lid, someone nearby, parcel inside, and theft alarm.
- **History.** Temperature and tilt charts, plus a lid, someone-nearby, parcel-inside and lock timeline. Use the time picker to look back hours or days.
- **Tables.** The last 50 vision results (OCR text, match, Gemini caption, timings) and the last 50 events.
- **Phone app.** `http://LAPTOP_IP:9001` shows the same live status on the owner's phone, including **Parcel inside** and **Someone nearby**, and the **Parcel arrived** card while a parcel is inside.
- **Android app.** A state card, a **Parcel arrived** notification with the photo and the name, **Open my box** for face unlock, status tiles for the lid, parcel inside, someone nearby, temperature and theft alarm, and the recent activity.
