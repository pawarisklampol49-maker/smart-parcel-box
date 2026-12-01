from logic import (
    Announce, Capture, Clear, Command, Config, Event, Face, Lid, Machine, Motion, Parcel, Slot, Tick, Vision,
    is_alarm, slot_present, step, tilt_deg,
)

CFG = Config(relock_seconds=30, vision_timeout=20, lid_closed_seconds=3, capture_delay=1.5, empty_seconds=3)
LOCK = [Command("lock"), Event("locked")]


def feed(m, *timed_events):
    actions = []
    for now, event in timed_events:
        m, out = step(m, event, now, CFG)
        actions += out
    return m, actions


def lock_changes(actions):
    return [a for a in actions if isinstance(a, Command) or a in (Event("locked"), Event("unlocked"))]


def empty_box():
    """Started, first reading empty, lid closed: unlocked and waiting for a courier."""
    m, _ = feed(Machine(), (0, Lid(False)), (0, Parcel(False)))
    return m


def delivered():
    """Courier opened the lid at 10, put the parcel in at 11, closed the lid at 12."""
    m, _ = feed(empty_box(), (10, Lid(True)), (11, Parcel(True)), (12, Lid(False)))
    return m


def locked_with_parcel():
    m, actions = feed(delivered(), (12.5, Tick()), (13, Vision(True, "TO: OWNER")), (15, Tick()))
    assert lock_changes(actions) == LOCK
    return m


def test_start_then_first_reading_empty_unlocks():
    _, actions = feed(Machine(), (0, Lid(False)), (1, Tick()), (2, Parcel(False)))
    assert actions == [Command("unlock"), Event("unlocked")]


def test_start_then_first_reading_parcel_inside_lid_closed_stays_locked():
    m, actions = feed(Machine(), (0, Lid(False)), (0, Parcel(True)), (10, Tick()), (100, Tick()))
    assert actions == []
    _, actions = feed(m, (101, Face(True)))
    assert actions == [Command("unlock"), Event("owner_unlocked")]


def test_parcel_in_and_lid_closed_3s_locks():
    m, actions = feed(delivered(), (14.9, Tick()))
    assert lock_changes(actions) == []
    _, actions = feed(m, (15, Tick()))
    assert actions == LOCK


def test_lid_closed_on_an_empty_box_does_not_lock():
    _, actions = feed(empty_box(), (10, Lid(True)), (11, Lid(False)), (100, Tick()))
    assert actions == []


def test_short_lid_close_under_3s_does_not_lock():
    m, actions = feed(delivered(), (14, Lid(True)), (16, Tick()))
    assert lock_changes(actions) == []
    _, actions = feed(m, (17, Lid(False)), (18, Lid(False)), (19.9, Tick()), (20, Tick()))
    assert lock_changes(actions) == LOCK


def test_face_match_unlocks_only_from_locked():
    _, actions = feed(locked_with_parcel(), (20, Face(True)))
    assert actions == [Command("unlock"), Event("owner_unlocked")]
    _, actions = feed(empty_box(), (20, Face(True)), (21, Face(False)))
    assert actions == []
    _, actions = feed(locked_with_parcel(), (20, Face(True)), (21, Face(True)), (22, Face(False)))
    assert actions == [Command("unlock"), Event("owner_unlocked")]


def test_face_not_matching_keeps_the_box_locked():
    m, actions = feed(locked_with_parcel(), (20, Face(False)), (100, Tick()))
    assert actions == [Event("face_denied")]
    _, actions = feed(m, (101, Face(True)))
    assert actions == [Command("unlock"), Event("owner_unlocked")]


def test_relock_after_30s_when_the_lid_never_opens():
    m, _ = feed(locked_with_parcel(), (20, Face(True)))
    m, actions = feed(m, (49.9, Tick()))
    assert actions == []
    _, actions = feed(m, (50, Tick()))
    assert actions == LOCK


def test_owner_takes_the_parcel_out_and_closes_stays_unlocked_and_emits_emptied():
    m, _ = feed(locked_with_parcel(), (20, Face(True)))
    m, actions = feed(m, (21, Lid(True)), (22, Parcel(False)), (24.9, Tick()))
    assert actions == []
    m, actions = feed(m, (25, Tick()))
    assert actions == [Clear(), Event("emptied")]
    _, actions = feed(m, (26, Lid(False)), (100, Tick()))
    assert actions == []


