---

## 3. 页面 / Tab 切换转场（精确数值与公式）

### 3.1 转场类型枚举 `f88.l`（`f88/l.java`）

| 枚举 | ordinal | 自带缓动 `X` | 实际值 | 默认时长（`k02.j.C`） |
|---|---|---|---|---|
| `Fade` | 0 | `d4.bg.B` | `CubicBezier(0.4, 0.0, 0.2, 1.0)` | **300 ms**（`d43.dp(300,16)`；`k.G` 默认也是 300） |
| `EvenFade` | 1 | `d4.bg.F` | **Linear**（`bf(0)` 恒等函数） | 300 ms（`f86.c(17)` 走 `k.G` 默认 300） |
| `FadeOut` | 2 | `d4.bg.B` | `CubicBezier(0.4, 0.0, 0.2, 1.0)` | 300 ms |
| `Push` | 3 | `f88.k.H = bf(3)` | `bg.B(min(t + 0.10, 1))`（标准曲线、输入整体右移 10% 并截断） | 300 ms；**可 seek 时 200 ms**（`VoiceClient.MAX_REORDER_WAIT_MS = 200`，`com/anthropic/voiceclient/VoiceClient.java:59`） |
| `Slide` | 4 | `d4.bg.B` | `CubicBezier(0.4, 0.0, 0.2, 1.0)` | 300 ms |
| `SlideUp` | 5 | `d4.bg.B` | `CubicBezier(0.4, 0.0, 0.2, 1.0)` | 300 ms |

**场景宿主时钟**（`k02.j.C`，`k02/j.java:100-165`，REA 证据 `evidence/m_k02_j_C.bundle.json`）：

```text
if (transition is Push && CompositionLocal f88.k.B 返回非空)  duration = 200 ms
else                                                          duration = f88.k.G.invoke()   // 默认 300
animationSpec = tween(durationMillis = duration, delayMillis = 0, easing = transitionType.X)
```

> `CompositionLocal f88.k.B` 由 `d31/c2.java:160-167` 提供：值为 `themeState.B (k2.b0 color)` 当某个布尔谓词（`j37.bc.C`）为真，否则 `null` → 即该开关打开时 Push 过渡走 200 ms（与 4.1 的宽屏规格选择共用同一布尔）。

### 3.2 什么时候用哪种转场（`k02.k` 场景选择器，`k02/k.java:1120-1316`；`k02.j.C`）

- 场景没有变化 / from 与 to 是同一个 entry → 返回 `null`（不动画）。
- **默认兜底：`Push`** —— `new f88.f(f88.l.Push, new f58.cw(17), 2)`。
- **`Fade` 300 ms** —— `new f88.f(f88.l.Fade, new d43.dp(300,16), 2)`：用于 tab/根页之间的切换（在 `clVar4.C/D`（当前/上一个顶层 entry id）与 from/to entry 的比对分支里命中；`Fade` 路径在 `k02/k.java` 中出现 6 次，与 Push 分支成对）。场景选择器为 3 层槽位循环构建，非主槽位（`z12 = slot>0`）命中时返回 `EvenFade`。
- **`EvenFade`** —— `new f88.f(f88.l.EvenFade, new f86.c(17), 2)`：非主槽位 / 特定公共页面切换。
- **`fz.B` = `Fade` 150 ms** —— `new f88.f(f88.l.Fade, new d43.dp(150,16), 2)`（`k02/fz.java:7`）：当 entry 命中谓词 `dVar.invoke(bc(entryId))`，或 from/to 与 `g0` 页面配对时使用（`k02/k.java:1247-1249, 1268-1270`；该处 JADX 控制流有损坏，变量判空被误渲染，以 smali 为准）。
- **`Slide`** —— `new f88.f(f88.l.Slide, null, 6)`：当 `ccVar.invoke()`（传入谓词）为真（方向性滑入）。
- **登录/引导流程**（`d31.c7.java:46-48, 200`）：`SlideUp`、`Fade 300`，两个登录页同属一组时 `Fade 300`，否则 `Push`。
- 转场选择器入参：`(from: k74.b, to: k74.b, role: k79.b, seekable: Boolean) → b5?`（`b5` 是转场规格接口，`f88.f` 实现它）。`k78.r.C(entry, role, state, other, z, kv)` 为每个场景构造 `k78.b`（entry, role, **SeekableTransitionState** `d4.bx`（current/target 两个状态：`PreEnter/Visible/PostExit`）, spec）。

