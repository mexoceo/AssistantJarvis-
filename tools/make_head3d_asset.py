#!/usr/bin/env python3
"""Phone 3D head mesh asset banao: PC wala asal MediaPipe face model
(core/face_model.obj, Apache-2.0) + cranium/neck (core/avatar_mesh.py)
ko compact binary me phone/res/raw/head3d.bin likho.

Format (big-endian, Java DataInputStream):
  int magic 'H3D1', int nv, int nf, int nFace
  float verts[nv*3], normals[nv*3], jaw[nv], fade[nv]
  int faces[nf*3]
  float eyeL[3], eyeR[3], lip[3]
"""
import struct
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "pc-full" / "Mexo-JARVIS-PC-Full"))
from core.avatar_mesh import get_head_mesh  # noqa: E402

m = get_head_mesh()
verts, normals = m["verts"], m["normals"]
jaw, fade, faces = m["jaw"], m["fade"], m["faces"]
eye_l = verts[m["landmarks"]["eye_l"]].mean(0)
eye_r = verts[m["landmarks"]["eye_r"]].mean(0)

out = ROOT / "phone" / "res" / "raw" / "head3d.bin"
out.parent.mkdir(parents=True, exist_ok=True)
with open(out, "wb") as f:
    f.write(struct.pack(">4siii", b"H3D1", len(verts), len(faces), m["n_face"]))
    f.write(verts.astype(">f4").tobytes())
    f.write(normals.astype(">f4").tobytes())
    f.write(jaw.astype(">f4").tobytes())
    f.write(fade.astype(">f4").tobytes())
    f.write(faces.astype(">i4").tobytes())
    f.write(eye_l.astype(">f4").tobytes())
    f.write(eye_r.astype(">f4").tobytes())
    f.write(m["lip_centre"].astype(">f4").tobytes())
print(out, out.stat().st_size, "bytes,", len(verts), "verts,", len(faces), "tris")
