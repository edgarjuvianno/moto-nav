#!/usr/bin/env python3
"""Writes the RYDNEX launcher icons, notification icon and splash art into the
Android resource folders, from the geometry in gen.py.

Usage: python3 design/rydnex/android_res.py   (from anywhere; needs rsvg-convert and magick)"""
import os
import subprocess
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen  # noqa: E402

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..', 'android'))
BRANDING = os.path.join(ROOT, 'libs', 'branding', 'src', 'main', 'res')
LINK = os.path.join(ROOT, 'motolink', 'src', 'main', 'res')
APP = os.path.join(ROOT, 'app', 'src', 'main', 'res')

NS = ('xmlns:android="http://schemas.android.com/apk/res/android" '
      'xmlns:aapt="http://schemas.android.com/aapt"')


def argb(hex_rgb, alpha=1.0):
  return f'#{round(alpha * 255):02X}{hex_rgb.lstrip("#").upper()}'


def gradient(kind, stops, **pos):
  attrs = ' '.join(f'android:{k}="{v:.2f}"' for k, v in pos.items())
  items = ''.join(f'\n          <item android:offset="{o}" android:color="{c}"/>' for o, c in stops)
  return (f'\n      <aapt:attr name="android:fillColor">\n        <gradient android:type="{kind}" {attrs}>'
          f'{items}\n        </gradient>\n      </aapt:attr>\n    ')


def path(d, fill=None, grad=None, extra=''):
  if grad:
    return f'  <path android:pathData="{d}"{extra}>{grad}</path>\n'
  return f'  <path android:fillColor="{fill}" android:pathData="{d}"{extra}/>\n'


def vector(size, body, dp=None):
  dp = dp or size
  return (f'<?xml version="1.0" encoding="utf-8"?>\n<vector {NS}\n    android:width="{dp}dp"\n'
          f'    android:height="{dp}dp"\n    android:viewportWidth="{size}"\n    android:viewportHeight="{size}">\n'
          f'{body}</vector>\n')


def group(transform, body):
  tx, ty, s = transform
  return (f'  <group android:translateX="{tx:.3f}" android:translateY="{ty:.3f}" android:scaleX="{s:.5f}" '
          f'android:scaleY="{s:.5f}">\n' + ''.join('  ' + line + '\n' for line in body.splitlines()) + '  </group>\n')


def fit(bbox, bx, by, bw, bh):
  x0, y0, x1, y1 = bbox
  s = min(bw / (x1 - x0), bh / (y1 - y0))
  return bx + (bw - (x1 - x0) * s) / 2 - x0 * s, by + (bh - (y1 - y0) * s) / 2 - y0 * s, s


def bbox_of(shape):
  pts = [p for sub in shape for op in sub for p in op[1:]]
  xs, ys = [p[0] for p in pts], [p[1] for p in pts]
  return min(xs), min(ys), max(xs), max(ys)


def mark_body(link, blades, colored):
  white, slash = gen.d_of(gen.MARK_WHITE), gen.d_of(gen.MARK_SLASH)
  bl = gen.d_of(blades)
  if colored:
    bx0, _, bx1, _ = bbox_of(blades)
    wx0, wy0, wx1, wy1 = bbox_of(gen.MARK_WHITE)
    sx0, sy0, sx1, sy1 = bbox_of(gen.MARK_SLASH)
    red = gen.RED
    s = path(bl, grad=gradient('linear', [(0, argb(red, 0.35)), (0.35, argb(red)), (1, '#FFFF2A2A')],
                               startX=bx0, startY=0, endX=bx1, endY=0))
    s += path(slash, grad=gradient('linear', [(0, '#FFFF3B3B'), (0.5, argb(red)), (1, '#FFA30008')],
                                   startX=sx0 + 0.2 * (sx1 - sx0), startY=sy0, endX=sx0 + 0.6 * (sx1 - sx0), endY=sy1))
    s += path(white, grad=gradient('linear', [(0, '#FFFFFFFF'), (0.45, '#FFF1F2F4'), (0.75, '#FFC9CDD3'),
                                              (1, '#FF9DA3AB')],
                                   startX=wx0, startY=wy0, endX=wx0 + 0.55 * (wx1 - wx0), endY=wy1))
  else:
    flat = colored is None
    s = path(bl, '#FFE10600' if flat else '#FFFFFFFF')
    s += path(slash, '#FFE10600' if flat else '#FFFFFFFF')
    s += path(white, '#FFFFFFFF')
  if link:
    s += (f'  <path android:pathData="{gen.arcs_d()}" android:strokeColor="{"#FFFFFFFF" if colored is False else argb(gen.RED)}" '
          f'android:strokeWidth="8" android:strokeLineCap="round" android:fillColor="#00000000"/>\n')
  return s


# Adaptive icon canvas is 108dp, the launcher shows the middle 72dp; the design
# tile (gen.app_icon) is that visible 72dp square.
VIS0, VIS = 18.0, 72.0


def icon_transform(link):
  bbox = gen.ICON_LINK_BBOX if link else gen.ICON_BBOX
  return fit(bbox, VIS0 + 0.07 * VIS, VIS0 + 0.16 * VIS, 0.86 * VIS, 0.64 * VIS)


