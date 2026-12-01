from logic import (
    Approval, AwaitingApproval, AwaitingVision, Capture, Command, Config, Event, Face, Fill, Idle, Lid, Machine, Motion,
    Owner, Slot, Tick, Unlocked, Vision, is_alarm, step, tilt_deg,
)

CFG = Config(full_pct=85, relock_seconds=30, vision_timeout=20, lid_closed_seconds=3)


def feed(m, *timed_events):
    actions = []
    for now, event in timed_events:
        m, out = step(m, event, now, CFG)
        actions += out
    return m, actions


def awaiting(fill=0.0):
    m, _ = feed(Machine(), (0, Fill(fill)), (1, Slot(True)))
    return m


def asking(fill=0.0):
    m, _ = feed(awaiting(fill), (2, Vision(False, "TO: SOMEONE")))
    return m


def unlocked():
    m, _ = feed(awaiting(), (2, Vision(True)))
    return m


def test_slot_rising_edge_captures_and_waits_for_vision():
    m, actions = feed(Machine(), (1, Slot(True)))
    assert actions == [Capture()]
    assert m.state == AwaitingVision(since=1)


def test_held_slot_does_not_capture_again():
    m, actions = feed(awaiting(), (3, Slot(True)), (4, Vision(False)), (5, Slot(True)), (6, Tick()))
    assert actions == [Event("denied_no_match")]
    assert isinstance(m.state, Idle)


def test_slot_released_and_presented_again_captures_again():
    _, actions = feed(awaiting(), (3, Vision(False)), (4, Slot(False)), (5, Slot(True)))
    assert actions == [Event("denied_no_match"), Capture()]


def test_match_and_not_full_unlocks():
    m, actions = feed(awaiting(fill=40), (2, Vision(True)))
    assert actions == [Command("unlock"), Event("unlocked")]
    assert m.state == Unlocked(since=2, lid_opened=False)


def test_no_match_denies_and_stays_locked():
    m, actions = feed(awaiting(), (2, Vision(False)))
    assert actions == [Event("denied_no_match")]
    assert isinstance(m.state, Idle)


def test_full_box_denies_even_on_match():
    m, actions = feed(awaiting(fill=90), (2, Vision(True)))
    assert actions == [Event("denied_full")]
    assert isinstance(m.state, Idle)


def test_exactly_full_threshold_denies():
    _, actions = feed(awaiting(fill=85), (2, Vision(True)))
    assert actions == [Event("denied_full")]


def test_fill_update_while_waiting_applies_to_the_decision():
    _, actions = feed(awaiting(fill=10), (1.5, Fill(95)), (2, Vision(True)))
    assert actions == [Event("denied_full")]


def test_lid_open_then_closed_for_the_hold_locks_on_next_tick():
    m, actions = feed(unlocked(), (3, Lid(True)), (4, Lid(False)), (6.9, Tick()))
    assert actions == []
    m, actions = feed(m, (7, Tick()))
    assert actions == [Command("lock"), Event("locked")]
    assert isinstance(m.state, Idle)


def test_lid_closed_briefly_then_reopened_does_not_lock():
    m, actions = feed(unlocked(), (3, Lid(True)), (4, Lid(False)), (5, Lid(True)), (8, Tick()))
    assert actions == []
    assert not isinstance(m.state, Idle)


def test_repeated_closed_readings_do_not_push_the_lock_later():
    _, actions = feed(
        unlocked(), (3, Lid(True)), (4, Lid(False)), (5, Lid(False)), (6, Lid(False)), (7, Tick())
    )
    assert actions == [Command("lock"), Event("locked")]


def test_unlocked_box_stays_unlocked_while_lid_is_open_past_relock_time():
    m, actions = feed(unlocked(), (3, Lid(True)), (100, Tick()))
    assert actions == []
    assert m.state == Unlocked(since=2, lid_opened=True)


def test_lid_closed_reading_before_opening_does_not_lock():
    _, actions = feed(unlocked(), (3, Lid(False)))
    assert actions == []


def test_no_lid_open_within_relock_seconds_locks():
    m, actions = feed(unlocked(), (32, Tick()), (33, Tick()))
    assert actions == [Command("lock"), Event("locked")]
    assert isinstance(m.state, Idle)


def test_relock_waits_for_the_full_timeout():
    _, actions = feed(unlocked(), (31.9, Tick()))
    assert actions == []


def test_vision_timeout_returns_to_idle():
    m, actions = feed(awaiting(), (10, Tick()), (21, Tick()))
    assert actions == [Event("vision_timeout")]
    assert isinstance(m.state, Idle)


def test_late_vision_after_timeout_is_ignored():
    m, actions = feed(awaiting(), (21, Tick()), (22, Vision(True)))
    assert actions == [Event("vision_timeout")]
    assert isinstance(m.state, Idle)


