"""Standalone servo test on the Pi, no MQTT needed.

    python gateway/servo_check.py              # GPIO18, lock 90°, unlock 0°
    python gateway/servo_check.py 18 90 0      # custom pin and angles

Wiring:
    servo signal (orange/yellow) -> GPIO18 (physical pin 12)
    servo + (red)                -> external 5 V supply  (Pi pin 2 only for a small
                                    SG90; a stall there can reset the Pi)
    servo - (brown/black)        -> GND shared by the servo supply AND the Pi
"""
import sys
import time

from gpiozero import AngularServo

pin = int(sys.argv[1]) if len(sys.argv) > 1 else 18
lock_angle = int(sys.argv[2]) if len(sys.argv) > 2 else 90
unlock_angle = int(sys.argv[3]) if len(sys.argv) > 3 else 0

servo = AngularServo(pin, min_angle=0, max_angle=180)
print(f"Servo on GPIO{pin}. Sweeping lock ({lock_angle}°) <-> unlock ({unlock_angle}°). Ctrl+C to stop.")
try:
    while True:
        servo.angle = lock_angle
        print(f"locked ({lock_angle}°)")
        time.sleep(2)
        servo.angle = unlock_angle
        print(f"unlocked ({unlock_angle}°)")
        time.sleep(2)
except KeyboardInterrupt:
    servo.angle = lock_angle
    print("stopped; servo set to the lock angle")
