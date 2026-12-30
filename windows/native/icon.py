"""Rasterize the Android launcher foreground (requires Pillow)."""
from pathlib import Path
from xml.etree import ElementTree as ET
import re
from PIL import Image, ImageDraw

here = Path(__file__).resolve().parent
drawable = here.parents[1] / 'android/res/drawable'
ns = '{http://schemas.android.com/apk/res/android}'
logo = ET.parse(drawable / 'ic_logo.xml').getroot()
path = logo.find('path')
inset = float(ET.parse(drawable / 'ic_launcher_foreground.xml').getroot().get(ns+'inset').strip('%')) / 100
bg = ET.parse(drawable / 'ic_launcher_background.xml').find('solid').get(ns+'color')
size = 2048
scale = size * (1-2*inset) / float(logo.get(ns+'viewportWidth'))
width = round(scale * float(path.get(ns+'strokeWidth')))
color = path.get(ns+'strokeColor')
im = Image.new('RGBA', (size,size))
draw = ImageDraw.Draw(im)
draw.rounded_rectangle((0,0,size-1,size-1), radius=size//4, fill=bg)
for segment in path.get(ns+'pathData').split('M')[1:]:
    x,y,*rest = [round(size*inset+float(v)*scale) for v in re.findall(r'[\d.]+',segment)]
    r = width//2
    if 'V' in segment:
        end = x,rest[0]
        draw.line((x,y,*end), fill=color, width=width)
    else:
        # The logo has one lower semicircular arc between the two caps.
        assert 'A7.5,7.5 0,0 0,' in segment
        end = rest[-2],rest[-1]
        radius = (end[0]-x)//2
        draw.arc((x-r,y-radius-r,end[0]+r,y+radius+r),0,180,fill=color,width=width)
    for a,b in [(x,y),end]:
        draw.ellipse((a-r,b-r,a+r,b+r),fill=color)
im.save(here/'app.ico',sizes=[(n,n) for n in (16,20,24,32,40,48,64,128,256)])
(here/'app.rgba').write_bytes(im.resize((48,48),Image.Resampling.LANCZOS).tobytes())
