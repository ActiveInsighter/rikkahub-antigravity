---

## 4. 预测性返回（非对称卡片式）

### 4.1 调用链与状态机

```text
系统 OnBackInvokedDispatcher
  → androidx.navigationevent (b58.*)  多回调优先级
  → Compose PredictiveBackHandler (k89.g 回调；k89.b 抽象类方法：F=onProgress, G=onStart, C=onCompleted, D=onCancelled)
  → k02.b  : 把路由 Back 接到预测返回；仅当“当前 entry + 无 overlay”时启用；否则退回普通 Back
  → k78.j  : 每个场景一份的状态机（extends k89.b）
  → k78.r.F(): 在场景列表变化时启动 k78.j
        onStart  : 准备可 seek 转场（k78.p：先暂停/准备，拿到首个 BackEvent 后进入 k78.n）
        onProgress: 每次事件更新当前事件，通过 k80.t.F(event) 驱动动画；同时把两个场景以
                    (ENTER_BACK, EXIT_FRONT) 角色 + k80.t.B()/D() 修饰符交给场景宿主 (k78.j.F → k78.j.K → k78.r 的 K 回调)
        onCompleted: 提交 pop：K(栈弹一个 entry) 并结束动画
        onCancelled: 取消/回退：K(恢复原场景) 并结束后台任务
```

- `k78/j.java` 的状态对象：`m` = Idle，`p(首个事件, Job)` = 已开始准备，`n(Flow<BackEvent>, 当前事件, Job)` = 进行中，`k(最后事件, Job)` = 已结束/取消待收尾，`l` = 提交中。`onProgress` 时若当前是 `p` 会创建 `k80.t` 规格实例（`this.J.D.invoke(fVar3)`），并把两个场景（旧栈顶 `EXIT_FRONT` + 被揭示页 `ENTER_BACK`）的修饰符换成 `tVar.B()`（=revealed/bottom）和 `tVar.D()`（=dismissed/top）。
- 规格工厂：`d38.bg` case 12/13（`d38/bg.java:258-262`）：

  ```java
  // case 12: 每个 BackEvent 事件 → k80.t
  ((Boolean) predicate.invoke()).booleanValue()
      ? (k80.t) specFactory.invoke(event)             // 宽屏/平板规格（DS）
      : n30.j3.J(event);                              // 手机规格
  // case 13: 宽屏规格工厂
  new d43.f3(event, themeState, widthDp >= 600.0f);
  ```

  `widthDp >= 600` 是传入 `d43.f3` 的第三个参数（影响圆角与背景色，见 4.3）；是否走宽屏规格由布尔谓词决定（`d31/c2.java:145-156` 提供 `f88.v.B` 工厂：谓词、`f4.C(bf)` 形状回调都来自 `j37.bc.C`；同一布尔也决定 `f88.k.B` 是否非空，从而让 `k02.j.C` 把 Push 时长降为 200 ms。该布尔的业务含义——很可能是平板/宽屏布局开关——未在残余代码中唯一确定）。

### 4.2 手机规格：`k80.j` + `k80.g`（`k80/j.java`、`k80/g.java`）

进入时用**首个 BackEvent** `fVar` 初始化（`progress = fVar.B`，`edge = fVar.C`，`touchX = fVar.D`，`touchY = fVar.F`）：

| 状态量 | 字段 | 初始值 | 进度目标（onProgress） | 取消（onCancelled） | 提交（onCompleted / 已不再监听） |
|---|---|---|---|---|---|
| 顶页进度 `B` | `d4.h B` | `p < 0.05 ? p : 1.0f` | `p < 0.05 ? p : 1.0f` | `0f` | `1f` |
| 底页进度 `D` | `d4.h D` | `p < 0.05 ? 0f : lerp(0.4f, 1.0f, (p − 0.05f) / 0.95f)` | 同公式 | `0f` | — |
| 落定进度 `G` | `d4.h G` | `0f` | — | — | `1f` |
| 手势边 `J` | `State<k89.d>` | `event.swipeEdge` | 更新为当前 `event.C` | — | — |

