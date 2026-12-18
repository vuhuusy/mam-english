"""Generates articulation diagrams for every phoneme as vector path data.

Output: app/src/main/assets/content/ipa_diagrams.json, rendered by the app with theme colours
(ArticulationDiagram.kt). Run with --svg DIR to also write SVG previews for review.

Each phoneme gets
  side   mid-sagittal section (face to the left): tongue, lips, jaw, velum, contact/constriction,
         airflow (oral and/or nasal) and the vocal folds (vibrating or open)
  front  front view of the mouth: lip shape/rounding, opening, visible teeth and tongue
The static anatomy (palate, upper teeth, nasal cavity, pharynx wall, larynx) is shared in "base".

Geometry is derived from articulatory parameters (place/manner/voicing for consonants, height/
backness/rounding for vowels) so one wrong shape can't silently be reused for unrelated sounds,
and every shape can be checked against the phoneme's classification in ipa_lessons.py.
"""
from __future__ import annotations

import argparse
import json
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from ipa import PHONEMES  # noqa: E402
from ipa_lessons import LESSONS  # noqa: E402

OUT = Path("app/src/main/assets/content/ipa_diagrams.json")

Pt = tuple[float, float]


# ------------------------------------------------------------------------------------------ geometry

def fmt(v: float) -> str:
    return f"{v:.1f}".rstrip("0").rstrip(".")


def catmull(points: list[Pt], closed: bool = False, start: bool = True) -> str:
    """Smooth curve through points (Catmull-Rom converted to cubic Béziers)."""
    pts = points[:]
    n = len(pts)
    d = f"M{fmt(pts[0][0])},{fmt(pts[0][1])}" if start else ""
    rng = range(n if closed else n - 1)
    for i in rng:
        p0 = pts[(i - 1) % n] if (closed or i > 0) else pts[i]
        p1 = pts[i]
        p2 = pts[(i + 1) % n]
        p3 = pts[(i + 2) % n] if (closed or i + 2 < n) else p2
        c1 = (p1[0] + (p2[0] - p0[0]) / 6, p1[1] + (p2[1] - p0[1]) / 6)
        c2 = (p2[0] - (p3[0] - p1[0]) / 6, p2[1] - (p3[1] - p1[1]) / 6)
        d += f"C{fmt(c1[0])},{fmt(c1[1])} {fmt(c2[0])},{fmt(c2[1])} {fmt(p2[0])},{fmt(p2[1])}"
    return d + ("Z" if closed else "")


def sample_catmull(points: list[Pt], steps: int = 12) -> list[Pt]:
    out = []
    n = len(points)
    for i in range(n - 1):
        p0 = points[i - 1] if i > 0 else points[i]
        p1, p2 = points[i], points[i + 1]
        p3 = points[i + 2] if i + 2 < n else p2
        for k in range(steps):
            t = k / steps
            t2, t3 = t * t, t * t * t
            out.append(tuple(
                0.5 * ((2 * p1[j]) + (-p0[j] + p2[j]) * t + (2 * p0[j] - 5 * p1[j] + 4 * p2[j] - p3[j]) * t2
                       + (-p0[j] + 3 * p1[j] - 3 * p2[j] + p3[j]) * t3) for j in range(2)))
    out.append(points[-1])
    return out


def poly(points: list[Pt], closed: bool = False) -> str:
    d = "M" + " L".join(f"{fmt(x)},{fmt(y)}" for x, y in points)
    return d + ("Z" if closed else "")


def lerp(a: Pt, b: Pt, t: float) -> Pt:
    return (a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t)


def arrow_head(tip: Pt, frm: Pt, size: float = 5.0) -> str:
    ang = math.atan2(tip[1] - frm[1], tip[0] - frm[0])
    left = (tip[0] - size * math.cos(ang - 0.45), tip[1] - size * math.sin(ang - 0.45))
    right = (tip[0] - size * math.cos(ang + 0.45), tip[1] - size * math.sin(ang + 0.45))
    return poly([tip, left, right], closed=True)


