import json

from pipeline import matches_owner, mqtt_message


def test_match_ignores_case_and_spacing():
    assert matches_owner("TO: Som chai K.\nBangkok", ["SOMCHAI"])


def test_thai_name_matches():
    assert matches_owner("ผู้รับ สมชาย ใจดี", ["สมชาย"])


def test_other_recipient_does_not_match():
    assert not matches_owner("TO: WICHAI J.", ["SOMCHAI", "สมชาย"])


def test_blank_keywords_never_match_everything():
    assert not matches_owner("anything", [" ", ""])


RESULT = {"match": 0, "is_parcel": -1, "ocr_text": "", "caption": "", "ocr_ms": 5, "ai_ms": 0}


def test_empty_strings_are_absent_from_message():
    msg = json.loads(mqtt_message(RESULT))
    assert "caption" not in msg and "ocr_text" not in msg
    assert msg["match"] == 0 and msg["ai_ms"] == 0 and msg["is_parcel"] == -1


def test_non_empty_values_pass_through_unchanged():
    msg = json.loads(mqtt_message({**RESULT, "ocr_text": "สมชาย 12/3", "caption": "a box"}))
    assert msg["ocr_text"] == "สมชาย 12/3" and msg["caption"] == "a box"
    assert "สมชาย" in mqtt_message({**RESULT, "ocr_text": "สมชาย"})
