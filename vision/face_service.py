import argparse, json, os, sys, time
import paho.mqtt.client as mqtt
import face

parser = argparse.ArgumentParser()
parser.add_argument("--enroll", type=int, default=0, metavar="N")
enroll_left = parser.parse_args().enroll

face.OWNER_FACES.mkdir(exist_ok=True)
models = face.FaceModels()
owners = models.load_owner()
if not owners and not enroll_left:
    sys.exit(
        f"No usable face in {face.OWNER_FACES}. Run: python vision/face_service.py --enroll 5 "
        "and tap 'Open my box' in the app 5 times."
    )
print(f"{len(owners)} owner photos loaded, threshold {face.THRESHOLD}", flush=True)


def on_enroll(client, userdata, msg):
    global enroll_left, owners
    _, faces = models.embed(msg.payload)
    if faces != 1:
        print(f"not enrolled: {faces} faces in the photo, need exactly 1", flush=True)
        return
    stamp = time.strftime("%Y%m%d-%H%M%S")
    (face.OWNER_FACES / f"{stamp}-{enroll_left}.jpg").write_bytes(msg.payload)
    enroll_left -= 1
    owners = models.load_owner()
    print(f"enrolled, {enroll_left} left, {len(owners)} owner photos", flush=True)
    if not enroll_left:
        client.on_message = on_check
        print("enrollment done, checking faces now", flush=True)


def on_check(client, userdata, msg):
    start = time.monotonic()
    embedding, faces = models.embed(msg.payload)
    matched, score = face.best_match(embedding, owners) if embedding is not None else (False, 0.0)
    ms = int((time.monotonic() - start) * 1000)
    client.publish(
        "parcelbox/vision/face",
        json.dumps({"match": int(matched), "score": round(score, 3), "faces": faces, "ms": ms}),
        qos=1,
    )
    print(f"faces={faces} score={score:.3f} match={int(matched)} {ms} ms", flush=True)


def on_connect(client, userdata, flags, reason, props):
    client.subscribe("parcelbox/owner/face", 1)
    print("connected, waiting for selfies", flush=True)


c = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2)
c.on_connect = on_connect
c.on_message = on_enroll if enroll_left else on_check
c.connect(os.environ.get("MQTT_HOST", "localhost"), 1883)
c.loop_forever()
