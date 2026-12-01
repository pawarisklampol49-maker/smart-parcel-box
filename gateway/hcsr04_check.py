"""Standalone HC-SR04 test, no MQTT or camera needed.

    python gateway/hcsr04_check.py              # echo GPIO4, trig GPIO17 (the defaults)
    python gateway/hcsr04_check.py 4 17         # custom echo and trig pins
"""
import sys
import time

from gpiozero import DistanceSensor

echo = int(sys.argv[1]) if len(sys.argv) > 1 else 4
trig = int(sys.argv[2]) if len(sys.argv) > 2 else 17

sensor = DistanceSensor(echo=echo, trigger=trig, max_distance=2.0)
print(f"HC-SR04 on trig GPIO{trig}, echo GPIO{echo}. Ctrl+C to stop.")
while True:
    try:
        print(f"{sensor.distance * 100:.1f} cm")
    except Exception as e:
        print("no echo:", e)
    time.sleep(0.5)