- **所有 Animatable 的动画规格 = 默认 `Spring(dampingRatio = 1.0, stiffness = 1500)`，`visibilityThreshold = 0.01f`**（构造 `d4.j.B(初值, 0.01f)` → `d4/h.java:31` `new ck(3, threshold)` → `d4/ck.java:37` `(1.0f, 1500f, threshold)`）。`onProgress` 时同时 `launch` 两个 `animateTo`（`k80/c.java`）；取消时同时 `animateTo(0)`；提交时 `B→1` 且 `G→1`（`k80/d.java`）。
- `k80.g` 的两套图形层（`k2.k.T(mod, scaleX, scaleY, alpha, tx, ty, shape)`）：

| 场景 | 绑定 | alpha | scale | translationX | translationY | shape |
|---|---|---|---|---|---|---|
| **底页 / 被揭示页**（case 0，`tVar.B()`，角色 `ENTER_BACK`） | `k80.j.B()` | `lerp(D, 1, G)` | `lerp(lerp(0.95, 0.9, D), 1, G)` | `lerp(−width × 0.15, 0, alpha)` | 0 | 圆角进度 `lerp(D, 0, G)` |
| **顶页 / 被关闭页**（case 1，`tVar.D()`，角色 `EXIT_FRONT`） | `k80.j.D()` | `1 − B` | `1 − 0.1 × B` | `B × width × 0.5` | 0 | 圆角进度 `B` |

其中 `width = 实测场景宽度（px，`k1.h` 尺寸状态>>32）`，`alpha/scale` 的 `lerp` 都是线性插值。

- **圆角**（`n30.j4.N(s, progress, edge)`，`n30/j4.java:1850-1876`）：
  - `k80.s` 四个角默认 `k80.r(radius = 16.0f dp, isFixed = false)`（`k80/r.java:32`）。
  - 非 fixed 的角：`radius = 16 dp × progress`；fixed 的角保持原值。
  - 设备物理圆角适配（`n30.j5.V`，`n30/j5.java:483-569`）：读取 `WindowManager.maximumWindowMetrics` 的 `windowInsets.getRoundedCorner(0..3)` 半径（px→dp）与窗口矩形；若某角同时满足窗口贴住屏幕对应角（`f<=0 && f55<=0` → topStart 等）则替换成设备圆角半径并 `isFixed = true`；RTL 时四个角交换顺序。
- **滑块手感总结**：进度 < 5% 时顶页几乎不动（`B = p`，底页保持 0）；一旦 ≥ 5%，顶页 `B` 目标直接变 1（由 Spring(1.0,1500) 在约 0.2~0.3 s 内把顶页带出：alpha→0、scale→0.9、tx→+50% width、圆角→16dp），底页 `D` 在剩余 95% 手势里从 0.4 线性升到 1.0（alpha 0.4→1、scale 0.95→0.9、tx −15% width→0、圆角 16dp×(0.4→1)），松手提交时 `G→1` 把底页 alpha→1、scale→1、tx→0、圆角→0。
- **提交/取消的回调**（`k78.j`）：`onCompleted`（`C()`）在 `n` 状态用 `b6.Q(job)` 取消事件收集并 `K(旧场景列表去掉栈顶)`；`onCancelled`（`D()`）恢复到 `G` 的旧场景。`k78.j.C()` 对 `p`/`k` 状态直接清理并恢复。

### 4.3 宽屏 / 平板规格：`d43.f3` 包装 + `k80.p`（`d43/f3.java`、`k80/p.java`）

#### 入口包装 `d43.f3(k89.f event, j37.v themeState, boolean wide600)`

1. **进度重映射**（`f4.B`，`d43/f4.java:12-18`）：

   ```text
   easedProgress = min(1.0, CubicBezier(0.1, 0.1, 0.0, 1.0)(event.progress))
   ```

   用重映射后的事件 `event' = event.copy(progress = easedProgress)` 构造 `k80.p`。
