import math
from dataclasses import dataclass, replace
from typing import Literal


@dataclass(frozen=True)
class Config:
    slot_near_cm: float = 20
    slot_far_cm: float = 30
    relock_seconds: float = 30
    vision_timeout: float = 20
    tilt_alarm_deg: float = 15
    accel_alarm_g: float = 0.35
    lid_closed_seconds: float = 3
    capture_delay: float = 0
    empty_seconds: float = 3


@dataclass(frozen=True)
class Starting:
    """Locked until the first parcel reading says whether the box is empty."""


@dataclass(frozen=True)
class Locked:
    pass


@dataclass(frozen=True)
class OwnerWindow:
    """Unlocked by the owner's face; the lid has not opened yet."""
    since: float


@dataclass(frozen=True)
class Unlocked:
    pass


LockState = Starting | Locked | OwnerWindow | Unlocked


@dataclass(frozen=True)
class Quiet:
    pass


@dataclass(frozen=True)
class Settling:
    since: float


@dataclass(frozen=True)
class AwaitingVision:
    since: float


AlertState = Quiet | Settling | AwaitingVision


@dataclass(frozen=True)
class Machine:
    lock: LockState = Starting()
    alert: AlertState = Quiet()  # runs beside the lock: a parcel is announced whether or not the box has locked
    parcel: bool = False
    empty_since: float | None = None  # the KY-033 flickers, so a parcel is gone only after empty_seconds of empty readings
    lid_closed_since: float | None = None  # None while open or not reported yet
    slot_present: bool = False
    alarm: bool = False


@dataclass(frozen=True)
class Parcel:
    inside: bool


@dataclass(frozen=True)
class Lid:
    open: bool


@dataclass(frozen=True)
class Slot:
    present: bool


@dataclass(frozen=True)
class Motion:
    alarm: bool


@dataclass(frozen=True)
class Vision:
    match: bool
    text: str = ""
    caption: str = ""


@dataclass(frozen=True)
class Face:
    match: bool


@dataclass(frozen=True)
class Tick:
    pass


Input = Parcel | Lid | Slot | Motion | Vision | Face | Tick


@dataclass(frozen=True)
class Capture:
    pass


@dataclass(frozen=True)
class Command:
    name: Literal["lock", "unlock"]


@dataclass(frozen=True)
class Announce:
    match: bool
    text: str
    caption: str


@dataclass(frozen=True)
class Clear:
    pass


@dataclass(frozen=True)
class Event:
    name: Literal[
        "parcel_arrived", "vision_timeout", "locked", "owner_unlocked", "face_denied", "unlocked", "emptied",
        "theft_alarm",
    ]


Action = Capture | Command | Announce | Clear | Event


def step(m: Machine, event: Input, now: float, cfg: Config) -> tuple[Machine, list[Action]]:
    match event:
        case Motion(alarm):
            rising = alarm and not m.alarm
            return replace(m, alarm=alarm), [Event("theft_alarm")] if rising else []
        case Slot(present):
            return replace(m, slot_present=present), []
        case Lid(open=True):
            lock = Unlocked() if isinstance(m.lock, OwnerWindow) else m.lock
            return replace(m, lid_closed_since=None, lock=lock), []
        case Lid(open=False) if m.lid_closed_since is None:
            return replace(m, lid_closed_since=now), []
        case Face(match=matched) if isinstance(m.lock, Locked):
            if not matched:
                return m, [Event("face_denied")]
            return replace(m, lock=OwnerWindow(now)), [Command("unlock"), Event("owner_unlocked")]
        case Parcel(inside) if isinstance(m.lock, Starting):
            if inside:
                return replace(m, lock=Locked(), parcel=True), []
            return replace(m, lock=Unlocked()), [Command("unlock"), Event("unlocked")]
        case Parcel(True) if not isinstance(m.lock, Locked):
            if m.parcel:
                return replace(m, empty_since=None), []
            return replace(m, parcel=True, empty_since=None, alert=Settling(now)), []
        case Parcel(False) if not isinstance(m.lock, Locked) and m.parcel and m.empty_since is None:
            return replace(m, empty_since=now), []
        case Vision(match=matched, text=text, caption=caption) if isinstance(m.alert, AwaitingVision):
            return replace(m, alert=Quiet()), [Announce(matched, text, caption), Event("parcel_arrived")]
        case Tick():
            alert, lock, actions = m.alert, m.lock, []
            if m.empty_since is not None and now - m.empty_since >= cfg.empty_seconds and not isinstance(lock, Locked):
                emptied = replace(m, parcel=False, empty_since=None, alert=Quiet(), lock=Unlocked())
                return emptied, [Clear(), Event("emptied")]
            if isinstance(alert, Settling) and m.empty_since is None and now - alert.since >= cfg.capture_delay:
                alert, actions = AwaitingVision(now), [Capture()]
            elif isinstance(alert, AwaitingVision) and now - alert.since >= cfg.vision_timeout:
                alert = Quiet()
                actions = [Event("vision_timeout"), Announce(False, "", ""), Event("parcel_arrived")]
            held = m.lid_closed_since is not None and now - m.lid_closed_since >= cfg.lid_closed_seconds
            if (isinstance(lock, Unlocked) and m.parcel and m.empty_since is None and held) or (
                isinstance(lock, OwnerWindow) and now - lock.since >= cfg.relock_seconds
            ):
                lock, actions = Locked(), actions + [Command("lock"), Event("locked")]
            empty_since = None if isinstance(lock, Locked) else m.empty_since
            return replace(m, alert=alert, lock=lock, empty_since=empty_since), actions
    return m, []


Vec = tuple[float, float, float]


def _norm(v: Vec) -> float:
    return math.sqrt(sum(c * c for c in v))


def tilt_deg(accel: Vec, baseline: Vec) -> float:
    na, nb = _norm(accel), _norm(baseline)
    if na == 0 or nb == 0:
        return 0.0
    cos = sum(a * b for a, b in zip(accel, baseline)) / (na * nb)
    return math.degrees(math.acos(max(-1.0, min(1.0, cos))))


def is_alarm(accel: Vec, baseline: Vec, cfg: Config) -> bool:
    return (
        tilt_deg(accel, baseline) > cfg.tilt_alarm_deg
        or abs(_norm(accel) - 1.0) > cfg.accel_alarm_g
    )


def slot_present(cm: float | None, was_present: bool, cfg: Config) -> bool:
    """cm is None when the read failed."""
    if cm is None or cfg.slot_near_cm < cm < cfg.slot_far_cm:
        return was_present
    return cm <= cfg.slot_near_cm
