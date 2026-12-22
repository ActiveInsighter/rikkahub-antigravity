---

## 6. 复刻落地顺序与参数清单

### 6.1 最小可行复刻（按优先级）

| 顺序 | 内容 | 关键数值（全部来自前文） | 工作量 |
|---|---|---|---|
| 1 | **路由状态机**：Section + 每 section 栈 + MRU history + overlays + 兜底策略 | 见 1.2~1.6；核心是 `ck.B/R/W` 与 `SelectSection(smart reset)`、`Back` 判定树 | 1~2 天 |
| 2 | **底栏 Tab**：5 项配置、可见性规则、点击语义（重按=栈拷贝+ShowList+回第一页） | 2.1~2.4、2.9 | 1 天 |
| 3 | **Tab 选中动效**：指示背景/着色/图标 flourish | `Spring(1.0,1500)`、`Spring(1.0,400)`、`Spring(1.0,800)`、`tween(460ms, Linear)` / `Snap`、4dp 间距、24dp 图标、9dp 按压圆角 | 0.5 天 |
| 4 | **Tab 内容切换**：Fade | 300ms，`cubic-bezier(0.4,0,0.2,1)`，`alpha = 1 − |p|`，无位移 | 0.5 天 |
| 5 | **子页 Push/Pop**：30dp 位移 + 淡入淡出 | 200ms，`min(t+0.09,1)`，归一化 `bezier(0.2,0,0,1)`，±30dp，`ENTER_FRONT: 1−p`、`EXIT_FRONT: 1−p`、back 角色隐藏，`zIndex` 0/−1，宿主 300ms | 1 天 |
| 6 | **预测性返回（手机）** | 阈值 0.05、0.4、0.95；`Spring(1.0,1500)`；顶页 `alpha 1−B, scale 1−0.1B, tx +0.5wB`；底页 `alpha lerp(D,1,G), scale lerp(lerp(0.95,0.9,D),1,G), tx lerp(−0.15w,0,alpha)`；圆角 16dp×进度 + 设备圆角 fixed | 1 天 |
| 7 | **预测性返回（宽屏 ≥600dp 卡片式）** | `CubicBezier(0.1,0.1,0,1)` 重映射；`p/t` 双 Animatable；`28dp×progress`；底页 `−0.2w→0`、顶页 `base→+0.2w`、alpha `1−t`、scale `lerp(lerp(1,0.9,p),1,t)`；触 Y 视差；背景色规则 | 1~2 天 |
| 8 | 各 tab 内容页细节 | 第 5 节（入口类 + 已验证事实）；逐像素值需按 6.3 继续下钻 | — |

### 6.2 关键参数总表（可直接复制）

