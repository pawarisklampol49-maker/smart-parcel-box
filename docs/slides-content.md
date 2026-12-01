# Slide content

Text for each slide of the course template (`2110575_IoT_Term_Project_Presentation_Outline`), in template order.
Copy it into the slides and add the screenshots listed in [MANUAL-STEPS.md](MANUAL-STEPS.md) section 10.
Replace every `<...>` with your own result.

## 14.1 Project objectives and SDGs

**Smart Parcel Box.** A parcel box that opens only for parcels addressed to the owner, locks itself after the delivery, and warns the owner if someone tilts or lifts it.

Objectives:

1. Reduce parcel theft at the door.
2. Accept a delivery with no app or code for the courier. The box reads the label.
3. Show the owner live and past box data: lock, lid, fill level, whether a parcel is inside, temperature, and every delivery photo.
4. Let the owner approve, from a phone, a parcel for a name that is not on the allow list.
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

- The **Sensor Node** (ESP32) is inside the box. It reads the temperature (KY-013), the lid light (KY-018), the slot sensor (KY-032) and the parcel-inside sensor (KY-033 IR, on the floor).
- The **Gateway** (Raspberry Pi) reads the fill level (HC-SR04 ultrasonic), the tilt sensor (MPU6050 over I2C) and the camera, and it drives the servo lock. It receives the lid and slot states from the Sensor Node and runs the lock state machine. A parcel at the slot sensor makes it take the photo.
- Both boards talk only through the **MQTT broker** (Mosquitto) on the server laptop.
- On the server, **Telegraf** copies the readings into **InfluxDB**, and **Grafana** shows them.
- The **vision service** reads each photo with EasyOCR and asks Gemini for a caption.
- The **phone app** is a web page that Mosquitto serves on port 9001. It shows live status and asks the owner about a label with an unknown name.
- The **Android app** gives the same alerts as real notifications with **Allow** and **Deny**, and an **Open my box** button for face unlock.
- The **face service** on the laptop checks the owner's selfie with OpenCV's pretrained YuNet and SFace models.

Discussion:

- MQTT decouples the parts. Each board works on its own, and you can restart the server without reflashing anything.
- The vision service runs on the laptop, not on the Pi. EasyOCR needs PyTorch, which is too slow on a Pi.
- Only the gateway decides when to lock or unlock, and it moves the servo itself. No lock command crosses the network, so two parts can never send opposite commands. The phone app only answers the gateway's question.
- The unlock decision uses OCR only. If the internet or Gemini is down, the box still works.

## 14.3 Input and output

| Input | Sensor or source | Output it drives |
|---|---|---|
| Parcel on the drop zone | KY-032 IR slot sensor, 5–10 cm away | Camera takes a photo |
| Label text | Camera + EasyOCR | Servo unlocks if the label names the owner |
| Lid closed again | KY-018 light sensor, dark for 3 s | Servo locks |
| Box tilted or lifted | MPU6050 (I2C) | `theft_alarm` event on the dashboard |
| Free space | HC-SR04 ultrasonic, pointing down at the parcels | Fill gauge. The box refuses parcels at 85 % full or more |
| Parcel inside the box | KY-033 IR on the floor | **Parcel inside** Yes or No on the dashboard and both phone apps |
| Temperature | KY-013 | Temperature chart |
| Owner's tap | Phone app (Open box / Keep locked) | Servo unlocks for a name not on the allow list |
| Owner's selfie | Phone camera + YuNet and SFace face models | Servo unlocks for the owner |
| Delivery photo | Camera + Gemini | Caption in the dashboard table |

## 14.4 Strengths and limitations

Strengths:

- The courier needs no app, account, or code.
- The box locks itself after every delivery, or 30 s after an unlock if nobody opens the lid.
- It reads Thai and English labels.
- It keeps working without the internet. Only the Gemini caption needs it.
- The dashboard keeps the full history of every reading and every decision.
- A parcel for a name not on the allow list doesn't simply fail. The owner can let it in from the phone.
- The owner opens the box with a selfie. No key, code or label is needed.
- Face recognition only compares against the owner's own photos. Couriers' faces are never recognized or stored.

Limitations:

- Anyone with a fake label that shows the owner's name can open the box.
- OCR needs good light and a readable label. Accuracy on our test set was `<accuracy>` (section 9.1).
- One photo takes about 5 s to read on a laptop CPU.
- The KY-032 sees any object, not only a parcel, so a bag or a foot on the drop zone also takes a photo. MPU6050 cannot tell a theft from a bump.
- The KY-033 sees only what is within about 1 cm, and black surfaces do not reflect its infrared. A black parcel, or one that lands beside the sensor, reads as no parcel.
- The KY-018 can mistake a shadow over the open lid for a closed lid, so the gateway waits 3 s of darkness before it locks. In a dark room, an open lid looks closed.
- MQTT has no password or encryption. This setup is for a demo on a private network only.
- The server laptop must stay on.
- The phone app has no login. Anyone on the same Wi-Fi could open it and approve a parcel.
- For an unknown name, the courier waits up to 60 s for the owner's answer.
- Face unlock has no liveness check, so a printed photo of the owner could fool it. It was tested on sample portraits, not on many real selfies.