### 3.3 场景角色（`k79.b`）与分配（`k78.r.G`，`k78/r.java:329-365`）

| 角色 | ordinal | `B6`=进入? | `B7`=front? |
|---|---|---|---|
| `ENTER_FRONT` | 0 | true | true |
| `EXIT_FRONT` | 1 | false | true |
| `ENTER_BACK` | 2 | true | false |
| `EXIT_BACK` | 3 | false | false |

- **Push**（场景数增加或替换）：旧栈顶 = `EXIT_BACK`，新栈顶 = `ENTER_FRONT`。
- **Pop**（场景数减少且旧场景列表包含新栈顶）：被揭示页 = `ENTER_BACK`，被关闭页 = `EXIT_FRONT`。
- 首次进入 / 同 key：单场景 `ENTER_FRONT`，seek 状态 = `Visible`。
- `SeekableTransitionState` 初始/目标状态（`d3.bv`：`X=PreEnter`, `Z=Visible`, `DS=PostExit`）：
  - Push：旧 = `bx(Visible).M(PostExit)`；新 = `bx(PreEnter).M(Visible)`。
  - Pop：旧 = `bx(Visible).M(PostExit)`；新 = `bx(PostExit).M(Visible)`（revealed 页借助预测性返回从 PostExit 拉回 Visible）。
- 场景容器 `k78.r.F(bVar, z, onBack, …)` 负责把 `k78.j` 预测性状态机绑定到 `PredictiveBackHandler`（`k89.g`），并在 `z.B` 上触发。

### 3.4 Fade / EvenFade / FadeOut 公式（`f88.f.B` 非 Push 分支 `309-470` + `d93.tq` case 5）

```text
// 每个场景一个 progress（d4.j.X → Transition.animateFloat，d4.d8 转换器 M）
initial = (initialSeekState == Visible) ? 0f : dir     // dir = isRtl ? +1 : -1
target  = (targetSeekState  != Visible) ? dir : 0f
spec    = tween(duration = k.G或300, 0, type.X)        // Fade: 0.4,0,0.2,1；EvenFade: linear
alpha   = 1 - |progress|
clip    = (alpha != 1f)                                // 仅在半透明时裁剪图层
```

- 进入场景：`progress: dir → 0` → `alpha: 0 → 1`；退出场景：`0 → dir` → `alpha: 1 → 0`。
- **Fade/EvenFade**：`k.B(dt, …, 62)` → 只挂 `tq(dt, 5)` 图形层（alpha = 1 − |dt|）。
- **FadeOut**：只有进入角色挂 alpha 层；退出角色不透明，动画结束直接移除。
- **Slide / SlideUp**：`k.B(null, null, dt, null, …, 59)`（Slide，传第 3 个 dt）/ `k.B(null, null, null, dt, …, 55)`（SlideUp，传第 4 个 dt）→ 走 `f88.h` case 0 的**布局修饰符**做位移/裁剪（`d93.bf4` case 5，JADX 无法反编译，REA 用 smali 回查：`evidence/m_d93_bf4_invoke.bundle.json`）。
- **特例**（`f88/f.java:317-378`）：当 `(type == Fade || type == EvenFade) && 进入角色 && k.G 返回的时长 < 300` 时，进入场景额外用 `f40.f3` case 13 → `tween(0, 0, null)`（Snap）构造一个进度（即自定义短时长下进入侧瞬时到位）。

### 3.5 Push 公式（v2 重点，全部数值已核实）

分两层：**场景内容进度**（`f88.f.B` 的 Push 分支，`f88/f.java:55-300`）与**宿主时钟**（3.1）。

#### (1) 内容进度 `p`