```kotlin
// ── 动效 token ──────────────────────────────────────────────
val EaseFade      = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)   // Fade / FadeOut / Slide / SlideUp
val EasePushHost  = Easing { EaseFade.transform(min(it + 0.10f, 1f)) }   // f88.k.H（场景宿主时钟用）
val EasePush200   = Easing { min(it + 0.09f, 1f) }             // 内容进度 200ms 用
val EaseWideRemap = CubicBezierEasing(0.1f, 0.1f, 0.0f, 1.0f)  // 宽屏预测返回进度重映射
val EaseNorm02    = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)  // 归一化：e(p)=bezier02(p*2/3)/bezier02(2/3)

val Spring1500 = spring<Float>(dampingRatio = 1.0f, stiffness = 1500f)  // Animatable 默认（visibilityThreshold=0.01）
val Spring800  = spring<Float>(dampingRatio = 1.0f, stiffness = 800f)   // tab ink / pill fill / tab bar ground
val Spring400  = spring<Float>(dampingRatio = 1.0f, stiffness = 400f)   // lit tab alpha
val Spring1400 = spring<Float>(dampingRatio = 0.9f, stiffness = 1400f)  // gk.D
val Spring700  = spring<Float>(dampingRatio = 0.9f, stiffness = 700f)   // gk.C
val Spring300  = spring<Float>(dampingRatio = 0.9f, stiffness = 300f)   // gk.F
val Spring1600 = spring<Float>(dampingRatio = 1.0f, stiffness = 1600f)  // gk.G
val Spring3800 = spring<Float>(dampingRatio = 1.0f, stiffness = 3800f)  // gk.H
val Spring420  = spring<Float>(dampingRatio = 0.9f, stiffness = 420f)   // bx.G
val Spring060_800 = spring<Float>(dampingRatio = 0.6f, stiffness = 800f) // gj.B

// ── 时长 ────────────────────────────────────────────────────
const val DUR_TAB_FADE   = 300   // Fade (默认；k.G 兜底也是 300)
const val DUR_FADE_SHORT = 150   // k02.fz.B 特例
const val DUR_PUSH_CONTENT = 200 // 内容进度（= MAX_REORDER_WAIT_MS）
const val DUR_PUSH_HOST    = 300 // 场景宿主时钟
const val DUR_PUSH_SEEKABLE = 200
const val DUR_FLOURISH   = 460

// ── 底部 Tab ────────────────────────────────────────────────
const val TAB_ICON = 24.dp
const val TAB_ITEM_SPACING = 4.dp
const val TAB_BAR_SIDE_PAD_WHEN_PREVIEW = 0.dp // 见 2.5：BF(start=0, top=…, end=0, bottom=…)
const val TAB_BAR_PAD_TOP_PLAIN = 3.dp
const val TAB_BAR_PAD_TOP_PREVIEW = 12.dp
const val TAB_BAR_PAD_BOTTOM_PLAIN = 3.dp
const val TAB_BAR_PAD_BOTTOM_EXTRA = 12.dp
const val TAB_BAR_ROW_BOTTOM = 9.dp
const val TAB_RIPPLE_CORNER = 9.dp
const val TAB_SCROLL_THRESHOLD = 66.dp

// ── 预测性返回：手机 ────────────────────────────────────────
const val BACK_THRESHOLD = 0.05f
const val BACK_BOTTOM_MIN = 0.4f
const val BACK_CORNER = 16.dp
const val TOP_TX_FRACTION = 0.5f
const val TOP_SCALE_DROP = 0.1f
const val BOTTOM_TX_FRACTION = -0.15f
const val BOTTOM_SCALE_MIN = 0.9f
const val BOTTOM_SCALE_START = 0.95f

// ── 预测性返回：宽屏 ────────────────────────────────────────
const val WIDE_BREAKPOINT = 600   // dp：圆角 28dp + 背景色切换
const val WIDE_CORNER = 28.dp
const val WIDE_TX_FRACTION = 0.2f
val TOP_SCALE_WIDE = lerp(lerp(1.0f, 0.9f, p), 1.0f, t)
// 触 Y 视差：lerp(((touchY - downY) / height) * min(p * 3, 1) * (height / 20f - 8.dp.toPx()), 0f, t)
```

### 6.3 还需要继续挖的内容（方法与入口）

1. **Chrome 层**：`d48.b77.C` 末尾的 `b63.B` 触发条件（`c7Var17` 布尔来自哪个 state）、`ww.B7(c7Var)` 的定义——决定底栏显示/隐藏/自动收起（悬浮滚动隐藏）的精确行为。
2. **Chats 列表**：`f03.bn.C`（2850 行）+ `com.anthropic.claude.chat.navigation.c.N/P/Q/R/S`——行高、标题字号、时间分组、搜索栏、多选工具条、`Recents` 分段的具体尺寸。
3. **Projects / Artifacts / Code / Cowork / HomeProject**：各自根页面组合函数（`i41.bt.B`、`d65.*`、`c65.*`、`c61.g`、`h26.k`）内的 padding/圆角/字号 token。
4. **回退到 smali 的方法**：`d48.rc.invoke`（已解出 bg4 推导，见 2.2(e)）、`d93.bf4.invoke`（Slide 布局）、`c59.c3.invokeSuspend`（宽屏 onProgress 包装）、`f03.bn.B` 等——对任何 JADX `Method not decompiled` 的方法，用 `analysis/rea.sh inspect-android-method <apk> <class> <method> --overload-index 0 --detail complete --evidence_output evidence/xxx.bundle.json`，REA 会自动 fallback 到带注释的 smali（本报告 `m_d48_rc_invoke`、`m_d93_bf4_invoke` 即此路径）。

---

## 7. REA 证据与可复现方法

### 7.1 工具链

