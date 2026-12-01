# Smart Parcel Box

A parcel box that stays open while it is empty, locks itself once a parcel is inside and the lid is closed, and opens again only for the owner's face. A camera inside reads the name on the label and sends the owner a **Parcel arrived** alert. The box also warns the owner if someone tilts or lifts it.
Term project for 2110575 IoT Systems and Digital Solutions (2026/1).

![System architecture](docs/architecture.png)

| Part | Folder | Runs on |
|---|---|---|
| Sensor Node: temperature, lid light, parcel-inside sensor | `firmware/sensor_node` | ESP32-S3 |
| Gateway: ultrasonic (someone nearby), tilt (I2C), camera inside the box, servo lock, lock state machine | `gateway` | Raspberry Pi |
| MQTT broker, Telegraf, InfluxDB, Grafana | `server` | Laptop (Docker) |
| OCR name reading with the allow-list mark, Gemini caption, face unlock, evaluation | `vision` | Laptop (Python 3.12) |
| Fake sensor data for the dashboard | `tools/simulate.py` | Laptop |

The MQTT topic contract is in [issue #1](https://github.com/pawarisklampol49-maker/smart-parcel-box/issues/1).

## Run it

Follow [docs/MANUAL-STEPS.md](docs/MANUAL-STEPS.md). It covers wiring, flashing, setup, testing, evaluation, and the demo.
To start the whole system, first time or every time, follow [SETUP.md](SETUP.md).
To see the dashboard without hardware:

```sh
cd server && cp .env.example .env && docker compose up -d && cd ..
uv run --with paho-mqtt python tools/simulate.py
```

Then open http://localhost:3000 and log in as `admin` / `admin`. The phone app is at http://localhost:9001. The Android app builds with `bash android/build.sh` (manual, section 3).
