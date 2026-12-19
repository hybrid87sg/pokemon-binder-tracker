"""
Scores pictures for the Pikachu "30" logo, the same way the app does
(app/src/main/java/.../scan/ClassicStamp.kt). Use it to tune
ClassicStamp.FOUND with real phone photos.

    pip install opencv-python-headless numpy
    python tools/classic_stamp_scores.py photos/classic photos/old

Prints each picture's score, then the lowest Classic and highest old-card
score. FOUND should sit between them. Pictures should be straightened cards
(card only, upright or sideways), like the app's DetailMatcher.straighten.
"""
import sys
from pathlib import Path

import cv2
import numpy as np

ART = Path(__file__).resolve().parent.parent / "app/src/main/assets/card-art"
W, H = 400, 557


def load(path):
    return cv2.resize(cv2.imread(str(path)), (W, H), interpolation=cv2.INTER_AREA)


def layers(image):
    hsv = cv2.cvtColor(image, cv2.COLOR_BGR2HSV)
    yellow = cv2.inRange(hsv, (20, 140, 170), (34, 255, 255))
    red = cv2.inRange(hsv, (0, 130, 110), (8, 255, 255)) | cv2.inRange(hsv, (170, 130, 110), (180, 255, 255))
    black = cv2.inRange(hsv, (0, 0, 0), (180, 255, 69))
    return cv2.merge([yellow, red, black]).astype(np.float32) / 255


LOGO = layers(load(ART / "30th-c-001.webp")[222:295, 308:393])
SCALES = np.linspace(0.75, 1.3, 9)
TURNS = (None, cv2.ROTATE_90_CLOCKWISE, cv2.ROTATE_90_COUNTERCLOCKWISE, cv2.ROTATE_180)


def score(image):
    picture = layers(image)
    best = 0.0
    for turn in TURNS:
        turned = LOGO if turn is None else cv2.rotate(LOGO, turn)
        for s in SCALES:
            t = cv2.resize(turned, None, fx=s, fy=s, interpolation=cv2.INTER_NEAREST)
            result = np.nan_to_num(cv2.matchTemplate(picture, t, cv2.TM_CCOEFF_NORMED))
            best = max(best, float(result.max()))
    return best


def folder(path):
    scores = []
    for f in sorted(Path(path).iterdir()):
        if f.suffix.lower() in {".jpg", ".jpeg", ".png", ".webp"}:
            scores.append(score(load(f)))
            print(f"{scores[-1]:.2f}  {f.name}")
    return scores


if __name__ == "__main__":
    classic = folder(sys.argv[1])
    old = folder(sys.argv[2]) if len(sys.argv) > 2 else []
    if classic:
        print(f"lowest Classic: {min(classic):.2f}")
    if old:
        print(f"highest old card: {max(old):.2f}")