```text
start  = ((initialSeekState == Visible) == isEntering) ? 0f : 1f
target = ((targetSeekState  == Visible) == isEntering) ? 0f : 1f
spec   = tween(durationMillis = 200, delayMillis = 0, easing = bf(2))    // f40.f3 case 14
easing(t) = min(t + 0.09, 1)        // f88.k.D = d4.bf(2)
progress = Transition.animateFloat(start, target, spec)
```

- 进入角色：`p: 1 → 0`（首帧直接跳到 0.91，`t = 0.91` 时到 0，随后 18 ms 保持）；
- 退出角色：`p: 0 → 1`（从 0.09 起步，`t = 0.91` 到 1）。

#### (2) 每角色绘制参数

| 角色 | 绘制 alpha（`f88.b` 的 `DT` 字段） | 外层 alpha（`tq` 层，`dt1`） | zIndex | 位移方向 `f55` |
|---|---|---|---|---|
| `ENTER_FRONT` | `1 - p`（0 → 1） | `1 - floor(p)`（p>0 时 0，p=0 时 1） | **0** | **+1** |
| `EXIT_FRONT` | `1 - p`（1 → 0） | 1（`w.X` 常量 0 → 1−0=1） | 0 | **+1** |
| `ENTER_BACK` | `floor(1 - p)`（→ 0 过渡中，终点 1） | `1 - floor(p)` | **-1** | **-1** |
| `EXIT_BACK` | `floor(p)`（过渡中 0，终点 1） | 1 | **-1** | **-1** |

> 读取进度时有一个“可 seek 判定” `f37.h7 case 20`：若 `f88.f.C`（“当前是否被预测性/可打断转场接管”）返回 true，则直接用 `isEntering ? 0 : 1`，否则用 `progress` 值。

#### (3) 位移（`d93.r2` case 1 + `f5.d9` case 3，`d93/r2.java:28-33`、`f5/d9.java:147-262`）

```text
easingNorm(p) = bezier(0.2, 0, 0, 1)(p * 2/3) / bezier(0.2, 0, 0, 1)(2/3)     // ≈ 0.9534855 为分母
factor(p, isEntering) = isEntering ? easingNorm(p) : 1 - easingNorm(p)
txDp = (isFront ? +1 : -1) * 30.0f * factor(p)          // f88.f: f55 = B7(role) ? +1 : -1
txPx = rint(density * txDp)                              // 先四舍五入到整像素
LTR 下直接使用；RTL 下 txPx = -txPx                       // d9: bcVar.getLayoutDirection() != LTR → 取反
```

- 位移幅度只有 **30 dp**（不是整屏！）。归一化后的 `bezier(0.2,0,0,1)` 在 `p=1` 处为 **1.049**（超出 1 约 **4.9%**），所以结束时有约 **1.47 dp** 的微过冲/回弹感。
- 各角色实际轨迹（LTR）：
  - `ENTER_FRONT`：`+30 dp → 0`（从右侧约 30dp 处滑入，`easingNorm` 前快后缓，前 20% 进度已完成约 52% 位移）
  - `EXIT_BACK`：`-30 dp → 0`（旧页从左侧 30dp 处回到 0，同时被遮住）
  - `ENTER_BACK`：`-30 dp → 0`（过渡中不可见，终点出现）
  - `EXIT_FRONT`：`+30 dp → 0`（被关闭页从右侧 30dp 处边淡出边回到 0）
- 归一化曲线采样（`easingNorm(p)`）：`p=0.1→0.164, 0.2→0.524, 0.3→0.722, 0.4→0.841, 0.5→0.921, 0.6→0.974, 0.7→1.010, 0.8→1.033, 0.9→1.045, 1.0→1.049`。

#### (4) 图层与缩放（`f5.d9` case 3，`d9.java:147-262`）

- 每个场景在构造时记录两个 GraphicsLayer：`cVarZ = k2.k.Z(bf)`、`cVarZ2 = k2.k.Z(bf)`（`cVar.L(1)` 设置 layer alpha 初始为 1）。
- `fRint == 0`（取整后无位移，出现在动画末端）时：
  ```text
  scale = 1.0 + 0.05 * p         // 1.05 → 1（进入角色末端）/ 1 → 1.05（退出角色末端），以中心为轴
  drawLayer(layer, scale) 后直接绘制内容
  ```