```bash
# 环境（已固定在项目内，不依赖 /tmp）
ROOT=/home/dev/Documents/Project/claude-reverse
export PATH="$ROOT/tools/node/bin:$ROOT/tools/jdk/bin:$PATH"       # Node 26.15.1 + JDK 21
export JAVA_HOME="$ROOT/tools/jdk"
export REA_JADX_MCP_JAR="$ROOT/tools/jadx-mcp/jadx-headless-mcp.jar"
REA="node $ROOT/tools/rea/node_modules/rea-agents/scripts/rea.mjs"

# 方法级反编译（证据写入 bundle；JADX 失败自动回退 smali）
$REA inspect-android-method "$ROOT/apk/claude.apk" d48.bb8 B --overload-index 0 \
     --detail complete --evidence_output "$ROOT/evidence/m_d48_bb8_B.bundle.json"

# 类级清单（注意：--view 需要 JSON，单独使用时直接 --detail complete 即可）
$REA inspect-android-class "$ROOT/apk/claude.apk" d48.bb3 --detail complete \
     --evidence_output "$ROOT/evidence/cls_d48_bb3.bundle.json"

# 批量复现
$ROOT/analysis/collect_rea_evidence.sh     # 方法级（已完成）
$ROOT/analysis/collect_rea_classes.sh      # 类级
```

`analysis/rea.sh` 是同一命令的封装；`analysis/REPORT-v1-prior.md` 是上一轮报告。

### 7.2 本轮 REA 方法级证据（`evidence/m_*.bundle.json`）

| 文件 | REA evidence_id | 表示 | 对应结论 |
|---|---|---|---|
| `m_n30_b2_X.bundle.json` | `ev_93e2b9b66930b64aaee315939c7a8a8b96712a210d151aff49ba75835c0664c1` | java | `SelectSection` reducer 全流程（1.5） |
| `m_k02_j_C.bundle.json` | `ev_cba7bd5edcb3329951267c33472b11733a44a81491dd299a0876f3788ff52cc4` | java | 转场时长/缓动与可 seek 200ms 规则（3.1） |
| `m_k41_b5_F.bundle.json` | `ev_33d02360f023d5804a445b3e873b4e40f8e77e011fe87ab977633890660ca747` | java | Back 判定树（1.6） |
| `m_f88_f_B.bundle.json` | `ev_169c6f04bc3801ff6f8e6d9074ccf57e4b9298fa90df193992a0e9689ef4dc92` | java | 全部转场规格与 Push 进度/alpha（3.4/3.5） |
| `m_k78_r_G.bundle.json` | `ev_721beeabf97541dbccd68388a3248f5644fd5a73dc8bda65e0b4ee1990a2a1f7` | java | 场景角色分配（3.3） |
| `m_k80_j_F.bundle.json` | `ev_289ea712eb6fb51f9b545efb7e372c26f7e417ace298aa98ece4eb73aeec8927` | java | 手机预测返回 onProgress（4.2） |
| `m_k80_p_C.bundle.json` | `ev_522712467dd2cafa9a5b83e77513c070d985a998603bd475d11cddff83b9757f` | java | 宽屏预测返回 commit 流程（4.3） |
| `m_d48_j0_J.bundle.json` | `ev_ac8a31a28117b4511d4eda95cc8c9246c5601eec8303b002f9f920c2e3468bd2` | java | 选中 tab 图标动效数值（2.6） |
| `m_d48_b94_C.bundle.json` | `ev_c1143f6ab18b3b9a87d3f8fbdd8cd7d30976163a757c6d9c9b2601443617da37` | java | lit tab 动画状态（2.6） |
| `m_d48_bb8_B.bundle.json` | `ev_c2ddc72f4e734082a52480b634c21a479252730ef5114e7ab4d0edfa0bc5dbe1` | java | 底部浮动栏（2.5） |
| `m_d48_b63_B.bundle.json` | `ev_c8db779183eae75d3242e0b407411aaca113b890545d1280220e0448f539c522` | java | 紧凑 tab 栏（2.7） |
| `m_d48_rc_invoke.bundle.json` | `ev_f23eb46a6e82b3d603770cf23c10ef232c151af622b34e27390092f5c20b8eaa` | **smali**（JADX 失败） | 底栏模型 `bg4` 推导（2.2(e)） |
| `m_d93_bf4_invoke.bundle.json` | `ev_96783b080c8eff3bccecfa9cfd26b8cc961d434f00b2d5521fdb7f10248bc564` | **smali**（JADX 失败） | Slide 布局修饰符（3.4） |