def test_owner_opens_and_closes_with_the_parcel_still_inside_locks_again():
    m, _ = feed(locked_with_parcel(), (20, Face(True)))
    m, actions = feed(m, (21, Lid(True)), (22, Lid(False)), (24.9, Tick()))
    assert actions == []
    _, actions = feed(m, (25, Tick()))
    assert actions == LOCK


def test_parcel_reading_that_drops_while_locked_is_ignored():
    m, actions = feed(locked_with_parcel(), (20, Parcel(False)), (22, Parcel(True)), (60, Tick()))
    assert actions == []
    _, actions = feed(m, (61, Face(True)))
    assert actions == [Command("unlock"), Event("owner_unlocked")]


def test_photo_once_per_arrival_capture_delay_after_the_reading_rises():
    m, actions = feed(empty_box(), (10, Lid(True)), (11, Parcel(True)), (12.4, Tick()))
    assert actions == []
    m, actions = feed(m, (12.5, Tick()), (13, Parcel(True)), (14, Tick()), (15, Parcel(True)), (16, Tick()))
    assert actions == [Capture()]
    m, actions = feed(m, (17, Parcel(False)), (18, Parcel(True)), (19.4, Tick()), (19.5, Tick()))
    assert Capture() not in actions
    m, _ = feed(m, (20, Parcel(False)), (23, Tick()))
    _, actions = feed(m, (24, Parcel(True)), (25.5, Tick()))
    assert actions == [Capture()]


def test_no_photo_if_the_parcel_left_before_the_capture_delay():
    _, actions = feed(empty_box(), (10, Lid(True)), (11, Parcel(True)), (12, Parcel(False)), (13, Tick()), (40, Tick()))
    assert Capture() not in actions


def test_first_reading_at_start_is_not_an_arrival():
    _, actions = feed(Machine(), (0, Lid(False)), (0, Parcel(True)), (2, Parcel(True)), (60, Tick()))
    assert Capture() not in actions


def test_alert_carries_the_vision_result():
    m, actions = feed(delivered(), (12.5, Tick()), (13, Vision(True, "TO: OWNER", "a brown box")))
    assert actions == [Capture(), Announce(True, "TO: OWNER", "a brown box"), Event("parcel_arrived")]
    _, actions = feed(m, (14, Vision(False, "TO: SOMEONE")))
    assert actions == []


def test_vision_timeout_still_alerts_with_empty_text():
    m, _ = feed(delivered(), (12.5, Tick()))
    m, actions = feed(m, (32.4, Tick()))
    assert Event("vision_timeout") not in actions
    m, actions = feed(m, (32.5, Tick()))
    assert actions == [Event("vision_timeout"), Announce(False, "", ""), Event("parcel_arrived")]
    _, actions = feed(m, (33, Vision(True, "TO: OWNER")), (60, Tick()))
    assert actions == []


def test_box_can_lock_before_ocr_answers():
    m, actions = feed(delivered(), (12.5, Tick()), (15, Tick()))
    assert actions == [Capture(), *LOCK]
    _, actions = feed(m, (16, Vision(False, "TO: SOMEONE", "")))
    assert actions == [Announce(False, "TO: SOMEONE", ""), Event("parcel_arrived")]


def test_parcel_announced_while_the_lid_is_still_open():
    _, actions = feed(empty_box(), (10, Lid(True)), (11, Parcel(True)), (12.5, Tick()), (13, Vision(True, "TO: OWNER")))
    assert actions == [Capture(), Announce(True, "TO: OWNER", ""), Event("parcel_arrived")]


def test_alert_clears_when_the_parcel_is_taken_out():
    m, _ = feed(locked_with_parcel(), (20, Face(True)), (21, Lid(True)))
    _, actions = feed(m, (22, Parcel(False)), (25, Tick()))
    assert actions == [Clear(), Event("emptied")]


def test_vision_with_no_photo_pending_is_ignored():
    _, actions = feed(empty_box(), (1, Vision(True, "TO: OWNER")))
    assert actions == []
    _, actions = feed(delivered(), (12, Vision(True, "TO: OWNER")))
    assert actions == []


