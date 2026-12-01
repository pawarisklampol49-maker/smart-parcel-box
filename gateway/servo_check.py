"""Standalone servo test on the Pi, no MQTT needed.

    python gateway/servo_check.py sweep        # travel test: 0 -> 180 -> 0 in 10° steps
    python gateway/servo_check.py              # latch test: 90 <-> 0
    python gateway/servo_check.py 18 100 20    # latch test with a custom pin and angles

Wiring:
    servo signal (orange/yellow) -> GPIO18 (physical pin 12)
    servo + (red)                -> external 5 V supply  (Pi pin 2 only for a small
                                    SG90; a stall there can reset the Pi)
    servo - (brown/black)        -> GND shared by the servo supply AND the Pi

Pulse widths are 500–2400 µs (the SG90 spec), so the 0–180° commands reach the full
physical travel. A brief buzz at exactly 0° or 180° means the arm is against its
mechanical stop — normal during this test; use in-between angles for the latch.
"""
import sys
import time

from gpiozero import AngularServo

args = sys.argv[1:]
if args and args[0] == "sweep":
    pin = int(args[1]) if len(args) > 1 else 18
    sweep = True
    lock_angle, unlock_angle = 90, 0
else:
    pin = int(args[0]) if args else 18
    lock_angle = int(args[1]) if len(args) > 1 else 90
    unlock_angle = int(args[2]) if len(args) > 2 else 0
    sweep = False

# SG90 travel is 500-2400 us, wider than gpiozero's 1000-2000 us default.
servo = AngularServo(pin, min_angle=0, max_angle=180, min_pulse_width=0.5 / 1000, max_pulse_width=2.5 / 1000)

try:
    if sweep:
        print(f"Servo on GPIO{pin}. Full travel test: 0 -> 180 -> 0, Ctrl+C to stop.")
        while True:
            for angle in list(range(0, 181, 10)) + list(range(170, -1, -10)):
                servo.angle = angle
                print(f"{angle}°")
                time.sleep(0.3)
    else:
        print(f"Servo on GPIO{pin}. Sweeping lock ({lock_angle}°) <-> unlock ({unlock_angle}°). Ctrl+C to stop.")
        while True:
            servo.angle = lock_angle
            print(f"locked ({lock_angle}°)")
            time.sleep(2)
            servo.angle = unlock_angle
            print(f"unlocked ({unlock_angle}°)")
            time.sleep(2)
except KeyboardInterrupt:
    servo.angle = 90
    print("stopped; servo centred")