def y_at(curve: list[Pt], x: float) -> float | None:
    """Topmost y of a sampled curve at x (curves here run mostly right-to-left)."""
    best = None
    for a, b in zip(curve, curve[1:]):
        if min(a[0], b[0]) <= x <= max(a[0], b[0]) and a[0] != b[0]:
            y = a[1] + (b[1] - a[1]) * (x - a[0]) / (b[0] - a[0])
            best = y if best is None else min(best, y)
    return best


# ------------------------------------------------------------------------------------------ anatomy

# Roof of the mouth from behind the upper incisors to the start of the velum.
PALATE_ROOF: list[Pt] = [(51, 96), (55, 90), (60, 86.5), (66, 84.5), (76, 81), (90, 78), (104, 77.5), (116, 79.5)]
NASAL_FLOOR: list[Pt] = [(55, 82), (66, 76), (90, 71), (116, 72)]
PHARYNX_X = 148.0


def palate_y(x: float) -> float:
    return y_at(sample_catmull(PALATE_ROOF), x) or 80.0


VELUM_UNDERSIDE = {False: [(115, 86), (128, 82), (141, 77.5), (148, 77)], True: [(115, 86), (124, 92), (130, 99), (133, 99)]}


def roof_y(x: float, lowered: bool = False) -> float:
    if x <= 115:
        return palate_y(x)
    return y_at(VELUM_UNDERSIDE[lowered], x) or 80.0


def base_shapes() -> list[dict]:
    shapes = []
    # Face profile above the lips (forehead, nose, philtrum).
    shapes.append({"role": "outline", "d": catmull([(46, 6), (40, 26), (33, 46), (24, 60), (15, 70), (17, 75), (26, 77), (30, 80), (31, 84)])})
    # Nasal cavity roof down the back to the pharynx wall, and the pharynx wall to the larynx.
    shapes.append({"role": "outline", "part": "nasal", "d": catmull([(27, 76), (38, 64), (62, 54), (100, 50), (132, 54), (146, 64), (PHARYNX_X, 76)])})
    shapes.append({"role": "outline", "part": "pharynx", "d": catmull([(PHARYNX_X, 76), (149, 110), (149, 150), (147, 176), (146, 196)])})
    # Hard palate (bone between mouth and nose), including the alveolar ridge.
    roof = sample_catmull(PALATE_ROOF, 6)
    floor = sample_catmull(NASAL_FLOOR, 6)
    shapes.append({"role": "bone", "part": "hardPalate", "d": poly(roof + floor[::-1], closed=True)})
    # Upper incisor.
    shapes.append({"role": "teeth", "part": "teeth", "d": catmull([(55, 84), (50, 86), (47, 93), (45.5, 104.5), (48.5, 105), (51, 98), (54, 90)], closed=True)})
    # Larynx: thyroid outline and trachea; the vocal folds themselves are per phoneme.
    shapes.append({"role": "outline", "part": "larynx", "d": catmull([(122, 168), (126, 176), (127, 196)])})
    shapes.append({"role": "outline", "d": catmull([(132, 146), (127, 140), (125, 134)])})  # epiglottis
    return shapes


LABELS = {
    "lips": {"x": 22, "y": 104, "vi": "Môi"},
    "teeth": {"x": 47, "y": 98, "vi": "Răng"},
    "alveolar": {"x": 60, "y": 85, "vi": "Lợi (chân răng trên)"},
    "hardPalate": {"x": 92, "y": 75, "vi": "Vòm cứng"},
    "velum": {"x": 124, "y": 84, "vi": "Vòm mềm"},
    "tongueTip": {"x": 56, "y": 114, "vi": "Đầu lưỡi"},
    "tongueBody": {"x": 98, "y": 104, "vi": "Mặt lưỡi"},
    "tongueBack": {"x": 128, "y": 112, "vi": "Cuống lưỡi"},
    "nasal": {"x": 92, "y": 60, "vi": "Khoang mũi"},
    "larynx": {"x": 139, "y": 182, "vi": "Dây thanh"},
}

# ------------------------------------------------------------------------------------------ tongue

