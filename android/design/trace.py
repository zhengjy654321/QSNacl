# 从参考图描出叶子轮廓（矢量），圆盘和细环用几何圆拟合，然后换成棕色系
import numpy as np
from PIL import Image, ImageFilter
import potrace

S = 8  # 放大倍数（在放大、平滑后的图上描边，曲线更顺）
STRETCH = 1.103  # 参考图被横向拉伸了约 10.3%（圆盘拟合成椭圆 rx/ry=1.103），先还原成正圆
src = Image.open('ref.png').convert('RGB')
W0, H0 = src.size
big = src.resize((round(W0 * S / STRETCH), H0 * S), Image.LANCZOS).filter(ImageFilter.GaussianBlur(S * 0.35))
a = np.asarray(big).astype(float)
R, G, B = a[..., 0], a[..., 1], a[..., 2]
red = (G < 128) & (R - G > 40)             # 红与白的中间值为界：边缘位置最准，不会把红色描粗
a2 = np.asarray(src.resize((round(W0 * S / STRETCH), H0 * S), Image.LANCZOS)).astype(float)
redish = (a2[..., 0] - a2[..., 1] > 28)    # 找细环用：细环很淡，阈值放低
H, W = red.shape

# ---- 圆盘：腐蚀掉细线，剩下的大块红色就是圆盘 ----
redimg = Image.fromarray((red * 255).astype(np.uint8))
core = np.asarray(redimg.filter(ImageFilter.MinFilter(2 * S + 1))) > 0
ys, xs = np.nonzero(core)
top, bottom, right = ys.min(), ys.max(), xs.max()
r_disc = (bottom - top) / 2 + S          # 腐蚀掉了一圈，补回
cy = (top + bottom) / 2
cx = right + S - r_disc
# 上面只是粗估；再沿射线找圆盘外缘（最后一个红点，外面紧接白带），做稳健圆拟合
pts = []
c0x, c0y = 74.5 / STRETCH * S, 79.5 * S
for deg in range(0, 360, 2):
    if 150 <= deg <= 215:       # 左侧叶子伸出圆盘处，跳过
        continue
    ang = np.radians(deg)
    last = None
    for rad in np.arange(35 * S, 66 * S, 1.0):
        x, y = int(c0x + rad * np.cos(ang)), int(c0y + rad * np.sin(ang))
        if not (0 <= x < W - 2 * S and 0 <= y < H - 2 * S):
            last = None; break
        if red[y, x]:
            last = (x, y)
        elif last is not None:
            # 要求后面至少 3 个原图像素都是白的（确认是白带而不是叶脉缝隙）
            ok = True
            for k2 in range(1, 3 * S):
                x2, y2 = int(c0x + (rad + k2) * np.cos(ang)), int(c0y + (rad + k2) * np.sin(ang))
                if 0 <= x2 < W and 0 <= y2 < H and red[y2, x2]:
                    ok = False; break
            if ok:
                break
            last = None if not red[y, x] else last
    if last is not None:
        pts.append(last)
pts = np.array(pts, float)
px, py = pts[:, 0], pts[:, 1]
for it in range(4):
    A = np.c_[2 * px, 2 * py, np.ones_like(px)]
    sol, *_ = np.linalg.lstsq(A, px ** 2 + py ** 2, rcond=None)
    cx, cy = sol[0], sol[1]
    r_disc = np.sqrt(sol[2] + cx ** 2 + cy ** 2)
    res = np.abs(np.hypot(px - cx, py - cy) - r_disc)
    keep = res < max(1.0 * S, np.percentile(res, 75))
    px, py = px[keep], py[keep]
print('disc pts', len(px), 'disc center', cx / S, cy / S, 'r', r_disc / S)

# ---- 细环：从圆盘中心向外打射线，越过白带后遇到的第一个红点就在细环上 ----
pts = []
for deg in range(0, 360, 2):
    if 140 <= deg <= 230:      # 左侧有伸出圆盘的叶子，跳过
        continue
    ang = np.radians(deg)
    for rad in np.arange(r_disc + 8 * S, r_disc + 40 * S, 1.0):
        x, y = int(cx + rad * np.cos(ang)), int(cy + rad * np.sin(ang))
        if not (0 <= x < W - 6 * S and 0 <= y < H):
            break
        if redish[y, x]:
            pts.append((x, y)); break
pts = np.array(pts, float)
px, py = pts[:, 0], pts[:, 1]
for it in range(4):
    A = np.c_[2 * px, 2 * py, np.ones_like(px)]
    sol, *_ = np.linalg.lstsq(A, px ** 2 + py ** 2, rcond=None)
    rcx, rcy = sol[0], sol[1]
    rr = np.sqrt(sol[2] + rcx ** 2 + rcy ** 2)
    res = np.abs(np.hypot(px - rcx, py - rcy) - rr)
    keep = res < max(1.5 * S, np.percentile(res, 80))
    px, py = px[keep], py[keep]
print('ring pts', len(px))
# 细环中心线 = 内缘 + 半个线宽；线宽在下面估计
yy, xx = np.nonzero(redish)
qx, qy = xx.astype(float), yy.astype(float)
near = np.abs(np.hypot(qx - rcx, qy - rcy) - rr) < 4 * S
qx, qy = qx[near], qy[near]
# 细环线宽：贴近圆的红点的径向分布
dd = np.hypot(qx - rcx, qy - rcy) - rr
ring_w = (np.percentile(dd, 95) - np.percentile(dd, 5))
rr = rr + ring_w / 2 if np.percentile(dd, 50) > 0 else rr
print('ring center', rcx / S, rcy / S, 'r', rr / S, 'width', ring_w / S)

