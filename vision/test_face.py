import json

import cv2
import numpy as np
import pytest

import face

OWNER = [np.array([1.0, 0.0, 0.0]), np.array([0.0, 1.0, 0.0])]


def test_same_direction_matches_with_score_one():
    matched, score = face.best_match(np.array([3.0, 0.0, 0.0]), OWNER, 0.363)
    assert matched and score == pytest.approx(1.0)


def test_best_of_several_owner_photos_decides():
    matched, score = face.best_match(np.array([0.5, 1.0, 0.0]), OWNER, 0.363)
    assert matched and score == pytest.approx(0.894, abs=1e-3)


def test_score_is_a_plain_float_for_json():
    json.dumps(face.best_match(np.array([1, 0, 0], dtype=np.float32), [np.array([1, 0, 0], dtype=np.float32)]))


def test_orthogonal_face_is_rejected():
    matched, score = face.best_match(np.array([0.0, 0.0, 1.0]), OWNER, 0.363)
    assert not matched and score == pytest.approx(0.0)


def test_threshold_is_inclusive():
    assert face.best_match(np.array([1.0, 0.0]), [np.array([1.0, 0.0])], 1.0)[0]


def test_no_owner_embeddings_never_match():
    assert face.best_match(np.array([1.0, 0.0]), [], 0.0) == (False, 0.0)


def test_big_photo_is_shrunk_to_fit_and_small_one_is_left_alone():
    assert face.fit_within(np.zeros((3392, 2544, 3), np.uint8), 640).shape[:2] == (640, 480)
    small = np.zeros((300, 200, 3), np.uint8)
    assert face.fit_within(small, 640) is small


needs_models_and_owner_photos = pytest.mark.skipif(
    not (face.MODELS / face.DETECTOR_FILE).exists() or not list(face.OWNER_FACES.glob("*.jpg")),
    reason="needs the downloaded models and enrolled owner photos",
)


@needs_models_and_owner_photos
def test_enrolled_photo_matches_itself():
    models = face.FaceModels()
    photo = sorted(face.OWNER_FACES.glob("*.jpg"))[0]
    embedding, faces = models.embed(photo.read_bytes())
    assert faces >= 1
    assert face.best_match(embedding, models.load_owner())[0]


@needs_models_and_owner_photos
def test_face_that_fills_a_large_photo_is_still_found():
    models = face.FaceModels()
    photo = cv2.imread(str(sorted(face.OWNER_FACES.glob("*.jpg"))[0]))
    close_up = cv2.resize(face.fit_within(photo, 640), None, fx=4, fy=4)
    embedding, faces = models.embed(cv2.imencode(".jpg", close_up)[1].tobytes())
    assert faces >= 1
    assert face.best_match(embedding, models.load_owner())[0]
