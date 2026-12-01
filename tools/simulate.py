"""
    pip install paho-mqtt
    python tools/simulate.py [--host localhost] [--seconds 0]   # 0 = run forever
"""
import argparse, json, math, random, time
import paho.mqtt.client as mqtt

STEP_SECONDS = 2
NEAR_DISTANCE_CM = (8, 18)
AWAY_DISTANCE_CM = 120.0
TINY_PARCEL_PHOTO = (
    "/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDABQODxIPDRQSEBIXFRQYHjIhHhwcHj0sLiQySUBMS0dARkVQWnNiUFVtVkVGZIhlbXd7gYKBTmCNl4x9lnN+gXz/"
    "2wBDARUXFx4aHjshITt8U0ZTfHx8fHx8fHx8fHx8fHx8fHx8fHx8fHx8fHx8fHx8fHx8fHx8fHx8fHx8fHx8fHx8fHz/wAARCAAYACADASIAAhEBAxEB/8QA"
    "HwAAAQUBAQEBAQEAAAAAAAAAAAECAwQFBgcICQoL/8QAtRAAAgEDAwIEAwUFBAQAAAF9AQIDAAQRBRIhMUEGE1FhByJxFDKBkaEII0KxwRVS0fAkM2JyggkK"
    "FhcYGRolJicoKSo0NTY3ODk6Q0RFRkdISUpTVFVWV1hZWmNkZWZnaGlqc3R1dnd4eXqDhIWGh4iJipKTlJWWl5iZmqKjpKWmp6ipqrKztLW2t7i5usLDxMXG"
    "x8jJytLT1NXW19jZ2uHi4+Tl5ufo6erx8vP09fb3+Pn6/8QAHwEAAwEBAQEBAQEBAQAAAAAAAAECAwQFBgcICQoL/8QAtREAAgECBAQDBAcFBAQAAQJ3AAEC"
    "AxEEBSExBhJBUQdhcRMiMoEIFEKRobHBCSMzUvAVYnLRChYkNOEl8RcYGRomJygpKjU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hpanN0dXZ3eHl6goOE"
    "hYaHiImKkpOUlZaXmJmaoqOkpaanqKmqsrO0tba3uLm6wsPExcbHyMnK0tPU1dbX2Nna4uPk5ebn6Onq8vP09fb3+Pn6/9oADAMBAAIRAxEAPwAoooriOsKK"
    "KKACiiigAooooA//2Q=="
)

ap = argparse.ArgumentParser()
ap.add_argument("--host", default="localhost")
ap.add_argument("--seconds", type=float, default=0)
args = ap.parse_args()

c = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2)
c.connect(args.host, 1883)
c.loop_start()
pub = lambda topic, data, retain=False: c.publish(topic, json.dumps(data), retain=retain)
event = lambda name: pub("parcelbox/gw/event", {"event": name})

box = {"near": 0, "lid": 0, "inside": 0, "locked": 0, "name_matches": True, "label_text": ""}


def someone_comes_near(): box["near"] = 1
def lid_opens(): box["lid"] = 1
def parcel_goes_in(): box["inside"] = 1


def vision_reads_label():
    box["name_matches"] = random.random() < 0.8
    box["label_text"] = "TO: SOMCHAI K. BANGKOK 10330" if box["name_matches"] else "TO: WICHAI J."
    pub("parcelbox/vision/result", {"match": int(box["name_matches"]), "is_parcel": 1, "ocr_ms": random.randint(400, 900),
                                    "ai_ms": random.randint(800, 2000), "ocr_text": box["label_text"],
                                    "caption": "A brown cardboard box with a shipping label"})


def parcel_alert_published():
    pub("parcelbox/gw/parcel", {"inside": 1, "since": int(time.time()), "ocr_text": box["label_text"],
                                "caption": "A brown cardboard box with a shipping label", "match": int(box["name_matches"]),
                                "photo": TINY_PARCEL_PHOTO}, retain=True)
    event("parcel_arrived")


def lid_closes(): box["lid"] = 0
def someone_leaves(): box["near"] = 0


def box_locks():
    box["locked"] = 1
    event("locked")


def owner_unlocks_with_face():
    box["locked"] = 0
    event("owner_unlocked")


def parcel_taken_out():
    box["inside"] = 0
    pub("parcelbox/gw/parcel", {"inside": 0}, retain=True)
    event("emptied")


CYCLE = {
    2: someone_comes_near, 4: lid_opens, 5: parcel_goes_in, 6: vision_reads_label, 7: parcel_alert_published,
    9: lid_closes, 10: someone_leaves, 12: box_locks,
    28: someone_comes_near, 29: owner_unlocks_with_face, 30: lid_opens, 31: parcel_taken_out, 33: lid_closes, 34: someone_leaves,
}
STEPS_PER_CYCLE = 40

start, temp, step = time.time(), 30.0, 0
while not args.seconds or time.time() - start < args.seconds:
    CYCLE.get(step % STEPS_PER_CYCLE, lambda: None)()
    temp += random.uniform(-0.3, 0.3)
    pub("parcelbox/node/env", {"temp_c": round(temp, 2)})
    pub("parcelbox/node/tracking", {"present": box["inside"], "raw": 1 - box["inside"]})
    tilt = abs(random.gauss(0, 1.5)) + (25 if step % 60 == 45 else 0)
    pub("parcelbox/gw/motion", {"ax": 0.0, "ay": round(math.sin(math.radians(tilt)), 3), "az": round(math.cos(math.radians(tilt)), 3),
                                "tilt_deg": round(tilt, 1), "alarm": int(tilt > 15)})
    if tilt > 15:
        event("theft_alarm")
    distance = random.uniform(*NEAR_DISTANCE_CM) if box["near"] else random.uniform(AWAY_DISTANCE_CM, AWAY_DISTANCE_CM + 30)
    pub("parcelbox/gw/slot", {"present": box["near"], "distance_cm": round(distance, 1)})
    pub("parcelbox/node/lock", {"locked": box["locked"]})
    pub("parcelbox/gw/lid", {"open": box["lid"]})
    step += 1
    time.sleep(STEP_SECONDS)