def foreground(link, colored):
  return vector(108, group(icon_transform(link), mark_body(link, gen.ICON_BLADES, colored)))


def background(gradients):
  if not gradients:
    return vector(108, path('M0,0h108v108h-108z', argb(gen.ONYX)))
  onyx = argb(gen.ONYX)
  s = path('M0,0h108v108h-108z', grad=gradient('radial', [(0, '#FF2A2D33'), (0.55, onyx), (1, '#FF040406')],
                                               centerX=VIS0 + 0.25 * VIS, centerY=VIS0 + 0.1 * VIS,
                                               gradientRadius=0.9 * VIS))
  s += path('M0,57.6 L57.6,0 L75.6,0 L0,75.6 Z', '#0BFFFFFF')
  s += path('M0,0h108v108h-108z', grad=gradient('radial', [(0, argb(gen.RED, 0.75)), (0.6, argb(gen.RED, 0.12)),
                                                           (1, argb(gen.RED, 0))],
                                               centerX=VIS0 + VIS, centerY=VIS0 + VIS, gradientRadius=0.55 * VIS))
  a, b = 36 + 1.62 * VIS - 108, 36 + 1.70 * VIS - 108
  s += path(f'M{a:.2f},108 L108,{a:.2f} L108,{b:.2f} L{b:.2f},108 Z',
            grad=gradient('linear', [(0, argb(gen.RED, 0)), (1, argb(gen.RED))], startX=a, startY=108, endX=108,
                          endY=a))
  return vector(108, s)


def notification_icon():
  """Status bar icons are alpha-only: the R without speed blades, white."""
  shape = gen.MARK_WHITE + gen.MARK_SLASH
  bbox = bbox_of(shape)
  body = path(gen.d_of(gen.MARK_WHITE), '#FFFFFFFF') + path(gen.d_of(gen.MARK_SLASH), '#FFFFFFFF')
  return vector(24, group(fit(bbox, 1, 1, 22, 22), body))


def logo():
  """In-app logo (About, map help button): flat colours, readable on light backgrounds; tinted in dark theme."""
  body = path(gen.d_of(gen.ICON_BLADES), argb(gen.RED)) + path(gen.d_of(gen.MARK_SLASH), argb(gen.RED))
  body += path(gen.d_of(gen.MARK_WHITE), '#FF2A2E35')
  return vector(24, group(fit(gen.ICON_BBOX, 0.5, 0.5, 23, 23), body))


def write(path_, text):
  os.makedirs(os.path.dirname(path_), exist_ok=True)
  with open(path_, 'w') as f:
    f.write(text)


def adaptive(fg, bg, mono):
  return ('<?xml version="1.0" encoding="utf-8"?>\n'
          '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
          f'  <background android:drawable="@drawable/{bg}"/>\n'
          f'  <foreground android:drawable="@drawable/{fg}"/>\n'
          f'  <monochrome android:drawable="@drawable/{mono}"/>\n'
          '</adaptive-icon>\n')


def splash_webp():
  gen_dir = os.path.dirname(os.path.abspath(__file__))
  for dark in (True, False):
    for bg in (False, True):
      gen.splash(dark, backdrop_only=bg)
      name = f'splash_{"dark" if dark else "light"}{"_bg" if bg else ""}'
      out = os.path.join(APP, 'drawable-nodpi', f'moto_{name}.webp')
      png = subprocess.run(['rsvg-convert', os.path.join(gen_dir, name + '.svg')], check=True,
                           capture_output=True).stdout
      subprocess.run(['magick', '-', '-strip', '-quality', '90', out], input=png, check=True)


if __name__ == '__main__':
  # Main app (libs/branding): gradients need API 24, flat fallbacks below that.
  for d, colored in (('drawable', None), ('drawable-v24', True)):
    write(os.path.join(BRANDING, d, 'ic_rydnex_foreground.xml'), foreground(False, colored))
    write(os.path.join(BRANDING, d, 'ic_rydnex_background.xml'), background(colored))
  write(os.path.join(BRANDING, 'drawable', 'ic_rydnex_monochrome.xml'), foreground(False, False))
  for name in ('ic_splash', 'ic_splash_system'):
    write(os.path.join(BRANDING, 'drawable', name + '.xml'), notification_icon())
  write(os.path.join(BRANDING, 'drawable', 'logo.xml'), logo())
  for name in ('ic_launcher', 'ic_launcher_round'):
    write(os.path.join(BRANDING, 'mipmap-anydpi-v26', name + '.xml'),
          adaptive('ic_rydnex_foreground', 'ic_rydnex_background', 'ic_rydnex_monochrome'))

  # RYDNEX LINK phone app: minSdk 31, so gradients are always available.
  write(os.path.join(LINK, 'drawable', 'ic_launcher_foreground.xml'), foreground(True, True))
  write(os.path.join(LINK, 'drawable', 'ic_launcher_background.xml'), background(True))
  write(os.path.join(LINK, 'drawable', 'ic_launcher_monochrome.xml'), foreground(True, False))
  write(os.path.join(LINK, 'mipmap-anydpi', 'ic_launcher.xml'),
        adaptive('ic_launcher_foreground', 'ic_launcher_background', 'ic_launcher_monochrome'))

  splash_webp()
