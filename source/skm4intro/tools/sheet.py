"""Puts pictures of the film side by side: python3 tools/sheet.py out.png columns width picture..."""
import os, sys
from PIL import Image, ImageDraw
out, cols, w, files = sys.argv[1], int(sys.argv[2]), int(sys.argv[3]), sys.argv[4:]
ims = [Image.open(f).convert('RGB') for f in files]
h = round(w * ims[0].height / ims[0].width)
o = Image.new('RGB', (cols * w, (len(ims) + cols - 1) // cols * h))
d = ImageDraw.Draw(o)
for i, (f, im) in enumerate(zip(files, ims)):
    x, y = i % cols * w, i // cols * h
    o.paste(im.resize((w, h), Image.LANCZOS), (x, y))
    d.text((x + 4, y + 3), os.path.basename(f)[:-4], fill=(255, 220, 90))
o.save(out)