### 7.3 本轮 REA 类级证据（`evidence/cls_*.bundle.json`）

| 文件 | REA evidence_id | 类 |
|---|---|---|
| `cls_d48_bb3.bundle.json` | `ev_6045d986945423d2577a181bd7c3b4917f36350071c530afd0749b1bbbbde541` | `d48.bb3`（tab 配置表） |
| `cls_d48_bb2.bundle.json` | `ev_1a30af63ec7f5c99eb4d3b9d7e662b1e1106e8644b519e03dce75571e93d9811` | `d48.bb2`（10 字段） |
| `cls_d48_b94.bundle.json` | `ev_7b05209d5e4db3ed001dab453e866156cb607b5989b88393ce23709cbec3bbb0` | `d48.b94`（lit tab 动画） |
| `cls_f88_l.bundle.json` | `ev_3aa647829bd784d5e0850d4e1f22621612e1ca1d1de498d0a559418d150ffda6` | `f88.l`（转场枚举） |
| `cls_f88_k.bundle.json` | `ev_297067645096e1792bab815448c95cbe0fc2648f65dd04d3d42d2e95f0790dd8` | `f88.k`（7 个常量） |
| `cls_f88_f.bundle.json` | `ev_85b67060434a4178750031b07bbd174c78dc0596cf57a729a763113ca2c4744e` | `f88.f`（转场规格实现） |
| `cls_k80_j.bundle.json` | `ev_1ceb237e2b750293369a6faedc2dd722804b05879026ae8c1cf8f592385633b4` | `k80.j`（手机预测返回） |
| `cls_k80_p.bundle.json` | `ev_5412e78e58267cb44479d09af6682499ae47a72a1fce4eb9e889b72100aa35c5` | `k80.p`（宽屏预测返回） |
| `cls_k41_ck.bundle.json` | `ev_2c2576a027fd76b55464df09cdeabfc0b2884df0e4d51a132f8ffd10d78d4f41` | `k41.ck`（RouterState） |
| `cls_k41_d8.bundle.json` | `ev_f65be345eb181a406d8dc8dd163eb6bf32ec8a8cba9fcd2f0ee85281c6770c38` | `k41.d8`（SelectSection 命令） |
| `cls_k89_f.bundle.json` | `ev_d59ce0b78c8c22cd026e5d4b9d8f594af3945ca78f3b3e8bc6b43d1843ccc39f` | `k89.f`（BackEvent 数据类） |

另有上一轮 `inspect-android-package` 证据与本次 `ClaudeAppDestination` 类清单（`inspect-android-class` 直接输出，未落盘）。

### 7.4 证据强度说明

- **直接由代码/字节码验证**：第 1 节全部（状态模型、命令名、section provider、`SelectSection`、`Back` 判定树、持久化字段名）；2.1 全部字段值、2.2 的变体/过滤/可用性、2.3 点击参数、2.5 底栏数值、2.6 全部动画 spec、2.7 紧凑栏数值、2.2(e) bg4 推导、3.1~3.5 全部转场数值与公式（除 Slide/SlideUp 的逐像素布局在 smali 中未逐行展开）、4.2/4.3 全部公式与数值。
- **结构性验证 + 仍需逐像素确认**：第 5 节各 tab 内容页（入口类、状态、文案已验证；行高/卡片圆角/字号等未逐一展开）。
- **合理推断（明确标注）**：
  - 底栏 tab item 是否同时绘制标题文字：代码同时构造了文本布局 `g97.f.K` 与图标 lambda `b88→j0.J/ww.S`，底栏主路径最终执行的是图标绘制；以真机截图为准。
  - `SelectSection` 的 `ShowList` 效果在消费端的具体行为（回到列表顶部）由 `ww.C0` 的 “Go to the first page” 语义互证，但消费点（`k02` 大型状态机）未逐行定位。
  - 宽屏预测返回中 `p` 在拖拽阶段保持 0、仅提交后 0→1 的时间线是严格按 `k80.p`/`e1.b`/`b56.f` 代码得出；如果真机观感不同，可能还有上层包装（`d43.f2` 等）额外驱动 `p`。