def test_stale_vision_in_idle_is_ignored():
    m, actions = feed(Machine(), (1, Vision(True)))
    assert actions == []
    assert isinstance(m.state, Idle)


def test_stale_vision_while_unlocked_is_ignored():
    m, actions = feed(unlocked(), (3, Vision(False)))
    assert actions == []
    assert m.state == Unlocked(since=2, lid_opened=False)


def test_motion_rising_edge_gives_exactly_one_theft_alarm():
    _, actions = feed(
        Machine(), (1, Motion(False)), (2, Motion(True)), (3, Motion(True)), (4, Motion(True))
    )
    assert actions == [Event("theft_alarm")]


def test_motion_alarm_fires_again_after_clearing():
    _, actions = feed(Machine(), (1, Motion(True)), (2, Motion(False)), (3, Motion(True)))
    assert actions == [Event("theft_alarm"), Event("theft_alarm")]


def test_theft_alarm_does_not_change_unlock_state():
    m, actions = feed(unlocked(), (3, Motion(True)))
    assert actions == [Event("theft_alarm")]
    assert m.state == Unlocked(since=2, lid_opened=False)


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


def test_unknown_name_asks_the_owner():
    m, actions = feed(awaiting(), (2, Vision(False, "TO: WICHAI J.")))
    assert actions == [Approval(True), Event("approval_requested")]
    assert m.state == AwaitingApproval(since=2)


def test_blank_text_denies_without_asking():
    for text in ("", "  \n"):
        m, actions = feed(awaiting(), (2, Vision(False, text)))
        assert actions == [Event("denied_no_match")]
        assert isinstance(m.state, Idle)


def test_owner_approves_then_lid_cycle_relocks():
    m, actions = feed(asking(), (5, Owner(True)))
    assert actions == [Approval(False, "approved"), Command("unlock"), Event("unlocked")]
    _, actions = feed(m, (6, Lid(True)), (7, Lid(False)), (10, Tick()))
    assert actions == [Command("lock"), Event("locked")]


def test_owner_approves_when_full_is_denied():
    m, actions = feed(asking(fill=90), (5, Owner(True)))
    assert actions == [Approval(False, "full"), Event("denied_full")]
    assert isinstance(m.state, Idle)


def test_owner_denies():
    m, actions = feed(asking(), (5, Owner(False)))
    assert actions == [Approval(False, "denied"), Event("denied_by_owner")]
    assert isinstance(m.state, Idle)


def test_approval_times_out_at_exactly_the_timeout():
    m, actions = feed(asking(), (61.9, Tick()))
    assert actions == []
    m, actions = feed(m, (62, Tick()))
    assert actions == [Approval(False, "timeout"), Event("approval_timeout")]
    assert isinstance(m.state, Idle)


def test_owner_tap_while_idle_is_ignored():
    m, actions = feed(Machine(), (1, Owner(True)))
    assert actions == []
    assert isinstance(m.state, Idle)


def test_slot_rising_edge_while_asking_does_not_capture():
    _, actions = feed(asking(), (3, Slot(False)), (4, Slot(True)))
    assert actions == []


def test_late_vision_while_asking_is_ignored():
    m, actions = feed(asking(), (3, Vision(True)))
    assert actions == []
    assert isinstance(m.state, AwaitingApproval)


def test_owner_face_in_idle_unlocks():
    m, actions = feed(Machine(), (1, Face(True)))
    assert actions == [Command("unlock"), Event("owner_unlocked")]
    assert m.state == Unlocked(since=1, lid_opened=False)


def test_owner_unlock_relocks_after_lid_opened_and_held_closed():
    m, _ = feed(Machine(), (1, Face(True)))
    m, actions = feed(m, (2, Lid(True)), (5, Lid(False)), (7.9, Tick()))
    assert actions == []
    _, actions = feed(m, (8, Tick()))
    assert actions == [Command("lock"), Event("locked")]


def test_owner_unlock_relocks_if_lid_never_opened():
    m, _ = feed(Machine(), (1, Face(True)))
    _, actions = feed(m, (31, Tick()))
    assert actions == [Command("lock"), Event("locked")]


def test_other_face_in_idle_is_denied_and_stays_locked():
    m, actions = feed(Machine(), (1, Face(False)))
    assert actions == [Event("face_denied")]
    assert isinstance(m.state, Idle)


def test_face_result_during_delivery_is_ignored():
    for state in (awaiting(), asking()):
        for matched in (True, False):
            m, actions = feed(state, (3, Face(matched)))
            assert actions == []
            assert m.state == state.state


def test_face_result_while_unlocked_is_ignored():
    m, actions = feed(unlocked(), (3, Face(True)), (4, Face(False)))
    assert actions == []
    assert m.state == Unlocked(since=2, lid_opened=False)