# Upper tongue contour from the root up to the tip (P1..P6); the root base and floor are fixed.
REST = [(137, 132), (130, 110), (108, 100), (84, 104), (66, 110), (55, 116)]
VOWEL_CORNERS = {
    "close-front": [(133, 132), (123, 114), (100, 98), (80, 86.5), (63, 95), (54, 111)],
    "close-back": [(138, 132), (128, 95), (114, 87), (94, 97), (71, 110), (56, 118)],
    "open-front": [(140, 134), (133, 120), (110, 113), (86, 110), (68, 114), (56, 120)],
    "open-back": [(142.5, 136), (136.5, 116), (118, 117), (94, 119), (71, 122), (56, 124)],
}
CONSONANT_TONGUE = {
    # tip on the alveolar ridge
    "alveolar-closure": [(137, 132), (129, 108), (108, 98), (84, 96), (68, 92), (57.5, 89.5)],
    # tip just below the ridge, narrow groove
    "alveolar-narrow": [(137, 132), (129, 108), (108, 99), (84, 98), (67, 95.5), (57, 94)],
    # tip between the teeth
    "dental": [(137, 132), (129, 109), (108, 101), (82, 103), (60, 104), (43, 105.5)],
    # blade towards the back of the ridge, tip lowered
    "postalveolar-narrow": [(137, 132), (128, 106), (106, 95), (86, 91), (70, 91.5), (60, 99)],
    "postalveolar-closure": [(137, 132), (128, 106), (106, 94), (86, 89), (69, 86.5), (60, 96)],
    # tip curled up behind the ridge without contact (r)
    "retroflex": [(140, 133), (130, 108), (110, 100), (90, 101), (75, 102), (67, 92)],
    # front of the tongue close to the hard palate (j)
    "palatal": [(134, 132), (125, 108), (104, 90), (82, 85.5), (64, 98), (54, 114)],
    # back of the tongue on the velum
    "velar-closure": [(137, 130), (127, 92), (116, 85), (96, 92), (72, 106), (56, 117)],
    "velar-closure-low-velum": [(137, 130), (128, 96), (118, 92), (98, 96), (73, 108), (56, 117)],
}


def bilerp(h: float, b: float) -> list[Pt]:
    """h: 0 close .. 1 open, b: 0 front .. 1 back."""
    cf, cb, of, ob = (VOWEL_CORNERS[k] for k in ("close-front", "close-back", "open-front", "open-back"))
    return [lerp(lerp(cf[i], cb[i], b), lerp(of[i], ob[i], b), h) for i in range(len(cf))]


def tongue_path(upper: list[Pt]) -> str:
    """Closed tongue: root base -> upper contour -> tip -> underside along the floor of the mouth."""
    tip = upper[-1]
    if tip[0] > upper[-2][0] - 3:  # tip curled up and back (retroflex): concave front face
        under = [(tip[0] - 4, tip[1] + 5), (tip[0] - 5, tip[1] + 16), (tip[0] - 1, 126), (92, 142), (120, 147), (132, 150)]
    else:
        under = [(tip[0] + 3, tip[1] + 6), (tip[0] + 9, max(tip[1] + 14, 128)), (92, 142), (120, 147), (132, 150)]
    pts = [(133, 152)] + upper
    return catmull(pts) + catmull([tip] + under, start=False) + "Z"


HEIGHT = {"close": 0.0, "near-close": 0.18, "close-mid": 0.38, "mid": 0.5, "open-mid": 0.66, "near-open": 0.85, "open": 1.0}
BACK = {"front": 0.0, "near-front": 0.18, "central": 0.5, "near-back": 0.78, "back": 1.0}

# Diphthong start/end qualities (height, backness, rounded).
QUAL = {"e": ("close-mid", "front", False), "a": ("open", "central", False), "ɔ": ("open-mid", "back", True),
        "o": ("close-mid", "back", True), "ɪ": ("near-close", "near-front", False), "ʊ": ("near-close", "near-back", True)}


# ------------------------------------------------------------------------------------------ lips & jaw

