import os, pathlib, urllib.request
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


def best_match(embedding, owners, threshold=THRESHOLD):
    """Return (match, best cosine similarity) of one embedding against the owner's embeddings."""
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


def _ensure(name):
    path = MODELS / name
    if path.exists():
        return path
    MODELS.mkdir(exist_ok=True)
    print(f"downloading {name} ...", flush=True)
    with urllib.request.urlopen(URLS[name], timeout=60) as r:  # follows redirects
        data = r.read()
    # an HTML error page or a git-LFS pointer would otherwise fail later with an opaque OpenCV error
    if data[:1] != b"\x08" or data.startswith(b"version https://git-lfs"):
        raise RuntimeError(f"{URLS[name]} did not return an ONNX file")
    path.write_bytes(data)
    return path


class FaceModels:
    def __init__(self):
        self.detector = cv2.FaceDetectorYN.create(str(_ensure(DETECTOR_FILE)), "", (320, 320))
        self.recognizer = cv2.FaceRecognizerSF.create(str(_ensure(RECOGNIZER_FILE)), "")

    def embed(self, jpeg):
        """Return (embedding of the largest face or None, number of faces found)."""
        img = cv2.imdecode(np.frombuffer(jpeg, np.uint8), cv2.IMREAD_COLOR)
        if img is None:
            return None, 0
        h, w = img.shape[:2]
        self.detector.setInputSize((w, h))
        _, faces = self.detector.detect(img)
        if faces is None:
            return None, 0
        face = max(faces, key=lambda f: f[2] * f[3])
        return self.recognizer.feature(self.recognizer.alignCrop(img, face)), len(faces)

    def load_owner(self):
        owners = []
        for path in sorted(OWNER_FACES.glob("*.jpg")):
            embedding, _ = self.embed(path.read_bytes())
            if embedding is not None:
                owners.append(embedding)
        return owners
