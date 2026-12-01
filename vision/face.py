import math, os, pathlib, urllib.request
import cv2
import numpy as np

MODELS = pathlib.Path(__file__).parent / "models"
OWNER_FACES = pathlib.Path(__file__).parent / "owner_faces"
ZOO = "https://github.com/opencv/opencv_zoo/raw/main/models"
DETECTOR_FILE = "face_detection_yunet_2023mar.onnx"
RECOGNIZER_FILE = "face_recognition_sface_2021dec.onnx"
URLS = {
    DETECTOR_FILE: f"{ZOO}/face_detection_yunet/{DETECTOR_FILE}",
    RECOGNIZER_FILE: f"{ZOO}/face_recognition_sface/{RECOGNIZER_FILE}",
}
THRESHOLD = float(os.environ.get("OWNER_FACE_THRESHOLD", 0.363))  # OpenCV's SFace cosine threshold
# YuNet misses a face that fills a large photo: a close-up was found at 640 px but not at 800 px. Try small copies first.
DETECT_SIDES = (640, 320, math.inf)


def best_match(embedding, owners, threshold=THRESHOLD) -> tuple[bool, float]:
    if not owners:
        return False, 0.0
    a = np.asarray(embedding, dtype=np.float32).ravel()
    best = float(
        max(
            float(a @ b) / (np.linalg.norm(a) * np.linalg.norm(b))
            for b in (np.asarray(o, dtype=np.float32).ravel() for o in owners)
        )
    )
    return best >= threshold, best


def looks_like_onnx(data: bytes) -> bool:
    return data[:1] == b"\x08"


def face_area(face) -> float:
    return face[2] * face[3]


def fit_within(img, side):
    h, w = img.shape[:2]
    scale = side / max(h, w)
    if scale >= 1:
        return img
    return cv2.resize(img, (round(w * scale), round(h * scale)), interpolation=cv2.INTER_AREA)


def _ensure(name):
    path = MODELS / name
    if path.exists():
        return path
    MODELS.mkdir(exist_ok=True)
    print(f"downloading {name} ...", flush=True)
    with urllib.request.urlopen(URLS[name], timeout=60) as r:
        data = r.read()
    if not looks_like_onnx(data):
        raise RuntimeError(f"{URLS[name]} did not return an ONNX file")
    path.write_bytes(data)
    return path


class FaceModels:
    def __init__(self):
        self.detector = cv2.FaceDetectorYN.create(str(_ensure(DETECTOR_FILE)), "", (320, 320))
        self.recognizer = cv2.FaceRecognizerSF.create(str(_ensure(RECOGNIZER_FILE)), "")

    def embed(self, jpeg) -> tuple[np.ndarray | None, int]:
        img = cv2.imdecode(np.frombuffer(jpeg, np.uint8), cv2.IMREAD_COLOR)
        if img is None:
            return None, 0
        for side in DETECT_SIDES:
            scaled = fit_within(img, side)
            h, w = scaled.shape[:2]
            self.detector.setInputSize((w, h))
            _, faces = self.detector.detect(scaled)
            if faces is not None:
                face = max(faces, key=face_area)
                return self.recognizer.feature(self.recognizer.alignCrop(scaled, face)), len(faces)
        return None, 0

    def load_owner(self):
        owners = []
        for path in sorted(OWNER_FACES.glob("*.jpg")):
            embedding, _ = self.embed(path.read_bytes())
            if embedding is not None:
                owners.append(embedding)
        return owners