def lips_side(opening: float, protrusion: float, jaw: float, mode: str = "normal") -> list[dict]:
    """Upper lip, lower lip and chin outline. opening: px between lips; protrusion: px forward."""
    p = protrusion
    mid = 106.0
    y_u = mid - opening * 0.35
    y_l = mid + opening * 0.65
    if mode == "labiodental":
        y_u = 100.5
    upper = [(31, 84), (26 - p, 92), (24.5 - p, 98), (27 - p, y_u), (35 - p * 0.5, y_u + 0.5), (45, y_u - 1.5), (47, 92)]
    if mode == "labiodental":
        # Lower lip drawn up and back so its inner edge rests under the upper incisors.
        lower = [(48.5, 105), (42, 103.8), (35, 104.3), (31.5, 109), (31, 115)]
    else:
        lower = [(46, y_l + 1.5), (35 - p * 0.5, y_l - 0.5), (27 - p, y_l + 0.5), (25 - p, y_l + 7), (29, y_l + 14)]
    chin_y = jaw
    chin = [lower[-1], (27, 128 + chin_y), (30, 138 + chin_y), (48, 150 + chin_y * 0.8), (78, 160 + chin_y * 0.5), (108, 166)]
    lower_shape = lower + [(37, lower[-1][1] + 6), (50, lower[0][1] + 8)]
    return [
        {"role": "lips", "part": "lips", "d": catmull(upper + [(42, 86)], closed=True)},
        {"role": "lips", "part": "lips", "d": catmull(lower_shape, closed=True)},
        {"role": "outline", "d": catmull(chin)},
    ]


def lower_teeth(jaw: float) -> dict:
    j = jaw
    return {"role": "teeth", "part": "teeth", "d": catmull([(46.5, 109 + j), (49.5, 108.5 + j), (53, 116 + j), (54.5, 127 + j), (50.5, 127.5 + j), (47, 118 + j)], closed=True)}


def velum(lowered: bool) -> dict:
    if lowered:
        pts = [(115, 79.5), (124, 82), (131, 90), (133.5, 98), (130, 99), (124, 92), (115, 86)]
    else:
        pts = [(115, 79.5), (128, 74), (140, 71.5), (PHARYNX_X - 0.5, 73), (141, 77.5), (128, 82), (115, 86)]
    return {"role": "velum", "part": "velum", "d": catmull(pts, closed=True)}


def glottis(voiced: bool) -> list[dict]:
    cx, cy = 136.0, 183.0
    if voiced:
        wave = [(cx - 9 + i * 1.5, cy + (2.2 if i % 2 else -2.2)) for i in range(13)]
        return [{"role": "glottis", "part": "larynx", "d": poly(wave)}]
    return [{"role": "outline", "part": "larynx", "d": poly([(cx - 9, cy - 3), (cx, cy + 2), (cx + 9, cy - 3)])}]


# ------------------------------------------------------------------------------------------ airflow

def oral_air(tongue: list[Pt], stop_x: float | None, exit_y: float = 106.0) -> list[Pt]:
    """Midline between tongue and palate, from the pharynx out of the mouth (or up to a closure)."""
    curve = sample_catmull([(133, 152)] + tongue)
    pts: list[Pt] = [(145, 174), (145, 128)]
    for x in (138, 128, 118, 106, 94, 82, 70, 60):
        if stop_x is not None and x <= stop_x + 3:
            break
        ty = y_at(curve, x)
        if ty is None:
            continue
        pts.append((x, (ty + roof_y(x)) / 2))
    if stop_x is None:
        pts += [(46, exit_y - 1), (34, exit_y), (14, exit_y)]
    return pts


def nasal_air() -> list[Pt]:
    return [(144, 118), (144, 92), (142, 70), (128, 60), (100, 57), (64, 62), (40, 70), (16, 78)]


def air_shapes(points: list[Pt], role: str, head: bool = True) -> list[dict]:
    shapes = [{"role": role, "d": catmull(points)}]
    if head:
        shapes.append({"role": role + "Head", "d": arrow_head(points[-1], points[-2])})
    return shapes


def turbulence(at: Pt) -> dict:
    x, y = at
    d = f"M{fmt(x - 9)},{fmt(y - 6)} q 2,-2 4,0 t 4,0 M{fmt(x - 9)},{fmt(y + 5)} q 2,-2 4,0 t 4,0"
    return {"role": "turb", "d": d}


def closure_bar(at: Pt) -> dict:
    x, y = at
    return {"role": "block", "d": poly([(x + 5, y - 6), (x + 5, y + 6)])}


# ------------------------------------------------------------------------------------------ front view

