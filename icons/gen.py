import os
from playwright.sync_api import sync_playwright

# ---- 图形定义（432 x 432 画布，内容都落在中央 288 的安全区内） ----
def marks(kind):
    if kind == "mono":
        b1 = b2 = b3 = "#ffffff"
        line = "#ffffff"; line_op = ".55"
        dot = "#ffffff"; txt = "#ffffff"; txt_op = ".40"
        r1 = ".20"; r2 = ".20"; r3 = ".20"
    else:
        b1, b2, b3 = "#5f6ae8", "#8b93ff", "#eef1f8"
        line = "#e9edf6"; line_op = ".38"
        dot = "#3ddc84"; txt = "#ffffff"; txt_op = ".17"
        r1 = r2 = ".26"; r3 = ".26"

    defs = f"""
    <defs>
      <linearGradient id="g1" x1="0" y1="285" x2="0" y2="332" gradientUnits="userSpaceOnUse">
        <stop offset="0" stop-color="{b1}" stop-opacity="{r1}"/><stop offset="1" stop-color="{b1}" stop-opacity="0"/>
      </linearGradient>
      <linearGradient id="g2" x1="0" y1="285" x2="0" y2="332" gradientUnits="userSpaceOnUse">
        <stop offset="0" stop-color="{b2}" stop-opacity="{r2}"/><stop offset="1" stop-color="{b2}" stop-opacity="0"/>
      </linearGradient>
      <linearGradient id="g3" x1="0" y1="285" x2="0" y2="332" gradientUnits="userSpaceOnUse">
        <stop offset="0" stop-color="{b3}" stop-opacity="{r3}"/><stop offset="1" stop-color="{b3}" stop-opacity="0"/>
      </linearGradient>
    </defs>"""

    refl = f"""
    <rect x="112" y="285" width="56" height="47" rx="10" fill="url(#g1)"/>
    <rect x="188" y="285" width="56" height="47" rx="10" fill="url(#g2)"/>
    <rect x="264" y="285" width="56" height="47" rx="10" fill="url(#g3)"/>"""

    body = f"""
    <rect x="112" y="212" width="56" height="70" rx="14" fill="{b1}"/>
    <rect x="188" y="174" width="56" height="108" rx="14" fill="{b2}"/>
    <rect x="264" y="126" width="56" height="156" rx="14" fill="{b3}"/>
    <rect x="86" y="282" width="260" height="6" rx="3" fill="{line}" fill-opacity="{line_op}"/>
    <circle cx="292" cy="108" r="11" fill="{dot}"/>
    <text x="219" y="352" text-anchor="middle" font-family="DejaVu Sans, Noto Sans, sans-serif"
          font-size="24" font-weight="bold" letter-spacing="5" fill="{txt}" fill-opacity="{txt_op}">GROUND UP</text>"""
    return defs + refl + body


def svg(kind, size, legacy=False):
    bg = ""
    if legacy:
        r = round(size * 0.235)
        bg = f'<rect x="0" y="0" width="432" height="432" rx="{round(432*0.235)}" fill="#0B0D12"/>'
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 432 432" '
            f'width="{size}" height="{size}">{bg}{marks(kind)}</svg>')


SIZES = {"mdpi": (48, 108), "hdpi": (72, 162), "xhdpi": (96, 216),
         "xxhdpi": (144, 324), "xxxhdpi": (192, 432)}

os.makedirs("out", exist_ok=True)
with sync_playwright() as pw:
    b = pw.chromium.launch()
    page = b.new_page(viewport={"width": 1200, "height": 1200}, device_scale_factor=1)
    page.set_content("<html><body style='margin:0;background:transparent'><div id='host'></div></body></html>")

    def shot(kind, size, path, legacy=False):
        page.evaluate("(html) => { document.getElementById('host').innerHTML = html; }", svg(kind, size, legacy))
        page.wait_for_timeout(60)
        page.locator("#host svg").screenshot(path=path, omit_background=True)

    for d, (legacy_size, fg_size) in SIZES.items():
        shot("normal", legacy_size, f"out/ic_launcher_{d}.png", legacy=True)
        shot("normal", fg_size, f"out/ic_launcher_foreground_{d}.png")
        shot("mono", fg_size, f"out/ic_launcher_monochrome_{d}.png")
    # 预览用大图
    shot("normal", 512, "out/preview_512.png", legacy=True)
    shot("mono", 432, "out/preview_mono_432.png")
    b.close()
print("done", sorted(os.listdir("out")))