2. **形状回调**：`wide600 ? f4.C : null`，`f4.C = b69.bf(25)` → `RoundedCornerShape(28.dp × progress)`（四角相同，`b69/bf.java:123-124`）。`wide600 == false` 时回退到默认 `k80.s`（16dp 设备圆角布局角，按进度缩放）。
3. **背景色 `F`**（`d43/f3.java:24-36`）：
   - 深色主题：`wide600 ? theme.DT() : blend(theme.DT(), alpha 0.73)`
   - 浅色主题：`wide600 ? blend(surface.D7, alpha 0.50) : 透明(0L)`
   - 背景绘制 `f0` case 1：`drawRoundRect(color = F, cornerRadius = G.value)` 全屏覆盖在底页之下；`G = Animatable(1.0f, 0.01f)`。
4. **其它状态**：`J = Animatable(event'.progress, 0.01f)`；`K = mutableStateOf(event)`；`L = mutableStateOf(Offset.Zero)`（实测尺寸）；`M = d4(f0 case 0)`（onSizeChanged 记录尺寸）；`B()` = 背景 + 底页修饰符；`D()` = 顶页修饰符（外加 `shadow(color = theme.D7, RectangleShape)`）。

#### 核心 `k80.p`

| 状态量 | 字段 | 初始值 | onProgress `F(event)` | 取消 `G()` | 提交 `C()` |
|---|---|---|---|---|---|
| 完成进度 `p` | `F`（`Animatable`） | `0f` | **不变**（保持 0） | 保持 0 | `animateTo(1f)`（`b56.f` case 23，默认 Spring 1.0/1500） |
| 落定进度 `t` | `H`（`Animatable`） | `event'.progress` | `animateTo(event'.progress)` | `animateTo(0f)` | `animateTo(current + (1 − current) × min(target, 1))`（`e1.b` case 1，与 p 并发） |
| 边 `K` | `State<k89.d>` | `event.swipeEdge` | 更新 | — | — |
| 触点 Y `L` | `h8.ch`（mutableFloatState） | `event.touchY` | `set(event.touchY)` | — | — |
| 派生 `M()` / `L()` | 读 `F` / `H` | — | — | — | — |

> 所有 `animateTo` 都是默认 `Spring(dampingRatio = 1.0, stiffness = 1500, visibilityThreshold = 0.01f)`。

**修饰符公式**（`k80.p.H` 底页、`k80.p.J` 顶页；`width = 实测宽度 px`）：

```text
共同:  S = lerp(lerp(1.0, 0.9, M()), 1.0, L())            // = lerp(lerp(1.0,0.9,p), 1.0, t)
       TY = K(density, height) = lerp( ((touchY - downY) / height) * min(p * 3, 1) * (height/20 - 8dp), 0, t )

底页 / 被揭示页（H，角色 ENTER_BACK，tVar.B()）:
  alpha        = 1.0
  scale        = S
  translationX = lerp(-0.20 * width, 0, L())
  translationY = TY
  shape        = shapeProvider( lerp(p, 0, t), edge )

顶页 / 被关闭页（J，角色 EXIT_FRONT，tVar.D()）:
  alpha        = 1 - L()
  scale        = S
  translationX = lerp(base, +0.20 * width, L())
      base = 0；若 edge == LEFT(1) 且 width != 0:
             base = (width - lerp(1.0, 0.9, p) * width) / 2 - p * 8dp
             （即左侧滑入时顶页向右让出缩小的边距并额外 −8dp×p）
  translationY = TY
  shape        = shapeProvider( p, edge )
```

- `height` 来自实测尺寸；`downY = event.F`（首个事件的 touchY，`k80.p.B` 里保存为 `k89.f.F`）；`touchY = L.D()`。
- 宽屏 = 卡片式：底页从左侧 `−20% width` 露出；提交时顶页 `alpha→0`、`scale→1`（从 0.9 回弹）、`tx→+20% width`，底页 `tx→0`、`scale→1`、圆角 `28dp×(p→0)` 收平；背景（`f43.f3` 的 `F` 色块 + `d6.t.K` 阴影）在两页之下。
- 注意时间线：**拖拽阶段 `p` 恒为 0**，`t` 跟随手势进度（经 `cubic-bezier(0.1,0.1,0,1)` 重映射 + Spring 1.0/1500 追随）；只有**提交**后 `p: 0→1`、`t` 落定到 1。因此拖拽中顶页 alpha = 1 − t、tx = 0.2w·t（左缘手势再加 base），底页 tx = −0.2w·(1−t)，缩放要到提交后才出现 0.9→1 的回弹。