# ---- 叶子：先把红线加粗一点封住缺口，再从白带出发连通，连上的都不是叶子 ----
k = S + 1
red_d = np.asarray(Image.fromarray((red * 255).astype(np.uint8)).filter(ImageFilter.MaxFilter(k if k % 2 else k + 1))) > 0
gx, gy = np.arange(W)[None, :], np.arange(H)[:, None]
inside_ring = np.hypot(gx - rcx, gy - rcy) < rr - ring_w / 2 - 0.5 * S
d_disc = np.hypot(gx - cx, gy - cy)
in_disc = d_disc <= r_disc - 1.6 * S
annulus = inside_ring & (d_disc > r_disc + 0.6 * S)   # 圆盘边界本身当作隔断
redish_d = np.asarray(Image.fromarray((redish * 255).astype(np.uint8)).filter(ImageFilter.MaxFilter(k if k % 2 else k + 1))) > 0
cand = (~red_d) & (~redish_d) & annulus
img = Image.fromarray((cand * 255).astype(np.uint8), "L").copy()
from PIL import ImageDraw
seeds = []
for ang in [a_ for a_ in np.linspace(0, 2 * np.pi, 180, endpoint=False) if not (np.radians(130) <= a_ <= np.radians(240))]:
    rad = (r_disc + rr) / 2
    x, y = int(cx + rad * np.cos(ang)), int(cy + rad * np.sin(ang))
    if 0 <= x < W and 0 <= y < H and img.getpixel((x, y)) == 255:
        ImageDraw.floodfill(img, (x, y), 128)
        seeds.append((x, y))
band = np.asarray(img) == 128
band_d = np.asarray(Image.fromarray((band * 255).astype(np.uint8)).filter(ImageFilter.MaxFilter(k if k % 2 else k + 1))) > 0
outer_leaf = (~redish) & annulus & ~band_d
rim = (~in_disc) & (~annulus) & inside_ring          # 被留出来的圆盘边缘窄带
grow = np.asarray(Image.fromarray((outer_leaf * 255).astype(np.uint8)).filter(ImageFilter.MaxFilter(4 * S + 1))) > 0
leaves = ((~red) & in_disc) | outer_leaf | ((~red) & rim & grow)

# ---- 左侧伸出圆盘的那片大叶：原图这里太模糊，按原图坐标手工描出圆盘外的部分 ----
def bez(p0, p1, p2, p3, n=40):
    out = []
    for i in range(n + 1):
        t = i / n; u = 1 - t
        out.append((u**3*p0[0] + 3*u*u*t*p1[0] + 3*u*t*t*p2[0] + t**3*p3[0],
                    u**3*p0[1] + 3*u*u*t*p1[1] + 3*u*t*t*p2[1] + t**3*p3[1]))
    return out
P = []
P += bez((2.0, 76.6), (8.0, 77.8), (16.0, 78.4), (24.5, 79.0))     # 上缘：叶尖 → 圆盘边（与盘内的上缘接平）
P += [(30.0, 79.6), (31.0, 100.5)]                                   # 伸进圆盘一点，和盘内部分接上
P += bez((27.0, 102.2), (19.0, 100.8), (11.0, 95.5), (6.6, 88.5))   # 下缘：圆盘边 → 叶尖
P += bez((6.6, 88.5), (4.2, 84.6), (2.6, 80.4), (2.0, 76.6))
poly = Image.new('L', (W, H), 0)
ImageDraw.Draw(poly).polygon([(x / STRETCH * S, y * S) for x, y in P], fill=255)
poly = np.asarray(poly) > 0
outside = d_disc > r_disc - 2.5 * S
leaves = (leaves & ~outside) | (poly & outside) | (leaves & poly)
# 叶脉延伸到圆盘外的一小段（原图中脉从 x≈21 开始）
vein = Image.new('L', (W, H), 0)
ImageDraw.Draw(vein).line([(21 / STRETCH * S, 84.4 * S), (26 / STRETCH * S, 85.2 * S)], fill=255, width=int(1.3 * S))
leaves = leaves & ~(np.asarray(vein) > 0)
# 去掉很小的噪点
print('leaf pixels', leaves.sum(), 'seeds', len(seeds))
Image.fromarray((leaves * 255).astype(np.uint8)).save('leaves_mask.png')

# ---- 描边成矢量 ----
bm = potrace.Bitmap(~leaves)
plist = bm.trace(turdsize=25 * S * S, turnpolicy=potrace.POTRACE_TURNPOLICY_MINORITY, alphamax=1.1, opticurve=True, opttolerance=0.3)
def f(p):
    return f"{p.x / S:.2f},{p.y / S:.2f}"
parts = []
for curve in plist:
    parts.append("M" + f(curve.start_point))
    for seg in curve.segments:
        if seg.is_corner:
            parts.append("L" + f(seg.c) + " L" + f(seg.end_point))
        else:
            parts.append("C" + f(seg.c1) + " " + f(seg.c2) + " " + f(seg.end_point))
    parts.append("Z")
leaf_d = " ".join(parts)
open('leaf_path.txt', 'w').write(leaf_d)
geo = dict(cx=cx / S, cy=cy / S, rd=r_disc / S, rcx=rcx / S, rcy=rcy / S, rr=rr / S, w=W0 / STRETCH, h=H0)
import json
json.dump(geo, open('geo.json', 'w'))
print('paths', len(plist), 'path length', len(leaf_d))