def front_view(width: float, opening: float, rounded: bool, show: str = "") -> list[dict]:
    """Mouth seen from the front, viewBox 200x120. width/opening in px; show: teeth/tongue details."""
    cx, cy = 100.0, 60.0
    w = width / 2
    o = max(opening, 0.0)
    corner = 1.0 if rounded else 0.0
    shapes = []
    # Outer lips.
    outer = [(cx - w - 10, cy), (cx - w * 0.5, cy - o / 2 - 14 + corner * 2), (cx, cy - o / 2 - 11), (cx + w * 0.5, cy - o / 2 - 14 + corner * 2),
             (cx + w + 10, cy), (cx + w * 0.5, cy + o / 2 + 16), (cx, cy + o / 2 + 18), (cx - w * 0.5, cy + o / 2 + 16)]
    shapes.append({"role": "lips", "part": "lips", "d": catmull(outer, closed=True)})
    if o < 0.5:
        shapes.append({"role": "outline", "part": "lips", "d": catmull([(cx - w - 8, cy), (cx, cy + 1), (cx + w + 8, cy)])})
        return shapes
    inner = [(cx - w, cy), (cx - w * 0.55, cy - o / 2), (cx, cy - o / 2 - 1), (cx + w * 0.55, cy - o / 2), (cx + w, cy),
             (cx + w * 0.55, cy + o / 2), (cx, cy + o / 2 + 1), (cx - w * 0.55, cy + o / 2)]
    shapes.append({"role": "mouth", "d": catmull(inner, closed=True)})
    tw = min(w * 0.8, 26)
    if "upper" in show:
        shapes.append({"role": "teeth", "part": "teeth", "d": poly([(cx - tw, cy - o / 2 - 1), (cx + tw, cy - o / 2 - 1), (cx + tw, cy - o / 2 + min(6, o * 0.45)), (cx - tw, cy - o / 2 + min(6, o * 0.45))], closed=True)})
    if "lower" in show:
        shapes.append({"role": "teeth", "part": "teeth", "d": poly([(cx - tw * 0.85, cy + o / 2 + 1), (cx + tw * 0.85, cy + o / 2 + 1), (cx + tw * 0.85, cy + o / 2 - min(4, o * 0.3)), (cx - tw * 0.85, cy + o / 2 - min(4, o * 0.3))], closed=True)})
    if "tongue-low" in show:
        shapes.append({"role": "tongue", "part": "tongueBody", "d": catmull([(cx - w * 0.6, cy + o / 2), (cx - w * 0.3, cy + o * 0.1), (cx + w * 0.3, cy + o * 0.1), (cx + w * 0.6, cy + o / 2)])})
    if "tongue-teeth" in show:
        shapes.append({"role": "tongue", "part": "tongueTip", "d": catmull([(cx - 14, cy + 1), (cx - 8, cy - 2.5), (cx + 8, cy - 2.5), (cx + 14, cy + 1), (cx, cy + 3)], closed=True)})
    return shapes


def front_labiodental() -> list[dict]:
    cx, cy = 100.0, 60.0
    return [
        {"role": "lips", "part": "lips", "d": catmull([(cx - 42, cy - 2), (cx - 22, cy - 15), (cx, cy - 13), (cx + 22, cy - 15), (cx + 42, cy - 2), (cx + 20, cy - 4), (cx, cy - 3), (cx - 20, cy - 4)], closed=True)},
        {"role": "mouth", "d": poly([(cx - 22, cy - 4), (cx + 22, cy - 4), (cx + 20, cy + 1), (cx - 20, cy + 1)], closed=True)},
        {"role": "teeth", "part": "teeth", "d": poly([(cx - 20, cy - 4), (cx + 20, cy - 4), (cx + 20, cy + 3), (cx - 20, cy + 3)], closed=True)},
        {"role": "lips", "part": "lips", "d": catmull([(cx - 44, cy + 2), (cx - 20, cy + 1.5), (cx, cy + 2), (cx + 20, cy + 1.5), (cx + 44, cy + 2), (cx + 22, cy + 18), (cx, cy + 20), (cx - 22, cy + 18)], closed=True)},
    ]


# ------------------------------------------------------------------------------------------ per phoneme

