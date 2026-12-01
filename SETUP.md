# Setup

How to start the Smart Parcel Box. Part 1 runs once per laptop and phone. Part 2 runs every time you start the system.
Details and fixes are in [docs/MANUAL-STEPS.md](docs/MANUAL-STEPS.md).

Replace `LAPTOP_IP` with the laptop's IP address on the phone hotspot, and the example names with the owner's names.
Run the commands from the repo folder unless a step says `cd vision`.

## Part 1. First time only

On the server laptop:

- [ ] Install Docker, git and [uv](https://docs.astral.sh/uv/getting-started/installation/).
- [ ] Create the server settings: `cp server/.env.example server/.env`.
- [ ] Open the firewall: `sudo ufw allow 1883/tcp && sudo ufw allow 3000/tcp && sudo ufw allow 9001/tcp`.
- [ ] Install the vision venv (manual section 4). It needs Python 3.12 and the CPU build of PyTorch.
- [ ] Create a Gemini API key at https://aistudio.google.com/apikey. Never put it in git.
- [ ] Enroll the owner's face: start the face service with `--enroll 5` (Part 2, step 4). The first start downloads the face models (about 38 MB).

On the owner's phone:

- [ ] Build the app on the laptop with `bash android/build.sh`.
- [ ] Copy `android/build/parcelbox.apk` to the phone and open it. Allow **Install unknown apps** when Android asks.
- [ ] Open **Parcel Box**, type `LAPTOP_IP`, and allow notifications. The app remembers the address.

On the box (the teammates who own the hardware):

- [ ] ESP32 flashed with your `config.h` (manual section 5).
- [ ] Pi set up with its venv (manual section 6).

## Part 2. Every time

1. Connect the laptop, the Pi and the ESP32 to the same phone hotspot. Check the laptop's IP:

   ```sh
   ip route get 1.1.1.1        # the number after "src"
   ```

   If it changed, put the new IP in the ESP32's `config.h` and upload again, in `MQTT_HOST` on the Pi, and in the app.

2. Start the server: Mosquitto, Telegraf, InfluxDB and Grafana.

   ```sh
   docker compose -f server/docker-compose.yml up -d
   docker compose -f server/docker-compose.yml ps        # all 4 must say running
   ```

   The dashboard is at http://localhost:3000 (`admin` / `admin`).

3. Terminal A: the vision service. It reads the label and checks the allow list.

   ```sh
   cd vision
   source .venv/bin/activate.fish        # bash or zsh: source .venv/bin/activate
   export GEMINI_API_KEY=your-key
   export OWNER_KEYWORDS="SOMCHAI,สมชาย"   # the allow list, English and Thai, comma separated
   python vision_service.py
   ```

   Wait for `connected, waiting for snapshots`.

4. Terminal B: the face service.

   ```sh
   cd vision
   source .venv/bin/activate.fish
   python face_service.py                # first time: python face_service.py --enroll 5
   ```

   Wait for `connected, waiting for selfies`. While `--enroll 5` runs, tap **Open my box** in the app 5 times. The box does not open while you enroll.

5. Phone: open **Parcel Box** and tap **Start listening**. The web version is at `http://LAPTOP_IP:9001`.

6. Box: power the ESP32 with the lid closed for 2 seconds. On the Pi:

   ```sh
   export MQTT_HOST=LAPTOP_IP
   python gateway/gateway.py              # keep the box still for 2 seconds
   ```

7. Optional: watch every message.

   ```sh
   docker compose -f server/docker-compose.yml exec mosquitto mosquitto_sub -v -t 'parcelbox/#' -T parcelbox/gw/snapshot -T parcelbox/gw/approval -T parcelbox/owner/face
   ```

## When you finish

1. Press Ctrl+C in terminals A and B, and on the Pi.
2. Stop the server. The data is kept.

   ```sh
   docker compose -f server/docker-compose.yml stop
   ```

   Do this before the laptop joins any other Wi-Fi. The server has no password, so anyone on the same network could reach it.

## Where things live

| What | Where |
|---|---|
| Allow list | `OWNER_KEYWORDS` in terminal A. In fish, `set -Ux OWNER_KEYWORDS "SOMCHAI,สมชาย"` keeps it for every new terminal |
| Owner's face photos | `vision/owner_faces/` on the laptop only. Git ignores it. Delete it and enroll again to start over |
| Face models | `vision/models/`, downloaded on the first start |
| Delivery photos | `vision/captures/` |
| Readings, events and dashboard | InfluxDB and Grafana in Docker. Wipe them with `docker compose -f server/docker-compose.yml down -v` |