def test_ultrasonic_never_causes_a_photo_or_a_lock_change():
    _, actions = feed(Machine(), (0, Slot(True)), (1, Slot(False)), (2, Slot(True)), (3, Tick()), (10, Tick()))
    assert actions == []
    _, actions = feed(empty_box(), (5, Slot(True)), (10, Tick()), (11, Slot(False)), (20, Tick()))
    assert actions == []
    script = [(10, Lid(True)), (11, Parcel(True)), (12.5, Tick()), (13, Lid(False)), (16, Tick()), (17, Tick())]
    with_slot = [(10, Slot(True)), (10, Lid(True)), (11, Parcel(True)), (11.5, Slot(False)), (12, Slot(True)),
                 (12.5, Tick()), (13, Lid(False)), (14, Slot(False)), (15, Slot(True)), (16, Tick()), (17, Tick())]
    _, plain = feed(empty_box(), *script)
    _, slotted = feed(empty_box(), *with_slot)
    assert plain == [Capture(), *LOCK]
    assert slotted == plain


def test_theft_alarm_fires_once_per_rising_edge():
    _, actions = feed(
        Machine(), (1, Motion(False)), (2, Motion(True)), (3, Motion(True)), (4, Motion(False)), (5, Motion(True))
    )
    assert actions == [Event("theft_alarm"), Event("theft_alarm")]


def test_theft_alarm_does_not_change_the_lock():
    m, actions = feed(empty_box(), (3, Motion(True)), (100, Tick()))
    assert actions == [Event("theft_alarm")]
    m, actions = feed(locked_with_parcel(), (20, Motion(True)), (100, Tick()))
    assert actions == [Event("theft_alarm")]


def test_tilt_deg_known_vectors():
    assert tilt_deg((0, 0, 1), (0, 0, 1)) == 0
    assert abs(tilt_deg((0, 0, 1), (0, 1, 0)) - 90) < 1e-9
    assert abs(tilt_deg((1, 0, 1), (0, 0, 1)) - 45) < 1e-9
    assert abs(tilt_deg((0, 0, -1), (0, 0, 1)) - 180) < 1e-9


def test_tilt_deg_of_a_dead_sensor_is_zero_not_an_error():
    assert tilt_deg((0, 0, 0), (0, 0, 1)) == 0


REST = (0.0, 0.0, 1.0)


def test_no_alarm_at_rest_or_small_nudge():
    assert not is_alarm((0.0, 0.0, 1.0), REST, CFG)
    assert not is_alarm((0.1, 0.0, 1.0), REST, CFG)


def test_alarm_when_box_tilts():
    assert is_alarm((0.5, 0.0, 0.87), REST, CFG)


def test_alarm_when_box_is_lifted():
    assert is_alarm((0.0, 0.0, 1.5), REST, CFG)


def test_alarm_when_box_is_dropped():
    assert is_alarm((0.0, 0.0, 0.5), REST, CFG)


def test_someone_close_is_present():
    assert slot_present(12, False, CFG)
    assert slot_present(20, False, CFG)


def test_nothing_in_front_is_absent():
    assert not slot_present(70, True, CFG)
    assert not slot_present(30, True, CFG)


def test_hovering_between_the_thresholds_keeps_the_last_answer():
    for cm in (20.1, 25, 29.9):
        assert slot_present(cm, True, CFG)
        assert not slot_present(cm, False, CFG)


def test_no_echo_keeps_the_last_answer():
    assert slot_present(None, True, CFG)
    assert not slot_present(None, False, CFG)


def test_sensor_flicker_while_ocr_runs_still_alerts_not_on_the_list():
    m, actions = feed(delivered(), (12.5, Tick()))
    assert actions == [Capture()]
    m, actions = feed(m, (14, Parcel(False)), (14.3, Parcel(True)), (16, Parcel(False)), (16.2, Parcel(True)), (17, Tick()))
    assert Event("emptied") not in actions and Capture() not in actions
    _, actions = feed(m, (20, Vision(False, "TO: SOMEONE ELSE")))
    assert actions == [Announce(False, "TO: SOMEONE ELSE", ""), Event("parcel_arrived")]


def test_sensor_flicker_is_not_a_new_arrival():
    m, _ = feed(delivered(), (12.5, Tick()), (13, Vision(True, "TO: OWNER")))
    _, actions = feed(m, (14, Parcel(False)), (14.5, Parcel(True)), (15, Tick()), (16, Tick()))
    assert Capture() not in actions and Event("emptied") not in actions


def test_box_does_not_lock_while_the_sensor_says_empty():
    m, actions = feed(empty_box(), (10, Lid(True)), (11, Parcel(True)), (11.5, Tick()), (12, Lid(False)), (13, Parcel(False)), (15, Tick()))
    assert lock_changes(actions) == []
    _, actions = feed(m, (16, Tick()), (100, Tick()))
    assert lock_changes(actions) == [] and Event("emptied") in actions