def vowel_tongue(height: str, back: str) -> list[Pt]:
    return bilerp(HEIGHT[height], BACK[back])


def vowel_diagram(height: str, back: str, rounded: bool, rhotic: bool) -> dict:
    h, b = HEIGHT[height], BACK[back]
    tongue = CONSONANT_TONGUE["retroflex"] if rhotic else vowel_tongue(height, back)
    jaw = 2 + 13 * h
    if rhotic:
        jaw = 5
    shapes = [velum(False), {"role": "tongue", "part": "tongueBody", "d": tongue_path(tongue)}, lower_teeth(jaw)]
    shapes += lips_side(opening=3 + 12 * h, protrusion=4 if rounded else 0, jaw=jaw)
    shapes += air_shapes(oral_air(tongue, None), "air")
    shapes += glottis(True)
    width = (34 if rounded else 54 + 10 * (1 - h)) if not rhotic else 40
    show = "upper" + (" lower tongue-low" if h >= 0.6 else "")
    return {"side": shapes, "front": front_view(width, 4 + 20 * h, rounded or rhotic, show),
            "focus": ["tongueTip"] if rhotic else ["tongueBody", "lips"], "contact": None}


def diphthong_diagram(start: str, end: str) -> dict:
    hs, bs, rs = QUAL[start]
    he, be, re_ = QUAL[end]
    t_start, t_end = vowel_tongue(hs, bs), vowel_tongue(he, be)
    jaw = 2 + 13 * HEIGHT[hs]
    shapes = [velum(False), {"role": "tongue", "part": "tongueBody", "d": tongue_path(t_start)},
              {"role": "ghost", "part": "tongueBody", "d": catmull([(133, 152)] + t_end)}, lower_teeth(jaw)]
    shapes += lips_side(opening=3 + 12 * HEIGHT[hs], protrusion=4 if rs else 0, jaw=jaw)
    # Glide arrow between the highest points of the two tongue positions.
    a = min(t_start[1:5], key=lambda p: p[1])
    b = min(t_end[1:5], key=lambda p: p[1])
    a_, b_ = (a[0], a[1] - 5), (b[0], b[1] - 5)
    shapes.append({"role": "glide", "d": poly([a_, b_])})
    shapes.append({"role": "glideHead", "d": arrow_head(b_, a_, 4)})
    shapes += glottis(True)
    width = 34 if rs else 50
    show = "upper" + (" lower tongue-low" if HEIGHT[hs] >= 0.6 else "")
    return {"side": shapes, "front": front_view(width, 4 + 20 * HEIGHT[hs], rs, show),
            "frontEnd": front_view(34 if re_ else 54, 4 + 20 * HEIGHT[he], re_, "upper"),
            "focus": ["tongueBody", "lips"], "contact": None}