- `fRint != 0` 时：把内容录进 `cVarZ`（alpha=1）、`cVarZ`/`cVarZ2` 按 `alpha = 1 - roleAlpha` 与 `roleAlpha` 分两层，先整幅绘制两层，再以 `fRint` 为分界把画布分成两段（左/右矩形）平移后裁剪重绘 —— 效果是内容在 30dp 位移中保持平滑裁剪、不露底；最后按角色 alpha 叠加。
- 这一段的完整字节码见 `evidence/m_d93_bf4_invoke.bundle.json`（`d93.bf4.invoke` 为布局修饰符 `f88.h` case 5 的 measure 逻辑）与 `work/smali_out/smali*/d93/bf4.smali`。

#### (5) 复刻用 Kotlin 伪代码（Compose）

```kotlin
enum class Role { EnterFront, ExitFront, EnterBack, ExitBack }

data class PushParams(
    val front: Boolean, val entering: Boolean,
    val contentAlpha: (Float) -> Float,   // 见 (2) 表
    val outerAlpha: (Float) -> Float,
    val zIndex: Float,                    // front 0, back -1
    val dir: Float,                       // front +1, back -1
)

fun pushTransform(p: Float, role: Role, density: Density, isRtl: Boolean): GraphicsLayerScope.() -> Unit = {
    val eased = bezier02((p * 2f / 3f).coerceIn(0f, 1f)) / bezier02(2f / 3f)
    val entering = role == EnterFront || role == EnterBack
    val front = role == EnterFront || role == ExitFront
    var tx = (if (front) 1f else -1f) * 30.dp.toPx() * (if (entering) eased else 1f - eased)
    tx = tx.roundToInt().toFloat()
    if (isRtl) tx = -tx       // d9: getLayoutDirection() != LTR → 取反
    translationX = tx
    if (tx == 0f) {
        val s = 1f + 0.05f * p
        scaleX = s; scaleY = s
    }
}
// progress:
val p by animateFloatAsState(
    targetValue = if (entering) 0f else 1f,
    animationSpec = tween(200, easing = { min(it + 0.09f, 1f) }),
    initialValue = if (entering) 1f else 0f,
)
// 场景宿主时钟: tween(if (seekable) 200 else 300, easing = { bezier(0.4f,0f,0.2f,1f)(min(it + 0.10f, 1f)) })
```

> 注：以上 `rtl` 符号以 `d9` 的 `if (layoutDirection != Ltr) fRint = -fRint` 为准 —— 在 LTR 下 `f55=+1` 表示**向右**为正（`ENTER_FRONT` 从右侧 +30dp 滑入）。

### 3.6 Tab 切换效果（综合）

1. **内容**：`Fade`，300 ms，`cubic-bezier(0.4, 0, 0.2, 1)`，新旧页面在同一位置交叉淡入淡出（进入 `alpha 0→1`，退出 `alpha 1→0`，`alpha = 1 − |p|`），**无位移、无缩放**。
2. **底栏**：指示背景以 `Spring(1.0, 1500)` 滑到新 tab；`lit alpha` `Spring(1.0, 400)`；新 tab 图标 `tab ink` `Spring(1.0, 800)` + `flourish` `tween(460ms, Linear)`；旧 tab flourish `Snap → 0`。同时旧 tab 的 `SelectSection` 把旧 tab 压入 MRU 历史，返回键可逐个回退（第 1 节）。
3. **子页 Push**：如 3.5（30dp 位移 + 200ms + 9% 起步缓动 + 微过冲），宿主总时长 300ms。
4. **Pop（返回）**：`d31.c7`/`NavDisplay` 之外的普通返回走同一 `Push` 规格：被关闭页 `EXIT_FRONT`（alpha 1→0，tx +30dp→0），被揭示页 `ENTER_BACK`（过渡中隐藏、终点出现）。
5. **系统预测性返回**：不是 3.5 的 200ms 动画，而是由第 4 节的 `k80.j / d43.f3` 驱动（手势跟随后再落定）；当 `k02.j.C` 检测到可 seek 转场时，时长自动降为 200 ms。
