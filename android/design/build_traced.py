# 用描出来的叶子轮廓 + 拟合的圆，生成完整徽章 SVG（几种棕色配色）
import json
g = json.load(open('geo.json'))
leaf = open('leaf_path.txt').read()
ring_w = 1.6                      # 细环线宽（原图约 1~2 像素）
R = g['rr'] + ring_w / 2 + 1.0     # 整个徽章外半径
vx, vy = g['rcx'] - R, g['rcy'] - R

def badge(outer, ring, band, disc, leaf_fill, outline, defs=''):
    return f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="{vx:.2f} {vy:.2f} {2*R:.2f} {2*R:.2f}">
  <defs>{defs}</defs>
  <circle cx="{g['rcx']:.2f}" cy="{g['rcy']:.2f}" r="{R:.2f}" fill="{outer}"/>
  <circle cx="{g['rcx']:.2f}" cy="{g['rcy']:.2f}" r="{g['rr'] - ring_w/2:.2f}" fill="{band}"/>
  <circle cx="{g['rcx']:.2f}" cy="{g['rcy']:.2f}" r="{g['rr']:.2f}" fill="none" stroke="{ring}" stroke-width="{ring_w}"/>
  <circle cx="{g['cx']:.2f}" cy="{g['cy']:.2f}" r="{g['rd']:.2f}" fill="{disc}"/>
  <path d="{leaf}" fill="{leaf_fill}" fill-rule="evenodd" stroke="{outline}" stroke-width="0.9" stroke-linejoin="round" paint-order="stroke"/>
</svg>'''

GRAD = f'''<radialGradient id="d" gradientUnits="userSpaceOnUse" cx="{g['cx']-14:.1f}" cy="{g['cy']-20:.1f}" r="{g['rd']*1.5:.1f}"><stop offset="0" stop-color="#8E6436"/><stop offset=".55" stop-color="#6B4724"/><stop offset="1" stop-color="#4A3017"/></radialGradient>
  <linearGradient id="gl" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#F6E8CB"/><stop offset="1" stop-color="#D6B482"/></linearGradient>'''

variants = {
    # 原图配色（用来核对形状）
    "ref": badge("#FFFFFF", "#9E0E14", "#FFFFFF", "#9E0E14", "#FFFFFF", "#9E0E14"),
    # A：原图的明暗关系，红换成棕
    "A": badge("#FBF6EC", "#6B4724", "#FBF6EC", "url(#d)", "#FBF3E4", "#6B4724", GRAD),
    # B：浅底深叶
    "B": badge("#FFFFFF", "#8A6534", "#FFFFFF", "#EFE0C4", "#6B4724", "#EFE0C4"),
    # C：深咖底浅金叶（呼应 App 主色）
    "C": badge("#2A1F14", "#C9A46C", "#2A1F14", "#3A2A1B", "url(#gl)", "#C9A46C", GRAD),
}
for k, v in variants.items():
    open(f"traced_{k}.svg", "w").write(v)
print('viewBox', vx, vy, 2 * R)