def consonant_diagram(sym: str, place: str, manner: str, voiced: bool) -> dict:
    nasal = manner == "nasal"
    jaw = 3.0
    lips = dict(opening=4.0, protrusion=0.0, mode="normal")
    tongue = REST
    contact = None
    focus: list[str] = []
    front = front_view(50, 6, False, "upper lower")

    if place == "bilabial":
        lips["opening"] = 0
        contact = {"x": 26.5, "y": 106, "kind": "closure", "part": "lips"}
        focus = ["lips"]
        front = front_view(50, 0, False)
    elif place == "labiodental":
        lips["mode"] = "labiodental"
        contact = {"x": 46.5, "y": 104.5, "kind": "narrow", "part": "teeth"}
        focus = ["teeth", "lips"]
        front = front_labiodental()
    elif place == "dental":
        tongue = CONSONANT_TONGUE["dental"]
        jaw = 4
        lips["opening"] = 6
        contact = {"x": 46, "y": 104, "kind": "narrow", "part": "tongueTip"}
        focus = ["tongueTip", "teeth"]
        front = front_view(52, 8, False, "upper lower tongue-teeth")
    elif place == "alveolar":
        closure = manner in ("plosive", "nasal", "lateral")
        tongue = CONSONANT_TONGUE["alveolar-closure" if closure else "alveolar-narrow"]
        contact = {"x": 58, "y": 89 if closure else 91.5, "kind": "closure" if closure and manner != "lateral" else ("lateral" if manner == "lateral" else "narrow"), "part": "alveolar"}
        focus = ["tongueTip", "alveolar"]
        if manner == "fricative":
            jaw = 1.5
            lips["opening"] = 3
            front = front_view(56, 4, False, "upper lower")
    elif place == "postalveolar":
        if manner == "approximant":  # r
            tongue = CONSONANT_TONGUE["retroflex"]
            lips.update(opening=5, protrusion=3)
            contact = {"x": 71, "y": 87, "kind": "approx", "part": "alveolar"}
            focus = ["tongueTip", "lips"]
            front = front_view(38, 8, True, "upper")
        else:
            closure = manner == "affricate"
            tongue = CONSONANT_TONGUE["postalveolar-closure" if closure else "postalveolar-narrow"]
            lips.update(opening=5, protrusion=4)
            jaw = 2
            contact = {"x": 69, "y": 85.5 if closure else 88, "kind": "closure" if closure else "narrow", "part": "alveolar"}
            focus = ["tongueBody", "alveolar", "lips"]
            front = front_view(36, 7, True, "upper lower")
    elif place == "palatal":
        tongue = CONSONANT_TONGUE["palatal"]
        jaw = 2
        lips["opening"] = 4
        contact = {"x": 82, "y": 82, "kind": "approx", "part": "hardPalate"}
        focus = ["tongueBody", "hardPalate"]
        front = front_view(54, 5, False, "upper lower")
    elif place == "velar":
        tongue = CONSONANT_TONGUE["velar-closure-low-velum" if nasal else "velar-closure"]
        contact = {"x": 120, "y": 87 if not nasal else 91, "kind": "closure", "part": "velum"}
        focus = ["tongueBack", "velum"]
    elif place == "labial-velar":  # w
        tongue = vowel_tongue("close", "back")
        lips.update(opening=3, protrusion=6)
        contact = {"x": 116, "y": 83, "kind": "approx", "part": "velum"}
        focus = ["lips", "tongueBack"]
        front = front_view(22, 5, True)
    elif place == "glottal":
        lips["opening"] = 7
        jaw = 5
        contact = {"x": 136, "y": 183, "kind": "narrow", "part": "larynx"}
        focus = ["larynx"]
        front = front_view(52, 10, False, "upper lower")

    shapes = [velum(nasal), {"role": "tongue", "part": "tongueBody", "d": tongue_path(tongue)}, lower_teeth(jaw)]
    shapes += lips_side(lips["opening"], lips["protrusion"], jaw, lips["mode"])

    # Airflow.
    blocked = manner in ("plosive", "affricate", "nasal")
    stop_x = contact["x"] if blocked and contact else None
    if place == "bilabial" and blocked:
        stop_x = 40
    if place == "labiodental":
        air = oral_air(tongue, None, exit_y=104)
    else:
        air = oral_air(tongue, stop_x)
    if place == "glottal":
        air = oral_air(tongue, None, exit_y=106)
    shapes += air_shapes(air, "air")
    if blocked and contact:
        shapes.append(closure_bar((air[-1][0] - 8, air[-1][1])))
    if nasal:
        shapes += air_shapes(nasal_air(), "nasalAir")
    if manner in ("fricative", "affricate") and contact:
        shapes.append(turbulence((contact["x"] - 6, contact["y"] + 6) if place != "glottal" else (contact["x"] + 2, contact["y"] - 10)))
    shapes += glottis(voiced)
    if contact:
        shapes.append({"role": "contact", "part": contact["part"], "d": f"M{fmt(contact['x'] - 4)},{fmt(contact['y'])} a4,4 0 1,0 8,0 a4,4 0 1,0 -8,0"})
    if voiced:
        focus.append("larynx")
    return {"side": shapes, "front": front, "focus": focus, "contact": contact}


