import json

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


@pytest.mark.skipif(
    not (face.MODELS / face.DETECTOR_FILE).exists() or not list(face.OWNER_FACES.glob("*.jpg")),
    reason="needs the downloaded models and enrolled owner photos",
)
def test_enrolled_photo_matches_itself():
    models = face.FaceModels()
    photo = sorted(face.OWNER_FACES.glob("*.jpg"))[0]
    embedding, faces = models.embed(photo.read_bytes())
    assert faces >= 1
    assert face.best_match(embedding, models.load_owner())[0]