## 14.5 Comparison with commercial products

| | This project | Smart delivery box (for example Yale Smart Delivery Box) | Shared parcel lockers (station lockers) | Doorbell camera (for example Ring) |
|---|---|---|---|---|
| Keeps the parcel locked | Yes | Yes | Yes | No |
| Checks who the parcel is for | Yes, OCR on the label, and the owner approves unknown names from a phone | No | Yes, through the courier's system | No |
| Courier needs an app or code | No | No | Yes | No |
| Detects theft of the box | Yes, tilt and lift | No | Fixed in place | Records video only |
| Fill level, parcel-inside and temperature readings | Yes | No | No | No |
| Cost | Parts we already own | Bought product | Free to use, but you travel to the locker | Bought product + subscription |

The product columns come from general product descriptions. Check each product's current web page before you present, and correct any row that changed.

## 1. Six sensor types

| Sensor | What it measures | Board |
|---|---|---|
| HC-SR04 ultrasonic | Distance down to the parcels, which gives the fill level | Gateway |
| KY-013 | Temperature inside the box (analog NTC) | Sensor Node |
| MPU6050 | Acceleration. Gives tilt and lift (I2C) | Gateway |
| KY-018 | Light level. Lid open lets light in, closed leaves it dark | Sensor Node |
| KY-032 | Infrared reflection from an object at the slot. A parcel on the drop zone triggers the photo | Sensor Node |
| KY-033 | Infrared reflection from the box floor. Says whether a parcel is inside | Sensor Node |
| Camera | Photo of the parcel label | Gateway |

## 2. I2C

The MPU6050 talks I2C at address `0x68` on bus 1 of the Raspberry Pi (SDA on GPIO2, SCL on GPIO3).
The gateway writes `0` to register `0x6B` to wake the chip. Then it reads 6 bytes from register `0x3B`, which are the X, Y and Z acceleration as signed 16-bit values. It divides each value by 16384 to get g.
Code snapshot: the `read_accel` function in `gateway/gateway.py`.

## 3. Sensor Node platform

The ESP32 reads four sensors (KY-013, the KY-018 lid light, the KY-032 slot sensor and the KY-033 parcel-inside sensor) every 2 s and publishes them to `parcelbox/node/env`, `parcelbox/node/lid`, `parcelbox/node/slot` and `parcelbox/node/inside`. The lid, slot and parcel-inside states also go out at once when they change. The ESP32 has no actuator and subscribes to nothing.
The gateway owns the servo and reports the lock state on `parcelbox/node/lock`.

## 4. Gateway platform

The Raspberry Pi reads the MPU6050, the HC-SR04 over the parcels and the camera, and receives the lid and slot states from the ESP32.
It publishes `parcelbox/node/fill`, `parcelbox/gw/motion`, `parcelbox/gw/lid`, `parcelbox/gw/slot`, `parcelbox/gw/snapshot`, `parcelbox/gw/event` and `parcelbox/gw/approval`. It decides when the box unlocks and locks, moves the servo itself, and reports the lock state on `parcelbox/node/lock`.

## 5. Actuator

A servo motor is the lock. It is wired to the gateway (signal on GPIO18). At `LOCK_ANGLE` its arm sits under a tab on the lid, so the lid cannot open. At `UNLOCK_ANGLE` the arm swings clear.
The gateway moves it directly, with no command over MQTT, and reports the lock state on `parcelbox/node/lock`.

## 6. Camera

The camera looks down at the drop zone in front of the box. The courier lays the parcel there with the label facing up. When the KY-032 low on the front wall sees an object newly appear at the slot, the gateway takes one photo and publishes the JPEG on `parcelbox/gw/snapshot`. The next photo needs the slot to clear first.
The vision service saves every photo in `vision/captures/`. Show 2 or 3 of them.

## 7.1 Image processing with a pretrained model

EasyOCR is a pretrained deep-learning text reader. It reads Thai and English text on the shipping label.
The service removes spaces, changes the text to upper case, and checks if it contains a name from the allow list (`OWNER_KEYWORDS`).

A second pretrained pair, OpenCV's YuNet (face detection) and SFace (face recognition), checks the owner's selfie for face unlock. It compares the selfie with the owner's enrolled photos, and a cosine similarity of 0.363 or more counts as a match. On sample portraits, another photo of the same person scored 0.77 and different people scored 0.08 to 0.24.

## 7.2 AI service

Google Gemini (`gemini-2.5-flash`) gets the same photo. It returns a one-sentence caption and whether the photo shows a parcel.
The caption appears in the dashboard's vision table, so the owner knows what was delivered.

## 8. The image result changes the system