def build() -> dict:
    phonemes = {}
    for sym, *_ in PHONEMES:
        cls = LESSONS[sym]["cls"]
        if cls["type"] == "vowel":
            d = vowel_diagram(cls["height"], cls["backness"], cls["rounded"], cls["rhotic"])
            d["voiced"] = True
            d["nasal"] = False
        elif cls["type"] == "diphthong":
            d = diphthong_diagram(cls["start"], cls["end"])
            d["voiced"] = True
            d["nasal"] = False
        else:
            d = consonant_diagram(sym, cls["place"], cls["manner"], cls["voiced"])
            d["voiced"] = cls["voiced"]
            d["nasal"] = cls["manner"] == "nasal"
        phonemes[sym] = d
    # Vowel chart positions (0..1) for the quadrilateral.
    chart = {}
    for sym, *_ in PHONEMES:
        cls = LESSONS[sym]["cls"]
        if cls["type"] == "vowel":
            chart[sym] = {"h": HEIGHT[cls["height"]], "b": BACK[cls["backness"]], "round": cls["rounded"], "rhotic": cls["rhotic"]}
        elif cls["type"] == "diphthong":
            s, e = QUAL[cls["start"]], QUAL[cls["end"]]
            chart[sym] = {"h": HEIGHT[s[0]], "b": BACK[s[1]], "h2": HEIGHT[e[0]], "b2": BACK[e[1]], "round": s[2]}
    return {"version": 1, "viewBox": [200, 200], "frontViewBox": [200, 120], "base": base_shapes(),
            "labels": LABELS, "phonemes": phonemes, "vowelChart": chart}


# ------------------------------------------------------------------------------------------ preview

PREVIEW = {
    "outline": 'fill="none" stroke="#9aa0a6" stroke-width="1.4"',
    "bone": 'fill="#d7cfc2" stroke="#8d8578" stroke-width="1"',
    "teeth": 'fill="#f6f3ea" stroke="#8d8578" stroke-width="0.9"',
    "lips": 'fill="#d98c8c" stroke="#a65b5b" stroke-width="1"',
    "tongue": 'fill="#e8a3a3" stroke="#b35f5f" stroke-width="1.2"',
    "ghost": 'fill="none" stroke="#b35f5f" stroke-width="1.2" stroke-dasharray="3 2"',
    "velum": 'fill="#c98a8a" stroke="#a65b5b" stroke-width="1"',
    "air": 'fill="none" stroke="#3f7cf0" stroke-width="1.8" stroke-dasharray="4 3"',
    "airHead": 'fill="#3f7cf0"',
    "nasalAir": 'fill="none" stroke="#1aa37a" stroke-width="1.8" stroke-dasharray="4 3"',
    "nasalAirHead": 'fill="#1aa37a"',
    "glide": 'fill="none" stroke="#3f7cf0" stroke-width="1.6"',
    "glideHead": 'fill="#3f7cf0"',
    "turb": 'fill="none" stroke="#3f7cf0" stroke-width="1.2"',
    "block": 'fill="none" stroke="#e5484d" stroke-width="2.2"',
    "glottis": 'fill="none" stroke="#e5484d" stroke-width="1.4"',
    "contact": 'fill="none" stroke="#e5484d" stroke-width="1.6"',
    "mouth": 'fill="#3a1e24"',
}


def to_svg(shapes: list[dict], box: tuple[int, int], title: str) -> str:
    body = "".join(f'<path d="{s["d"]}" {PREVIEW[s["role"]]}/>' for s in shapes)
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {box[0]} {box[1]}" width="{box[0] * 2}" height="{box[1] * 2}">'
            f'<rect width="100%" height="100%" fill="#1b1d22"/>{body}'
            f'<text x="4" y="14" font-size="12" fill="#fff" font-family="DejaVu Sans">{title}</text></svg>')


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--svg", type=Path, help="also write SVG previews into this directory")
    args = ap.parse_args()
    data = build()
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(data, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")
    print(f"{OUT}: {len(data['phonemes'])} phonemes, {OUT.stat().st_size // 1024} KB")
    if args.svg:
        args.svg.mkdir(parents=True, exist_ok=True)
        for i, (sym, d) in enumerate(data["phonemes"].items()):
            (args.svg / f"{i:02d}_side.svg").write_text(to_svg(data["base"] + d["side"], (200, 200), f"/{sym}/"))
            (args.svg / f"{i:02d}_front.svg").write_text(to_svg(d["front"], (200, 120), f"/{sym}/"))


if __name__ == "__main__":
    main()
