import math
from dataclasses import dataclass, replace
from typing import Literal


@dataclass(frozen=True)
class Config:
    full_pct: float = 85
    relock_seconds: float = 30
    vision_timeout: float = 20
    tilt_alarm_deg: float = 15
    accel_alarm_g: float = 0.35
    lid_closed_seconds: float = 3
    approval_timeout: float = 60


@dataclass(frozen=True)
class Idle:
    pass


@dataclass(frozen=True)
class AwaitingVision:
    since: float


@dataclass(frozen=True)
class Unlocked:
    since: float
    lid_opened: bool
    closed_since: float | None = None


@dataclass(frozen=True)
class AwaitingApproval:
    since: float


State = Idle | AwaitingVision | AwaitingApproval | Unlocked


@dataclass(frozen=True)
class Machine:
    state: State = Idle()
    fill_pct: float = 0
    slot_present: bool = False
    alarm: bool = False


@dataclass(frozen=True)
class Slot:
    present: bool


@dataclass(frozen=True)
class Fill:
    pct: float


@dataclass(frozen=True)
class Lid:
    open: bool


@dataclass(frozen=True)
class Motion:
    alarm: bool


@dataclass(frozen=True)
class Vision:
    match: bool
    text: str = ""


@dataclass(frozen=True)
class Face:
    match: bool


@dataclass(frozen=True)
class Owner:
    approve: bool


@dataclass(frozen=True)
class Tick:
    pass


Input = Slot | Fill | Lid | Motion | Vision | Face | Owner | Tick


@dataclass(frozen=True)
class Capture:
    pass


@dataclass(frozen=True)
class Command:
    name: Literal["lock", "unlock"]


@dataclass(frozen=True)
class Event:
    name: Literal[
        "unlocked", "locked", "denied_no_match", "denied_full", "theft_alarm", "vision_timeout",
        "approval_requested", "denied_by_owner", "approval_timeout", "owner_unlocked", "face_denied",
    ]


@dataclass(frozen=True)
class Approval:
    pending: bool
    result: Literal["", "approved", "denied", "timeout", "full"] = ""


Action = Capture | Command | Event | Approval


def step(m: Machine, event: Input, now: float, cfg: Config) -> tuple[Machine, list[Action]]:
    state = m.state
    match event:
        case Fill(pct):
            return replace(m, fill_pct=pct), []
        case Motion(alarm):
            rising = alarm and not m.alarm
            return replace(m, alarm=alarm), [Event("theft_alarm")] if rising else []
        case Slot(present):
            rising = present and not m.slot_present
            if rising and isinstance(state, Idle):
                return replace(m, slot_present=present, state=AwaitingVision(now)), [Capture()]
            return replace(m, slot_present=present), []
        case Vision(match=matched, text=text) if isinstance(state, AwaitingVision):
            if not matched:
                if text.strip():
                    return (
                        replace(m, state=AwaitingApproval(now)),
                        [Approval(True), Event("approval_requested")],
                    )
                return replace(m, state=Idle()), [Event("denied_no_match")]
            if m.fill_pct >= cfg.full_pct:
                return replace(m, state=Idle()), [Event("denied_full")]
            return (
                replace(m, state=Unlocked(now, lid_opened=False)),
                [Command("unlock"), Event("unlocked")],
            )
        case Face(match=matched) if isinstance(state, Idle):
            if not matched:
                return m, [Event("face_denied")]
            return (
                replace(m, state=Unlocked(now, lid_opened=False)),
                [Command("unlock"), Event("owner_unlocked")],
            )
        case Owner(approve=approved) if isinstance(state, AwaitingApproval):
            if not approved:
                return replace(m, state=Idle()), [Approval(False, "denied"), Event("denied_by_owner")]
            if m.fill_pct >= cfg.full_pct:
                return replace(m, state=Idle()), [Approval(False, "full"), Event("denied_full")]
            return (
                replace(m, state=Unlocked(now, lid_opened=False)),
                [Approval(False, "approved"), Command("unlock"), Event("unlocked")],
            )
        case Lid(open=lid_open) if isinstance(state, Unlocked):
            if lid_open:
                return replace(m, state=replace(state, lid_opened=True, closed_since=None)), []
            if state.lid_opened and state.closed_since is None:
                return replace(m, state=replace(state, closed_since=now)), []
        case Tick():
            if isinstance(state, AwaitingVision) and now - state.since >= cfg.vision_timeout:
                return replace(m, state=Idle()), [Event("vision_timeout")]
            if isinstance(state, AwaitingApproval) and now - state.since >= cfg.approval_timeout:
                return replace(m, state=Idle()), [Approval(False, "timeout"), Event("approval_timeout")]
            if isinstance(state, Unlocked):
                held = state.closed_since is not None and now - state.closed_since >= cfg.lid_closed_seconds
                relock = not state.lid_opened and now - state.since >= cfg.relock_seconds
                if held or relock:
                    return replace(m, state=Idle()), [Command("lock"), Event("locked")]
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