- If the OCR text contains a name from the allow list and the box is below 85 % full, the gateway drives the servo to `unlock`.
- If the text names someone else, the box stays locked and the gateway asks the owner on the phone app, with the photo. **Open box** unlocks it. **Keep locked**, or no answer within 60 s, keeps it locked (`denied_by_owner` or `approval_timeout`).
- If the photo has no readable text, the box stays locked, and the dashboard shows `denied_no_match`.
- If the owner's selfie matches the enrolled face, the gateway unlocks the box (`owner_unlocked`). Otherwise the box stays locked (`face_denied`).
- Every result is stored in InfluxDB and shown on the dashboard.

## 9.1 Quantitative evaluation

Test data: `<N>` photos from the box camera. `<n1>` labels name the owner and `<n0>` labels name someone else. They include blur, distance, dim light, and tilted labels.
Run `python vision/evaluate.py eval/images` and copy the table from `eval/out/report.md`:

| Metric | Value |
|---|---|
| Accuracy | `<...>` |
| Precision (the box opened only for the owner) | `<...>` |
| Recall (the owner's parcels that opened the box) | `<...>` |
| Mean OCR time | `<...>` ms |
| Throughput | `<...>` fps |

Precision matters most. A false unlock opens the box for someone who is not delivering to the owner, and that person can reach the parcels already inside.

A pilot run on 6 generated labels gave 66.7 % accuracy, 100 % precision, 50 % recall, and 0.21 fps on a laptop CPU. The two misses were a blurred label and a small, dark label.

## 9.2 Qualitative evaluation

Show 2 or 3 photos from `eval/out/success/` and 2 or 3 from `eval/out/failure/`, each with its OCR text from the report.
For each failure, say why it failed, for example blur, glare, a small font, or a crumpled label.

## 10. MQTT topics

| Topic | Source | Purpose |
|---|---|---|
| `parcelbox/node/env` | ESP32, KY-013 | Temperature inside the box |
| `parcelbox/node/fill` | Pi, HC-SR04 | Distance and fill level |
| `parcelbox/node/inside` | ESP32, KY-033 | Parcel inside the box: `present` and `raw`, each 0 or 1 |
| `parcelbox/node/lock` | Pi, servo | Actual lock state |
| `parcelbox/node/lid` | ESP32, KY-018 | Lid light level, open or closed |
| `parcelbox/node/slot` | ESP32, KY-032 | Object at the slot |
| `parcelbox/gw/lid` | Pi, from the node | Lid open or closed, forwarded |
| `parcelbox/gw/slot` | Pi, from the node | Object at the slot, forwarded |
| `parcelbox/gw/motion` | Pi, MPU6050 | Acceleration, tilt, theft alarm |
| `parcelbox/gw/snapshot` | Pi, camera | JPEG photo for the vision service |
| `parcelbox/gw/event` | Pi, state machine | Decisions: unlocked, locked, denied, approval requested, owner unlocked, theft alarm |
| `parcelbox/gw/approval` | Pi, state machine | A delivery waiting for the owner: photo, OCR text and countdown. Retained, so a phone that opens late still sees it |
| `parcelbox/cmd/approve` | Phone app | The owner's answer: `approve` or `deny` |
| `parcelbox/owner/face` | Android app | The owner's selfie (JPEG) for face unlock |
| `parcelbox/vision/face` | Face service | Face result: match, score and faces found |
| `parcelbox/vision/result` | Vision service | OCR text, owner match, Gemini caption, timings |

AI in the system: EasyOCR and Gemini run in the vision service, which subscribes to `parcelbox/gw/snapshot` and publishes `parcelbox/vision/result`. The face service runs YuNet and SFace on `parcelbox/owner/face` and publishes `parcelbox/vision/face`.

## 11. Server

On-premise. The message queue (Mosquitto), Telegraf, InfluxDB and Grafana run as Docker containers on the team's laptop. Mosquitto also serves the phone app and MQTT over WebSockets on port 9001.
`docker compose up -d` in `server/` starts all four from `docker-compose.yml`. The ESP32 and the Pi connect to the laptop's IP address on port 1883.

## 12. Time-series database

InfluxDB 2 stores every reading as one measurement, `parcelbox`, with the MQTT topic as a tag. The fields are the JSON values, for example `temp_c`, `fill_pct`, `present`, `tilt_deg`, `ocr_text`, and `event`.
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

- **Real-time row.** Temperature, box fill, lock, lid, parcel at the slot, parcel inside, and theft alarm.
- **History.** Temperature, fill level and tilt charts, plus a lid, slot, parcel-inside and lock timeline. Use the time picker to look back hours or days.
- **Tables.** The last 50 vision results (OCR text, match, Gemini caption, timings) and the last 50 events.
- **Phone app.** `http://LAPTOP_IP:9001` shows the same live status on the owner's phone, including the fill level and **Parcel inside**, and the approval card when a delivery waits.
- **Android app.** Real notifications for unknown names with **Allow** and **Deny**, face unlock, and status tiles for the lid, parcel inside, fill, temperature and theft alarm. The Fill tile reads **Fill · box is full** at 85 % or more.