### 4.4 关键数值汇总（预测性返回）

| 项 | 手机（`k80.j`） | 宽屏/平板（`d43.f3` + `k80.p`） |
|---|---|---|
| 进度阈值 | **0.05**（前 5% 顶页跟随，之后顶页目标直接 1） | 无阈值；整体先过 `CubicBezier(0.1, 0.1, 0.0, 1.0)` 并 clamp 到 1 |
| 弹簧 | Spring(damping **1.0**, stiffness **1500**, threshold **0.01**) | 同左（`p`/`t` 都同款） |
| 顶页 alpha | `1 − B` | `1 − t` |
| 顶页 scale | `1 − 0.1·B`（1→0.9） | `lerp(lerp(1,0.9,p), 1, t)`（拖拽 1；提交 0.9→1） |
| 顶页 tx | `+0.5·width·B`（向右半屏） | `lerp(base, +0.20·width, t)`；`base=(w−0.9w)/2 − 8dp·p`（仅 LEFT 边） |
| 底页 alpha | `lerp(D, 1, G)`（0.4→1→1） | `1.0` |
| 底页 scale | `lerp(lerp(0.95, 0.9, D), 1, G)` | `lerp(lerp(1, 0.9, p), 1, t)` |
| 底页 tx | `lerp(−0.15·width, 0, alpha)` | `lerp(−0.20·width, 0, t)` |
| 底页圆角进度 | `lerp(D, 0, G)` → 16dp×(0.4→1→0) | `lerp(p, 0, t)` → 28dp×(0→0) |
| 顶页圆角 | 16dp×B | 28dp×p |
| 纵向视差 | 无 | `lerp((ΔtouchY/h)·min(3p,1)·(h/20−8dp), 0, t)` |
| 背景色 | 无（场景自身） | 深色：`DT()`（宽）/ `DT()` 73%（非宽）；浅色：`D7` 50%（宽）/ 透明（非宽）；圆角 `G`（1→0） |
| 手势边枚举 | `k89.d`: UNKNOWN(0) / LEFT(1) / RIGHT(2) | 同左（仅 LEFT 影响 `base`） |
| 固有圆角 | 16dp，可被设备物理圆角覆盖（fixed，不随进度缩放） | 28dp（`wide600`）；否则回到 16dp 布局角 |

### 4.5 复刻提示（Compose）

```kotlin
// 手机规格（近似 1:1）
val top = remember { Animatable(0f, 0.01f) }       // Spring 1.0/1500 是 Animatable 默认
val bottom = remember { Animatable(0f, 0.01f) }
val settle = remember { Animatable(0f, 0.01f) }
PredictiveBackHandler(enabled = canBack) { events ->
    try {
        events.collect { e ->
            val p = e.progress
            launch { top.animateTo(if (p < 0.05f) p else 1f) }
            launch { bottom.animateTo(if (p < 0.05f) 0f else lerp(0.4f, 1f, (p - 0.05f) / 0.95f)) }
        }
        launch { top.animateTo(1f) }; launch { settle.animateTo(1f) }
    } catch (c: CancellationException) {
        launch { top.animateTo(0f) }; launch { bottom.animateTo(0f) }
    }
}
// 底页: alpha = lerp(bottom, 1f, settle); scale = lerp(lerp(0.95f,0.9f,bottom),1f,settle)
//       tx = lerp(-0.15f*w, 0f, alpha); corner = 16.dp * lerp(bottom, 0f, settle)
// 顶页: alpha = 1 - top; scale = 1 - 0.1f*top; tx = top*0.5f*w; corner = 16.dp * top
// 全部读取放在 graphicsLayer { } 内（延迟读取，只重绘不重组）
```

> 宽屏规格请直接用第 4.3 节的公式；注意 `p` 只在提交时从 0 弹到 1（`Spring(1.0,1500)`）。
