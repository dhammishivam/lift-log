"""Builds shared/motion.json: movement patterns for the animated exercise figure, plus the rules
that map every exercise name to a pattern. The figure engine lives in shared/motion.js (web) and
composeApp/.../ui/Motion.kt (Android). Box is 240x220, figure faces right, floor top at y=207.
Run: python3 tools/motion_gen.py  (then tools/motion_sync.py writes it into the app and web page)."""
import json, math, pathlib
ROOT = pathlib.Path(__file__).resolve().parent.parent
T, UA, FA, TH, SH = 62, 34, 32, 46, 44
AY = 203  # ankle height when the foot is flat on the floor

def P(a, d, l): r = math.radians(d); return [round(a[0] + math.cos(r) * l, 1), round(a[1] + math.sin(r) * l, 1)]
def ang(a, b): return round(math.degrees(math.atan2(b[1] - a[1], b[0] - a[0])), 1)
def two(x): return [x, x] if not isinstance(x[0], list) else (x if len(x) == 2 else [x[0], x[0]])
def kf(hip, t=-90, f=None, l=None, h=None, a=None, ho=None, **kw):
    k = {"hip": [round(hip[0], 1), round(hip[1], 1)], "t": round(t, 1)}
    if f is not None: k["f"] = two(f)
    if l is not None: k["l"] = two(l)
    if h is not None: k["h"] = two(h)
    if a is not None: k["a"] = two(a)
    if ho: k["ho"] = ho
    for key, v in kw.items(): k[key] = v if not isinstance(v, (int, float)) else round(v, 1)
    if "fd" in k and not isinstance(k["fd"], list): k["fd"] = [k["fd"], k["fd"]]
    if "as_" in k: v = k.pop("as_"); k["as"] = v if isinstance(v, list) else [v, v]
    return k
def pat(k, **kw): d = {"k": k}; d.update(kw); return d
def sh_of(hip, t): return P(hip, t, T)
def hip_for(sh, t): return P(sh, t + 180, T)
def plank(ankle, sh_y, hand_x=None, facing=1):
    """Straight body from ankle to a shoulder at height sh_y. Returns hip, t, sh."""
    L = TH + SH + T - 2
    dy = sh_y - ankle[1]; dx = math.sqrt(max(0, L * L - dy * dy)) * facing
    sh = [ankle[0] + dx, sh_y]; a = ang(ankle, sh)
    hip = P(ankle, a, TH + SH - 2)
    return hip, a, [round(sh[0], 1), round(sh[1], 1)]

