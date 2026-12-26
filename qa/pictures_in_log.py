"""Prints the walk's pictures into the job log as small sheets (base64 JPEG), for looking at a run without its files."""
import base64, io, pathlib, sys, textwrap
from PIL import Image, ImageDraw

W, COLS, ROWS = 300, 6, 2
files = sorted(p for p in pathlib.Path(sys.argv[1]).rglob("*.png") if len(sys.argv) < 3 or any(w in str(p) for w in sys.argv[2:]))
for n in range(0, len(files), COLS * ROWS):
    part = [(p, Image.open(p).convert("RGB")) for p in files[n:n + COLS * ROWS]]
    part = [(p, i.resize((W, i.height * W // i.width))) for p, i in part]
    h = max(i.height for _, i in part) + 16
    sheet = Image.new("RGB", (COLS * (W + 8), (len(part) + COLS - 1) // COLS * h), (205, 210, 216))
    draw = ImageDraw.Draw(sheet)
    for k, (p, i) in enumerate(part):
        x, y = k % COLS * (W + 8), k // COLS * h
        draw.text((x + 2, y + 1), f"{p.parent.name}/{p.stem}", fill=(0, 0, 0)); sheet.paste(i, (x, y + 14))
    out = io.BytesIO(); sheet.save(out, "JPEG", quality=62)
    print(f"SHEET {n // (COLS * ROWS)} BEGIN")
    print("\n".join("IMG:" + line for line in textwrap.wrap(base64.b64encode(out.getvalue()).decode(), 4000)))
    print("SHEET END", flush=True)