STAND = dict(hip=[120, 116], t=-89, f=[[126, AY], [120, AY]])
BENCH = [["r", 30, 150, 116, 8], ["r", 40, 158, 7, 49], ["r", 132, 158, 7, 49]]
SEAT = lambda x, y, w: [["r", x, y, w, 8], ["r", x + w // 2 - 4, y + 8, 8, 207 - y - 8]]
pats = {}

# ---- idle and stance ----
pats["idle"] = pat([kf(**STAND, ho="side"), kf([120, 117.5], -88, f=STAND["f"], ho="side")], dur=3200)
pats["neck"] = pat([kf(**STAND, ho="side", n=-22), kf(**STAND, ho="side", n=20)], dur=2400)

# ---- squat family (hold "auto": bar on back, dumbbells at sides, bodyweight arms forward) ----
sq_f = [[128, AY], [122, AY]]
pats["squat"] = pat([kf([118, 116], -88, f=sq_f), kf([96, 158], -52, f=sq_f)], hold="auto")
pats["squat_up"] = pat([kf([118, 116], -88, f=sq_f), kf([101, 160], -66, f=sq_f)], hold="chest")
pats["lunge"] = pat([kf([116, 114], -88, f=[[150, AY], [86, 196]], fd=[0, 38]), kf([114, 157], -86, f=[[150, AY], [86, 196]], fd=[0, 44])],
                    hold="auto", kn=["f", "d"])
box = [["r", 136, 166, 66, 41]]
pats["step_up"] = pat([kf([112, 118], -84, f=[[156, 162], [112, AY]]), kf([150, 76], -88, f=[[156, 162], [142, 140]], fd=[0, 30])],
                      hold="auto", sc=box)
pats["jump"] = pat([kf([100, 154], -58, f=sq_f, a=[[112, 112], [116, 116]]), kf([120, 92], -88, f=[[128, 178], [122, 180]], fd=[62, 62], a=[[-84, -86], [-80, -84]])],
                   vb=[-10, -46, 260, 266], dur=1500, prop="none", lw=1)
pats["jump_rope"] = pat([kf([120, 116], -88, f=sq_f, fd=[0, 0], a=[[96, 20], [92, 30]]), kf([120, 106], -88, f=[[128, 192], [122, 193]], fd=[50, 50], a=[[96, 20], [92, 30]])],
                        dur=900, prop="none")

# ---- hinge family ----
dl_f = [[124, AY], [118, AY]]
pats["deadlift"] = pat([kf([116, 116], -88, f=dl_f), kf([78, 160], -36, f=dl_f)], hold="side")
pats["rdl"] = pat([kf([116, 116], -88, f=dl_f), kf([82, 126], -28, f=dl_f)], hold="side")
pats["good_morning"] = pat([kf([116, 116], -88, f=dl_f), kf([84, 124], -16, f=dl_f)], hold="back")
pats["kb_swing"] = pat([kf([84, 128], -34, f=dl_f, a=[[104, 102], [100, 98]]), kf([118, 116], -88, f=dl_f, a=[[-2, -4], [2, 0]])], dur=1700)
pats["slam"] = pat([kf([118, 112], -90, f=dl_f, a=[[-92, -92], [-90, -90]]), kf([92, 148], -36, f=dl_f, a=[[76, 82], [80, 84]])], vb=[-12, -46, 264, 266], prop="ball", dur=1500)
hb = [56, 174]; hp = [118, 112]
pats["back_ext"] = pat([kf(hp, 100, f=[hb, [52, 175]], ho="cross", n=6), kf(hp, ang(hb, hp), f=[hb, [52, 175]], ho="cross")],
                       kn=["u", "u"], sc=[["l", 108, 132, 138, 104, 12], ["l", 42, 207, 62, 180, 4], ["l", 62, 180, 124, 124, 4], ["r", 44, 180, 20, 7]], prop="none")

# ---- clean / snatch / overhead ----
ohp_sh = sh_of([118, 116], -89)
over = [round(ohp_sh[0] + 2, 1), round(ohp_sh[1] - 65, 1)]
pats["ohp"] = pat([kf([118, 116], -89, f=dl_f, h=[[ohp_sh[0] + 14, ohp_sh[1] + 3], [ohp_sh[0] + 14, ohp_sh[1] + 1]]), kf([118, 116], -89, f=dl_f, h=[over, [over[0] - 3, over[1]]])],
                  vb=[-12, -30, 264, 242])
ssh = sh_of([108, 152], -93)
pats["seated_press"] = pat([kf([108, 152], -93, f=[[158, AY], [152, AY]], h=[[ssh[0] + 14, ssh[1] + 3], [ssh[0] + 14, ssh[1] + 1]]),
                            kf([108, 152], -93, f=[[158, AY], [152, AY]], h=[[ssh[0] + 1, ssh[1] - 65], [ssh[0] - 2, ssh[1] - 65]])],
                           kn=["u", "u"], sc=SEAT(78, 158, 52) + [["l", 96, 154, 92, 72, 9]], vb=[-6, -16, 252, 236])
pats["push_press"] = pat([kf([118, 116], -89, f=dl_f, ho="chest"), kf([114, 130], -86, f=dl_f, ho="chest"), kf([118, 116], -89, f=dl_f, h=[over, [over[0] - 3, over[1]]])],
                         vb=[-12, -30, 264, 242])
pats["thruster"] = pat([kf([101, 160], -66, f=sq_f, ho="chest"), kf([118, 116], -89, f=sq_f, ho="chest"), kf([118, 116], -89, f=sq_f, h=[over, [over[0] - 3, over[1]]])],
                       vb=[-12, -30, 264, 242])
pats["clean"] = pat([kf([78, 160], -36, f=dl_f, ho="side"), kf([116, 116], -88, f=dl_f, ho="side"), kf([110, 132], -82, f=dl_f, ho="chest")])
pats["snatch"] = pat([kf([78, 160], -36, f=dl_f, ho="side"), kf([116, 116], -88, f=dl_f, ho="side"), kf([108, 140], -80, f=dl_f, ho="over")], vb=[-12, -30, 264, 242])
pats["front_raise"] = pat([kf(**STAND, a=[[90, 88], [92, 90]]), kf(**STAND, a=[[-6, -8], [-2, -4]])], cab=[176, 196])
pats["upright_row"] = pat([kf(**STAND, ho="side"), kf(**STAND, h=[[130, 66], [126, 66]])], el=["u", "u"], cab=[150, 198])
pats["shrug"] = pat([kf(**STAND, ho="side"), kf(**STAND, ho="side", sy=9)], dur=2000, cab=[150, 198])
pats["face_pull"] = pat([kf([114, 116], -88, f=[[132, AY], [104, AY]], h=[[184, 54], [180, 56]]), kf([114, 116], -88, f=[[132, AY], [104, AY]], h=[[136, 44], [132, 46]])],
                        el=["u", "u"], cab=[212, 50])
rf_hip, rf_t = [84, 124], -22
rf_sh = sh_of(rf_hip, rf_t)
pats["rear_fly"] = pat([kf(rf_hip, rf_t, f=dl_f, ho="side"), kf(rf_hip, rf_t, f=dl_f, a=[[92, 90], [94, 92]], as_=[.16, .2])], cab=[150, 198])

# ---- front-view moves ----
FST = dict(hip=[120, 114], t=-90, f=[[129, AY], [129, AY]])
pats["lateral_raise"] = pat([kf(**FST, a=[[98, 93], [98, 93]]), kf(**FST, a=[[-6, -12], [-6, -12]])], v="f", cab=[214, 196])
pats["side_bend"] = pat([kf(**FST, ho="side"), kf([120, 118], -74, f=[[130, AY], [130, AY]], ho="side")], v="f")
pats["crossover"] = pat([kf(**FST, a=[[-24, -18], [-24, -18]]), kf(**FST, h=[[128, 112], [128, 112]])], v="f", cab=[216, 24])
pats["ext_rot"] = pat([kf(**FST, a=[[96, 172], [96, 172]]), kf(**FST, a=[[96, 6], [96, 6]])], v="f", cab=[214, 118])
fseat = [["r", 96, 74, 48, 82], ["r", 90, 148, 60, 10], ["r", 116, 158, 8, 49]]
pats["hip_abd"] = pat([kf([120, 144], -90, l=[[95, 90], [95, 90]], a=[[100, 84], [100, 84]], ts=.25),
                       kf([120, 144], -90, l=[[24, 72], [24, 72]], a=[[100, 84], [100, 84]], ts=.8)],
                      v="f", sc=fseat, prop="none")
pats["pec_deck"] = pat([kf([120, 150], -90, l=[[95, 90], [95, 90]], a=[[0, -88], [0, -88]], ts=.25),
                        kf([120, 150], -90, l=[[95, 90], [95, 90]], h=[[129, 60], [129, 60]], ts=.25, as_=[.62, .62])],
                       v="f", sc=fseat, prop="none")
pats["pull_up"] = pat([kf([120, 143], -90, l=[[93, 92], [93, 92]], h=[[156, 18], [156, 18]], ts=.6),
                       kf([120, 93], -90, l=[[93, 92], [93, 92]], h=[[156, 18], [156, 18]], ts=.6)],
                      v="f", nofl=1, el=["d", "d"], sc=[["l", 40, 16, 200, 16, 5], ["r", 38, 16, 5, 204], ["r", 197, 16, 5, 204]], prop="none")

# ---- lying on a bench ----
LIE = dict(hip=[128, 142], t=180, f=[[166, AY], [160, AY]])
bsh = sh_of(LIE["hip"], 180)
pats["bench"] = pat([kf(**LIE, h=[[bsh[0] + 2, bsh[1] - 65], [bsh[0], bsh[1] - 65]]), kf(**LIE, h=[[bsh[0] + 10, bsh[1] - 12], [bsh[0] + 8, bsh[1] - 12]])],
                    kn=["u", "u"], el=["d", "d"], sc=BENCH)
pats["fly"] = pat([kf(**LIE, h=[[bsh[0] + 2, bsh[1] - 65], [bsh[0], bsh[1] - 65]]), kf(**LIE, h=[[bsh[0] - 14, bsh[1] + 14], [bsh[0] - 16, bsh[1] + 14]], as_=[.42, .42])],
                  kn=["u", "u"], el=["d", "d"], sc=BENCH, cab=[56, 196])
pats["pullover"] = pat([kf(**LIE, a=[[-198, -194], [-200, -196]]), kf(**LIE, a=[[-80, -82], [-82, -84]])], kn=["u", "u"], sc=BENCH)
pats["skull"] = pat([kf(**LIE, a=[[-102, 132], [-104, 132]]), kf(**LIE, a=[[-102, 264], [-104, 262]])], kn=["u", "u"], sc=BENCH)
ihip, it = [124, 154], -146
ish = sh_of(ihip, it)
ipad = [P(P(ihip, 124, 10), it, -10), P(P(ish, 124, 10), it, 12)]
pats["incline_bench"] = pat([kf(ihip, it, f=[[166, AY], [160, AY]], h=[[ish[0] + 5, ish[1] - 65], [ish[0] + 3, ish[1] - 65]]),
                             kf(ihip, it, f=[[166, AY], [160, AY]], h=[[ish[0] + 13, ish[1] - 10], [ish[0] + 11, ish[1] - 10]])],
                            kn=["u", "u"], el=["d", "d"], sc=[["l", *ipad[0], *ipad[1], 10], ["l", 112, 168, 150, 168, 9], ["r", 116, 172, 8, 35]])
icp_hip, icp_t = [112, 156], -122
icp_sh = sh_of(icp_hip, icp_t)
icpad = [P(P(icp_hip, icp_t - 90, 10), icp_t, -8), P(P(icp_sh, icp_t - 90, 10), icp_t, 10)]
pats["incline_curl"] = pat([kf(icp_hip, icp_t, f=[[162, AY], [156, AY]], a=[[92, 90], [94, 92]]), kf(icp_hip, icp_t, f=[[162, AY], [156, AY]], a=[[96, -56], [96, -60]])],
                           kn=["u", "u"], sc=[["l", *icpad[0], *icpad[1], 10], ["l", 100, 170, 140, 170, 9], ["r", 112, 174, 8, 33]])
dhip, dt = [130, 134], 162
dsh = sh_of(dhip, dt)
dpad = [P(P(dhip, 72, 10), dt, -12), P(P(dsh, 72, 10), dt, 12)]
pats["decline_bench"] = pat([kf(dhip, dt, f=[[176, 150], [170, 150]], h=[[dsh[0] + 3, dsh[1] - 65], [dsh[0] + 1, dsh[1] - 65]]),
                             kf(dhip, dt, f=[[176, 150], [170, 150]], h=[[dsh[0] + 9, dsh[1] - 12], [dsh[0] + 7, dsh[1] - 12]])],
                            kn=["u", "u"], el=["d", "d"], sc=[["l", *dpad[0], *dpad[1], 10], ["c", 182, 160, 7], ["l", 120, 150, 120, 207, 6], ["l", 182, 160, 172, 207, 5]])
FLOOR_LIE = dict(hip=[128, 197], t=180, f=[[160, AY], [154, AY]])
fsh = sh_of(FLOOR_LIE["hip"], 180)
pats["floor_press"] = pat([kf(**FLOOR_LIE, h=[[fsh[0] + 2, fsh[1] - 65], [fsh[0], fsh[1] - 65]]), kf(**FLOOR_LIE, h=[[fsh[0] + 10, fsh[1] - 22], [fsh[0] + 8, fsh[1] - 22]])],
                        kn=["u", "u"], el=["f", "f"])

# ---- seated machines ----
seat_back = [["r", 70, 156, 84, 8], ["l", 82, 150, 74, 90, 9], ["r", 98, 164, 8, 43]]
pats["leg_ext"] = pat([kf([100, 150], -96, l=[[0, 90], [2, 90]], h=[[114, 160], [110, 160]]), kf([100, 150], -96, l=[[0, -4], [2, -2]], h=[[114, 160], [110, 160]])],
                      sc=seat_back + [["atc", "f0", 0, 0, 8]], prop="none")
pats["leg_curl_seated"] = pat([kf([100, 150], -96, l=[[0, 0], [2, 2]], h=[[114, 160], [110, 160]]), kf([100, 150], -96, l=[[0, 104], [2, 104]], h=[[114, 160], [110, 160]])],
                              sc=seat_back + [["atc", "f0", 0, 0, 8], ["r", 120, 134, 30, 7]], prop="none")
pats["leg_curl"] = pat([kf([124, 146], 180, l=[[0, 0], [1, 1]], h=[[54, 168], [52, 168]], fd=[90, 90]), kf([124, 146], 180, l=[[0, -104], [1, -100]], h=[[54, 168], [52, 168]], fd=[-14, -10])],
                       el=["d", "d"], sc=[["r", 36, 154, 166, 8], ["r", 50, 162, 7, 45], ["r", 186, 162, 7, 45], ["atc", "f0", 0, 0, 7]], prop="none", fc=-1)
lp_hip, lp_t = [96, 172], -128
lp_ext = P(lp_hip, -40, 86)
pats["leg_press"] = pat([kf(lp_hip, lp_t, f=[[130, 130], [126, 132]], fd=[-122, -122], h=[[106, 178], [102, 178]]),
                         kf(lp_hip, lp_t, f=[lp_ext, [lp_ext[0] - 4, lp_ext[1] + 2]], fd=[-122, -122], h=[[106, 178], [102, 178]])],
                        kn=["u", "u"], sc=[["l", 150, 150, 222, 90, 4], ["l", 90, 182, 52, 130, 10], ["l", 86, 184, 122, 184, 9], ["r", 84, 188, 10, 19], ["atl", "f0", 50, 62, 9]],
                        prop="none")
pats["chest_press"] = pat([kf([100, 152], -96, f=[[150, AY], [144, AY]], h=[[112, 98], [108, 98]]), kf([100, 152], -96, f=[[150, AY], [144, AY]], a=[[2, 2], [4, 4]])],
                          kn=["u", "u"], el=["b", "b"], sc=seat_back)
pats["press_fwd"] = pat([kf([116, 116], -88, f=[[134, AY], [104, AY]], h=[[132, 72], [128, 72]]), kf([116, 116], -88, f=[[134, AY], [104, AY]], a=[[0, 0], [2, 2]])],
                        el=["b", "b"], cab=[22, 80])
pd_hip, pd_t = [126, 160], -96
pd_sh = sh_of(pd_hip, pd_t)
pats["pulldown"] = pat([kf(pd_hip, pd_t, f=[[178, AY], [172, AY]], h=[[pd_sh[0] + 20, 28], [pd_sh[0] + 17, 28]]),
                        kf(pd_hip, -100, f=[[178, AY], [172, AY]], h=[[pd_sh[0] + 12, pd_sh[1] - 4], [pd_sh[0] + 9, pd_sh[1] - 4]])],
                       kn=["u", "u"], el=["b", "b"], cab=[pd_sh[0] + 18, 6], sc=[["r", 96, 164, 58, 7], ["r", 121, 171, 7, 36], ["r", 150, 144, 26, 7]])
pats["sa_pulldown"] = pat([kf([110, 118], -78, f=[[126, AY], [116, AY]], a=[[-42, -42], [-40, -40]]), kf([110, 118], -78, f=[[126, AY], [116, AY]], a=[[78, 80], [80, 82]])],
                          cab=[208, 16])
pats["pushdown"] = pat([kf([116, 116], -84, f=dl_f, a=[[100, -52], [98, -50]]), kf([116, 116], -84, f=dl_f, a=[[98, 86], [96, 86]])], cab=[150, 8])
pats["oh_ext"] = pat([kf(**STAND, a=[[-98, 104], [-96, 106]]), kf(**STAND, a=[[-98, 268], [-96, 270]])], vb=[-12, -30, 264, 242], cab=[60, 200])
pats["curl"] = pat([kf(**STAND, a=[[93, 89], [95, 90]]), kf(**STAND, a=[[96, -62], [98, -58]])], cab=[176, 198])
pc_hip, pc_t = [100, 152], -84
pc_sh = sh_of(pc_hip, pc_t)
pc_pad = [P(P(pc_sh, 52, 8), 142, 7), P(P(pc_sh, 52, UA + 6), 142, 7)]
pats["preacher"] = pat([kf(pc_hip, pc_t, f=[[150, AY], [144, AY]], a=[[52, 50], [54, 52]]), kf(pc_hip, pc_t, f=[[150, AY], [144, AY]], a=[[52, -76], [54, -74]])],
                       kn=["u", "u"], cab=[190, 196], sc=[["l", *pc_pad[0], *pc_pad[1], 9], ["r", 118, pc_pad[1][1], 7, 207 - pc_pad[1][1]], ["r", 76, 158, 46, 8], ["r", 92, 166, 8, 41]])
pats["wrist_curl"] = pat([kf(pc_hip, pc_t, f=[[150, AY], [144, AY]], a=[[74, 6], [76, 6]]), kf(pc_hip, pc_t, f=[[150, AY], [144, AY]], a=[[74, -22], [76, -22]])],
                         kn=["u", "u"], sc=[["r", 76, 158, 46, 8], ["r", 92, 166, 8, 41]], dur=1600)
kb_hip, kb_t = [88, 122], -20
pats["kickback"] = pat([kf(kb_hip, kb_t, f=[[128, AY], [110, AY]], a=[[168, 92], [166, 92]]), kf(kb_hip, kb_t, f=[[128, AY], [110, AY]], a=[[168, 172], [166, 170]])], cab=[214, 120])
rb_hip, rb_t = [86, 124], -24
rb_sh = sh_of(rb_hip, rb_t)
rb_to = P(P(rb_hip, rb_t, 26), rb_t + 90, 14)
pats["row_bent"] = pat([kf(rb_hip, rb_t, f=dl_f, ho="side"), kf(rb_hip, rb_t, f=dl_f, h=[rb_to, [rb_to[0] - 3, rb_to[1]]])], el=["u", "u"], cab=[176, 198])
pats["row_seated"] = pat([kf([86, 172], -72, f=[[166, 180], [160, 180]], h=[[162, 128], [158, 128]]), kf([86, 172], -98, f=[[166, 180], [160, 180]], h=[[106, 130], [102, 130]])],
                         kn=["u", "u"], el=["b", "b"], cab=[214, 176], sc=[["r", 60, 180, 58, 8], ["r", 50, 188, 160, 5], ["r", 172, 156, 7, 40]])
inv0 = plank([212, 198], 178, facing=-1); inv1 = plank([212, 198], 128, facing=-1)
ihand = [round(inv0[2][0], 1), round(inv0[2][1] - 66, 1)]
pats["inverted_row"] = pat([kf(inv0[0], inv0[1], f=[[212, 198], [212, 198]], fd=[-90, -90], h=[ihand, ihand]),
                            kf(inv1[0], inv1[1], f=[[212, 198], [212, 198]], fd=[-90, -90], h=[ihand, ihand])],
                           kn=["d", "d"], el=["f", "f"], sc=[["r", ihand[0] - 3, ihand[1], 5, 207 - ihand[1]], ["c", ihand[0], ihand[1], 4]], prop="none")

# ---- floor work ----
pu0 = plank([28, 196], 137); pu1 = plank([28, 196], 186)
hand = [round(pu0[2][0] + 1, 1), 203]
pats["pushup"] = pat([kf(pu0[0], pu0[1], f=[[28, 196], [28, 196]], fd=[85, 85], h=[hand, [hand[0] - 2, hand[1]]]),
                      kf(pu1[0], pu1[1], f=[[28, 196], [28, 196]], fd=[85, 85], h=[hand, [hand[0] - 2, hand[1]]])],
                     kn=["d", "d"], el=["u", "u"], prop="none")
pats["mountain_climber"] = pat([kf(pu0[0], pu0[1], f=[[100, 190], [28, 196]], fd=[70, 85], h=[hand, [hand[0] - 2, hand[1]]]),
                                kf(pu0[0], pu0[1], f=[[28, 196], [100, 190]], fd=[85, 70], h=[hand, [hand[0] - 2, hand[1]]])],
                               kn=["d", "d"], dur=1100, prop="none")
pl_ank = [30, 198]
_pl = plank(pl_ank, 166)
pl_sh = _pl[2]
def tri(a, b, la, lb, up=True):
    d = math.dist(a, b); x = (la * la - lb * lb + d * d) / (2 * d); y = math.sqrt(max(0, la * la - x * x))
    ux, uy = (b[0] - a[0]) / d, (b[1] - a[1]) / d
    p1 = [a[0] + ux * x - uy * y, a[1] + uy * x + ux * y]; p2 = [a[0] + ux * x + uy * y, a[1] + uy * x - ux * y]
    return [round(v, 1) for v in (min(p1, p2, key=lambda p: p[1]) if up else max(p1, p2, key=lambda p: p[1]))]
pl_hip = _pl[0]
pats["plank"] = pat([kf(pl_hip, ang(pl_hip, pl_sh), f=[pl_ank, pl_ank], fd=[85, 85], a=[[90, 0], [90, 0]]),
                     kf([pl_hip[0], pl_hip[1] + 2.5], ang([pl_hip[0], pl_hip[1] + 2.5], pl_sh), f=[pl_ank, pl_ank], fd=[85, 85], a=[[90, 0], [90, 0]])],
                    dur=2800, prop="none")
bp_sh = [round(pu0[2][0], 1), pu0[2][1]]
pats["burpee"] = pat([kf([118, 116], -88, f=sq_f, ho="side"), kf([100, 156], -40, f=sq_f, h=[[150, 201], [146, 201]]),
                      kf(pu0[0], pu0[1], f=[[28, 196], [28, 196]], fd=[85, 85], h=[hand, [hand[0] - 2, hand[1]]])],
                     kn=["f", "f"], prop="none", dur=2400)
pats["dip"] = pat([kf(hip_for([120, 58], -86), -86, f=[[98, 186], [94, 188]], h=[[122, 124], [118, 124]]),
                   kf(hip_for([112, 92], -72), -72, f=[[76, 196], [72, 197]], h=[[122, 124], [118, 124]])],
                  kn=["f", "f"], el=["b", "b"], sc=[["l", 70, 128, 190, 128, 5], ["r", 78, 128, 5, 79], ["r", 178, 128, 5, 79]], prop="none")
pats["bench_dip"] = pat([kf(hip_for([86, 74], -88), -88, f=[[150, AY], [146, AY]], h=[[84, 139], [80, 139]]),
                         kf(hip_for([94, 106], -84), -84, f=[[150, AY], [146, AY]], h=[[84, 139], [80, 139]])],
                        kn=["u", "u"], el=["b", "b"], sc=[["r", 24, 140, 62, 8], ["r", 30, 148, 7, 59], ["r", 74, 148, 7, 59]], prop="none")
CR = dict(hip=[118, 197], f=[[152, AY], [146, AY]])
pats["crunch"] = pat([kf(t=180, **CR, ho="head"), kf(t=206, **CR, ho="head")], kn=["u", "u"], el=["u", "u"], dur=2000)
pats["situp"] = pat([kf(t=180, **CR, ho="cross"), kf(t=250, **CR, ho="cross")], kn=["u", "u"], dur=2200)
LL = dict(hip=[110, 197], t=180, a=[[2, 0], [2, 0]])
pats["leg_raise"] = pat([kf(**LL, l=[[0, 0], [1, 1]]), kf(**LL, l=[[-84, -86], [-82, -84]])], dur=2400)
pats["flutter"] = pat([kf(**LL, l=[[-14, -14], [-34, -34]]), kf(**LL, l=[[-34, -34], [-14, -14]])], dur=900)
pats["hang_leg_raise"] = pat([kf([120, 144], -90, l=[[92, 91], [93, 92]], h=[[122, 16], [118, 16]]), kf([120, 144], -90, l=[[-6, 92], [-4, 92]], h=[[122, 16], [118, 16]])],
                             nofl=1, vb=[-10, 0, 260, 240], sc=[["l", 60, 14, 180, 14, 5]], prop="none")
pats["russian_twist"] = pat([kf([110, 190], -122, l=[[-32, 40], [-30, 42]], h=[[132, 150], [128, 150]]), kf([110, 190], -122, l=[[-32, 40], [-30, 42]], h=[[106, 160], [102, 160]], as_=[.75, .75])],
                            dur=1600)
aw_knee = [70, 200]
aw0 = P(aw_knee, 80 + 180, TH); aw1 = P(aw_knee, 150 + 180, TH)
pats["ab_wheel"] = pat([kf(aw0, -30, l=[[80, 180], [80, 180]], h=[[118, 190], [114, 190]], fd=[178, 178]), kf(aw1, -6, l=[[150, 180], [150, 180]], h=[[226, 192], [222, 192]], fd=[178, 178])],
                       vb=[0, 0, 250, 220], prop="wheel", dur=2600)
cc_hip = P([150, 200], -90, TH)
pats["cable_crunch"] = pat([kf(cc_hip, -95, l=[[90, 180], [90, 180]], ho="head", fd=[178, 178]), kf(cc_hip, -22, l=[[90, 180], [90, 180]], ho="head", fd=[178, 178])], el=["d", "d"], cab=[178, 8])
pats["chop"] = pat([kf([118, 116], -92, f=[[132, AY], [108, AY]], a=[[-48, -48], [-46, -46]]), kf([118, 116], -80, f=[[132, AY], [108, AY]], a=[[62, 62], [64, 64]])], cab=[206, 14])
gb_sh = [56, 196]
gb1 = [114, 170]
pats["glute_bridge"] = pat([kf([116, 197], 180, f=[[150, AY], [144, AY]], a=[[0, 0], [0, 0]]), kf(gb1, ang(gb1, gb_sh), f=[[150, AY], [144, AY]], a=[[0, 0], [0, 0]], n=22)],
                           kn=["u", "u"], dur=2200, prop="none")
ht_sh = [58, 150]
ht0 = [112, 186]
pats["hip_thrust"] = pat([kf(ht0, ang(ht0, ht_sh) + 360, f=[[152, AY], [146, AY]]), kf([120, 150], 180, f=[[152, AY], [146, AY]])],
                         hold="lap", kn=["u", "u"], sc=[["r", 22, 158, 52, 8], ["r", 28, 166, 6, 41], ["r", 62, 166, 6, 41]])
gk_hip, gk_sh = [140, 157], [78, 166]
gk_t = ang(gk_hip, gk_sh)
pats["glute_kickback"] = pat([kf(gk_hip, gk_t, l=[[90, 0], [90, 0]], a=[[90, 180], [90, 180]], fd=[4, 4]), kf(gk_hip, gk_t, l=[[-12, -88], [90, 0]], a=[[90, 180], [90, 180]], fd=[-30, 4])],
                             prop="none", cab=[214, 196], fc=-1)
pats["calf_raise"] = pat([kf([118, 107], -89, f=[[124, 194], [118, 194]], fd=[0, 0]), kf([118, 98], -89, f=[[126, 186], [120, 186]], fd=[40, 40])],
                         hold="auto", ha={"none": "hips"}, sc=[["r", 112, 197, 44, 10]], dur=1800)
pats["seated_calf"] = pat([kf([96, 150], -94, f=[[144, 194], [138, 194]], fd=[0, 0], h=[[132, 140], [128, 140]]),
                           kf([96, 150], -94, f=[[144, 186], [138, 186]], fd=[38, 38], h=[[132, 134], [128, 134]])],
                          kn=["u", "u"], sc=[["r", 70, 156, 50, 8], ["r", 86, 164, 8, 43], ["r", 138, 197, 30, 10], ["at", "k0", 0, -9, 32, 6]], dur=1800, prop="none")

# ---- cardio cycles ----
def gait(hip_y, near, far, an, af, t=-89, bob=0):
    return kf([120, hip_y + bob], t, l=[near, far], a=[an, af])
w0 = gait(115, [74, 84], [108, 116], [104, 96], [78, 70])
w1 = gait(112, [92, 91], [82, 138], [92, 90], [92, 90])
w2 = gait(115, [108, 116], [74, 84], [78, 70], [104, 96])
w3 = gait(112, [82, 138], [92, 91], [92, 90], [92, 90])
pats["walk"] = pat([w0, w1, w2, w3], loop=1, dur=1200)
r0 = gait(112, [58, 98], [124, 168], [62, -28], [122, 40], t=-80)
r1 = gait(108, [96, 118], [40, 120], [92, 0], [92, 0], t=-80)
r2 = gait(112, [124, 168], [58, 98], [122, 40], [62, -28], t=-80)
r3 = gait(108, [40, 120], [96, 118], [92, 0], [92, 0], t=-80)
pats["run"] = pat([r0, r1, r2, r3], loop=1, dur=760)
crank = [140, 182]
bike_k = []
for i in range(8):
    th = i * 45
    bike_k.append(kf([100, 140], -55, f=[P(crank, th, 17), P(crank, th + 180, 17)], fd=[4, 4], h=[[170, 104], [166, 104]]))
pats["bike"] = pat(bike_k, loop=1, dur=1000, kn=["f", "f"], el=["d", "d"], prop="none",
                   sc=[["l", 100, 146, 120, 200, 6], ["r", 70, 200, 110, 7], ["l", 160, 200, 170, 104, 6], ["r", 86, 138, 28, 6], ["c", 140, 182, 6]])
pats["rower"] = pat([kf([110, 186], -76, f=[[176, 180], [172, 180]], fd=[-60, -60], h=[[200, 152], [196, 152]]),
                     kf([96, 186], -88, f=[[176, 180], [172, 180]], fd=[-60, -60], h=[[160, 150], [156, 150]]),
                     kf([88, 186], -108, f=[[176, 180], [172, 180]], fd=[-60, -60], h=[[92, 152], [88, 152]])],
                    kn=["u", "u"], el=["b", "b"], prop="band", cab=[226, 152], dur=2400,
                    sc=[["r", 30, 196, 200, 5], ["at", "hip", 0, 8, 26, 6], ["c", 222, 174, 18], ["l", 168, 160, 172, 200, 6]])
pats["stair"] = pat([kf([120, 112], -86, f=[[134, 172], [124, AY]], fd=[0, 0], h=[[156, 112], [152, 112]]), kf([120, 112], -86, f=[[134, AY], [124, 172]], fd=[0, 0], h=[[156, 112], [152, 112]])],
                    dur=1100, prop="none", sc=[["l", 150, 110, 188, 110, 4], ["l", 188, 110, 196, 207, 5]])
pats["ropes"] = pat([kf([104, 140], -70, f=sq_f, a=[[30, 6], [54, 40]]), kf([104, 140], -70, f=sq_f, a=[[54, 40], [30, 6]])], prop="band", cab=[234, 204], dur=700)

# ---- name rules: first match wins (regex on the lower-case name) ----
R = []
def r(rx, p, **o): R.append([rx, p, o] if o else [rx, p])
# early, specific names that a broader rule below would otherwise take
r(r"^air bike", "flutter")
r(r"side bridge|side plank", "plank")
r(r"sit ?up|jackknife|janda|otis|v-up", "situp")
r(r"front squat|goblet|zercher|jefferson|sissy|plie|chair squat", "squat_up", hold="chest")
r(r"seated triceps press|overhead triceps", "oh_ext")
r(r"leg press|calf press on the leg press|lying squat", "leg_press")
r(r"calf press", "seated_calf")
r(r"chest press \(machine|^chest press", "chest_press")
r(r"neck (exercise|resistance)|head harness|plate neck", "neck")
# cardio and conditioning
r(r"^walking$|walking, treadmill|trail running/walking", "walk")
r(r"treadmill|jogging|running|sprint|prowler|butt kick|skipping", "run")
r(r"bicycl|cycling|recumbent|\bbike\b|elliptical", "bike")
r(r"rowing|rower|ergometer", "rower")
r(r"stair|step mill", "stair")
r(r"jump rope|rope jumping", "jump_rope")
r(r"battling rope", "ropes")
r(r"burpee", "burpee")
r(r"mountain climber|spider crawl", "mountain_climber")
r(r"walking lunge", "lunge")
r(r"farmer|carry|yoke|conan|suitcase|sled drag|backward drag|bear crawl|monster walk|carioca|shuffle|skating|backward walk", "walk", hold="side")
r(r"sled push|forward drag", "run")
r(r"jump|\bhops?\b|hop-|bound|leap|depth|box skip|stride|knee tuck", "jump")
r(r"wall drill|3-part start|single leg push-off|moving claw|arm drill", "run")
# olympic and strongman
r(r"thruster", "thruster")
r(r"snatch(?! shrug| deadlift| pull)|overhead squat", "snatch")
r(r"clean and (jerk|press)|log lift|circus bell|keg load", "clean")
r(r"jerk|push press|rack delivery", "push_press")
r(r"clean pull|snatch pull|clean deadlift|snatch deadlift|car deadlift|rickshaw deadlift|axle deadlift", "deadlift")
r(r"clean(?! shrug)|atlas|sandbag load|tire flip", "clean")
r(r"swing|pass between|figure 8|scoop throw|backward throw", "kb_swing")
r(r"slam|overhead throw|catch and overhead", "slam")
# chest
r(r"^(?!.*(extension|skull|crusher|pullover|fly)).*decline.*(press|bench)", "decline_bench")
r(r"^(?!.*(curl|raise|row|pull|push ?up|extension)).*incline.*(bench|press)|hammer grip incline", "incline_bench")
r(r"floor press", "floor_press")
r(r"skull|lying (close-grip )?tri|tate press|triceps press to chin|triceps extension behind the head|decline.*extension|incline triceps extension|jm press|lying triceps", "skull")
r(r"bench press|guillotine|board press|pin press|close grip bench|close-grip press|chain press|neck press|reverse triceps bench", "bench")
r(r"pec deck|butterfly|chest squeeze", "pec_deck")
r(r"crossover|cross over|iron cross \(cable|incline flye \(cable|cable fly", "crossover")
r(r"reverse fly|rear delt|rear lateral|back fly|bent over low|pull apart|reverse flye", "rear_fly")
r(r"\bfly|flye|around the worlds|iron cross|crucifix", "fly")
r(r"pullover", "pullover")
r(r"chest press|svend|pallof|chest pass|chest push|return push|supine chest throw|heavy bag", "press_fwd")
r(r"push ?up|drop push", "pushup")
r(r"\bdip|body-up|body tricep", "bench_dip")
# back
r(r"pull ?ups?\b|\bchin|muscle up|rope climb|london bridges", "pull_up")
r(r"straight[- ]arm.*pull|rope straight", "sa_pulldown")
r(r"pulldown|pull down|high row|kneeling.*row", "pulldown")
r(r"inverted row|suspended row|bodyweight mid row", "inverted_row")
r(r"seated.*row|cable row|row \(machine\)|iso row|elevated row|sled row", "row_seated")
r(r"face pull|row to neck|rope rear", "face_pull")
r(r"upright row|high pull", "upright_row")
r(r"shrug", "shrug")
r(r"\brows?\b|\bt.?bar\b|incline bench pull", "row_bent")
r(r"hyperextension|back extension|glute ham|glute-ham", "back_ext")
r(r"good morning", "good_morning")
r(r"romanian|stiff|straight leg deadlift|single legged deadlift|pull through", "rdl")
r(r"deadlift|rack pull", "deadlift")
# shoulders
r(r"lateral|deltoid raise|power partials|pirate|scaption", "lateral_raise")
r(r"front raise|plate raise|front.*raise|car drivers|shoulder raise|straight raise|front two|single raise|^raise", "front_raise")
r(r"external rotation|internal rotation|cuban", "ext_rot")
r(r"seated.*(press|military)|shoulder press \(machine|military\) press|anti-gravity", "seated_press")
r(r"press|halo|bradford|jammer|turkish", "ohp")
# arms
r(r"preacher|spider curl", "preacher")
r(r"seated.*leg curl|seated band hamstring", "leg_curl_seated")
r(r"leg curl|hamstring curl|ball leg curl|hamstring slides|prone manual", "leg_curl")
r(r"incline.*curl|lying.*curl|prone incline", "incline_curl")
r(r"wrist|finger curl|pronation|supination|plate pinch|hand squeeze", "wrist_curl")
r(r"curl", "curl")
r(r"^(?!.*(glute|legged)).*kickback", "kickback")
r(r"bent-over.*triceps|bent over.*triceps", "kickback")
r(r"pushdown|push down|triceps extension \(machine\)|chain handle", "pushdown")
r(r"tricep|towel", "oh_ext")
# legs
r(r"leg press|calf press on the leg press|lying squat", "leg_press")
r(r"leg extension", "leg_ext")
r(r"seated.*calf|calf press \(machine", "seated_calf")
r(r"calf|balance board", "calf_raise")
r(r"abduct|adduct", "hip_abd")
r(r"hip thrust|kneeling squat", "hip_thrust")
r(r"bridge|butt lift|hip lift", "glute_bridge")
r(r"kickback|hip extension|downward facing|leg lift|hip flexion|reverse hyper", "glute_kickback")
r(r"step.?up", "step_up")
r(r"lunge|split squat|split jump|scissors jump", "lunge")
r(r"squat|hack", "squat")
# core
r(r"cable crunch|rope crunch|kneeling crunch|seated crunch \(cable|ab crunch \(machine", "cable_crunch")
r(r"hanging|knee/hip raise|gorilla", "hang_leg_raise")
r(r"leg raise|reverse crunch|leg pull-in|leg tucks|cocoons|butt-ups|bottoms up|hip raise|flat bench leg|tuck crunch", "leg_raise")
r(r"flutter|scissor|dead bug|elbow to knee|cross-body crunch", "flutter")
r(r"crunch|heel touch|heel taps", "crunch")
r(r"plank|isometric wipers", "plank")
r(r"rollout|ab roller|ab wheel|fallout", "ab_wheel")
r(r"twist|landmine 180", "russian_twist")
r(r"side bend|windmill|bent press", "side_bend")
r(r"chop|wood|standing lift|judo flip|spell caster", "chop")

MUSCLE = {"Chest": "bench", "Back": "row_bent", "Shoulders": "ohp", "Traps": "shrug", "Quads": "squat", "Hamstrings": "rdl",
          "Glutes": "hip_thrust", "Calves": "calf_raise", "Adductors": "hip_abd", "Abs": "crunch", "Biceps": "curl",
          "Triceps": "pushdown", "Forearms": "wrist_curl", "Cardio": "run", "Neck": "neck", "Full body": "burpee", "Lats": "pulldown"}
out = {"patterns": pats, "rules": R, "muscle": MUSCLE,
       "auto": {"bar": "back", "smith": "back", "handle": "back", "band": "back", "db": "side", "kb": "chest", "ball": "chest", "none": "front", "cable": "side", "plate": "chest"}}
(ROOT / "shared/motion.json").write_text(json.dumps(out, separators=(",", ":")))
print(len(pats), "patterns,", len(R), "rules,", len(json.dumps(out)), "bytes")
