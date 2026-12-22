---

## 2. 首页底部 Tab 系统（完整细节与数值）

### 2.1 Tab 配置表（`d48.bb3` + `d48.bb2`）

`d48/bb3.java:17` 定义了底栏 tab 的唯一数据源 `static final List B = o84.x.Q(...)`：

| 顺序 | 字段 `B`（tab key） | 字段 `C`（sectionId） | 标题 res | 标题文案 | 图标 `F`（CdsIcon） | 埋点码 `G` | 分类 `H`（h38.c） | `J` | badge `K` | `L` | 图标动效样式 `M` |
|---|---|---|---|---|---|---|---|---|---|---|---|
| 1 | `homeProject` | `homeProject` | `0x7f141d5e` | **Home** | `home`（`g74.d.F.FX`） | 27 | `null` | `true` | `null` | `true` | **1** |
| 2 | `chat` | `chats` | `0x7f141d5a` | **Chat** | `chatSimple`（`C5`） | 3 | `CHATS` | `true` | `null` | `false` | **2** |
| 3 | `projects` | `projects` | `0x7f141d60` | **Projects** | `projects`（`J1`） | 5 | `PROJECTS` | `false` | `null` | `true` | **3** |
| 4 | `code` | `code` | `0x7f141d5c` | **Code** | `code`（`CQ`） | 8 | `CODE` | `false` | `null` | `true` | **4** |
| 5 | `artifacts` | `artifacts` | `0x7f141d59` | **Artifacts** | `artifacts`（`B3`） | 7 | `ARTIFACTS` | `false` | `null` | `true` | **5** |

- `bb2` 构造器默认值（`d48/bb2.java:21-31`）：8 参合成构造 `(key, section, titleRes, icon, G, category, M, mask)` 中 `J = (mask & 64) == 0`、`K = null`、`L = true`；`mask=384`（Home）→ J=true、M=1；`mask=448`（Projects/Code/Artifacts）→ J=false、M=3/4/5。`chat` 用 10 参构造显式给出 `J=true, K=null, L=false, M=2`。
- **`M` 就是图标“动效样式”编号 1..5**，在 `d48.j0.BF()`（`d48/j0.java:301-400`）里选择对应的多图层动画图标 `d48.ns`（详见 2.6(b)）。
- **`L`** 只用于 `d48.bg4` 构造器：统计“当前哪些 nav bar 项被展示”的埋点枚举（`h23.bk`：CHATS / AGENT_CHAT / PROJECTS / ARTIFACTS / CODE / ROUTINES / COWORK_REMOTE / ON_DEMAND_ONE）。`chat`（L=false）不参与该统计。
- **`J`** 的语义未在残余代码中直接体现（可能是“是否可成为默认 tab / 是否显示标题”一类开关），复刻可忽略。
- **`C` 与 `B` 不同**：只有 `chat` 的 `B="chat"` 而 `C="chats"`。**`SelectSection` 与「是否当前 tab」判断用 `C`**（`d31/c0.java:462` 比较 `bb2.C` 与 `state.C`）；**底栏渲染的选中高亮、Compose key、动画 key 用 `B`**（`d48/bb8.java:175` `p02.p.H(bb2Var.B, str)`；`d48/b63.java:66`；`bg4.C` 保存的是 `tab.B`，见 2.2(e)）。

**标题/图标资源对应**（`work/apktool_out/res/values/strings.xml:7117-7124`）：`0x7f141d59=Artifacts`、`…d5a=Chat`、`…d5b=Claude`、`…d5c=Code`、`…d5d=Go to the first page`、`…d5e=Home`、`…d5f=New activity`、`…d60=Projects`。

**图标本体**：这些 CdsIcon 不是 vector drawable，而是打包在 **`assets/cds_icon_symbols.ttf`** 的图标字体字形（`g74.m` 用 `Typeface[]` + `Paint` 画字形，支持 16/20/24/28/32（`g74.k`：`DS=16, DT=20, DV=24, DW=28, DX=32`），默认 24dp；`g74.d` 里存的就是字符码）：

| 图标名 | 代码字段 | 字形码（char） |
|---|---|---|
| `home` | `g74.d.F.FX` | **57482** |
| `chatSimple` | `g74.d.F.C5` | **57399** |
| `projects` | `g74.d.F.J1` | **57545** |
| `code` | `g74.d.F.CQ` | **57416** |
| `artifacts` | `g74.d.F.B3` | **57367** |

选中态的 `d48.ns` 动画图标同样基于该字体的字形轮廓（`g74.q(c)` 把字符码转成 `Path`，再按 `M=1..5` 做多层变换）。badge `ClaudeSparkIcon` 则是内联 SVG path（viewBox 28×28，`j68/k.java` case 23）。

### 2.2 动态 tab 列表与可见性

**(a) “Claude” 变体**（`d48/b69.java:23-36`，即 `bb3.C` 懒加载列表）：

```java
for (bb2 t : bb3.B) {
    if (t.C.equals("chats")) {
        t = new bb2("chat", "chats", R.string.…d5b /* "Claude" */,
                    g74.d.F.FX /* home 图标 */, 3, h38.c.CHATS, true,
                    j79.b.B() /* badge: ClaudeSparkIcon 星芒，28×28 viewBox */, false, 2);
    }
    out.add(t);
}
```

即当该变体启用时，第 2 个 tab 从 “Chat / chatSimple / 无 badge” 变成 **“Claude / home 图标 / 右上角 Claude 星芒 badge”**（`d48.bh1.C` 的 dot 实际恒为 false，见 2.6；badge 是 `K` 字段的图标，在 `ww.S` 里用 `d6.t.G(bb2Var.K, str, 24dp with 2dp padding…)` 画在 `24dp` 容器内，`ww.java:10103`）。

**(b) 过滤规则**（`d48/bb3.java:23-37`）：

```java
List B(List list, p01.d sectionOpen, p01.d tabVisible) {
    out = list.filter(t -> sectionOpen(t.C) && tabVisible(t));
    return out.size() <= 1 ? emptyList() : out;   // ★ 只剩 1 个 tab 时隐藏整个底栏
}
```

`tabVisible` 的实现在 `c02/b4.java:73-88`：如果 `tab.H != null` 且 `cw.B(tab.H, …) != h38.b.X(OPEN)` 则隐藏（`homeProject` 的 H=null 不受此过滤）。`sectionOpen(tab.C)` 即路由图里的 section 是否存在/可用。

**(c) 分类可用性 `cw.B(category, bVar, dwVar, bvVar, z)`**（`com/anthropic/claude/app/cw.java:16-46`，`h38.b = OPEN(X) / UNLISTED(Z) / CLOSED(DS)`）：

| 分类（`h38.c`） | OPEN 条件 | 备注 |
|---|---|---|
| 0 `CHATS` | `g00.b.F == true` | 与 Artifacts 共用同一开关 |
| 1 `PROJECTS` | `(z ? bvVar.R : bvVar.Q) == true` | 宽窄屏取不同字段 |
| 2 `ARTIFACTS` | `g00.b.F == true` | |
| 3 `CODE` | `z ? f10.c8.D() : f10.c8.H()` | |
| 4 `COWORK` | `z ? g53.c.D() : g53.c.H()` → OPEN；否则 `dwVar.F.F() && cVar2.C()` → UNLISTED；否则 CLOSED | 唯一有 UNLISTED 的分类 |
| 5 `DISPATCH` | `z ? c60.c.B() : c60.c.D()` | |
| 6 `ON_DEMAND_ONE` | `g00.b.F && dwVar.G.B()` | |

- 分类 → 根 destination `cw.H(cat)`：CHATS→`List.AllChatsList`、PROJECTS→`AllProjectsList`、ARTIFACTS→`ArtifactGallery`、CODE→`CodeRemote`、COWORK→`CoworkRemote`、DISPATCH→`AgentChat`、ON_DEMAND_ONE→`OnDemandOne`。
- **fallback destination `cw.D(bVar,dwVar,z)`**：`bVar.F` → `AllChatsList`；否则 `c8` 可用 → `CodeRemote`；否则 `coworkRemote` 可用 → `CoworkRemote`；否则 `c60` 可用 → `AgentChat`；否则 → `Settings`。
- 分类被 CLOSED 时的占位页 `cw.G(...)` → `f2` 状态（标题取 `xt.D(cat)` 对应的关闭文案），UNLISTED → fallback 页 `cn(D(...))`。

**(d) 底栏列表的选择**（`d48/j0.java:4066-4071`）：`b65.H` → 空列表（不显示 tab 栏）；`b65.F` → `bb3.C`（Claude 变体列表）；否则 `bb3.B`（基础列表）。`b65` 是 `d48.b52.C()` 的 7 个布尔快照（`d48/b52.java`），字段含义是启动/实验/窗口相关的开关。

**(e) 底栏模型 `d48.bg4(list, selectedKey, D, F)` 的推导**（`d48.rc.invoke` case 3，JADX 反编译失败，用 REA 回查 smali：`evidence/m_d48_rc_invoke.bundle.json` 第 2038–2242 行）：

```kotlin
// state = RouterState, tabVisible = 外部回调
val visible = bb3.B(candidateList, { tab -> /* section 可用性（d3.bp(state, 10)） */ }, tabVisible)
val bySection = visible.firstOrNull { it.C == state.C }                 // 当前激活 section 对应的 tab
val byFirst   = visible.firstOrNull { it.C == state.K() } ?: visible.firstOrNull()
    // state.K() = 状态里 sections[0] 的 id（“第一页”）
val chosen = when {
    bySection != null -> bySection
    state.C != null && state.C !in setOf(fg("settings")) -> null         // 非 tab 页面（如 settings）→ 不高亮任何 tab
    else -> byFirst
}
val selectedKey = chosen?.B                                             // 注意：存的是 tab.B（"chat" 而非 "chats"）
val d = !(bySection != null && !bySection.J && visible.any { it.J })     // bg4.D
val f = (bySection == null && byFirst != null)                          // bg4.F
return bg4(visible, selectedKey, d, f)
```

- `bb3.D = { fg("settings") }`：激活 `settings` section 时 `selectedKey = null`，底栏无高亮项。
- `bg4.F == true`（当前不是直接命中 tab，而是靠 “第一页” 回退映射）时：选中 tab 走**普通图标** `ww.S` 而不是动画图标 `j0.J`（`d48/b88.java` case 0 的 `this.Z` 就是该值）；`bg4.D` 用作“位置迁移”开关。
- `bg4.G`：把 `list` 中 `L == true` 的项映射成 `h23.bk` 枚举列表（给埋点/统计用）。

### 2.3 Tab 点击与重按行为

点击回调（`d31/c0.java:455-470`，由 `d48/b77.java:1961` 创建）：

```java
g26.bb.NavTab.B();                                  // 埋点上下文切到 nav_tab
String sectionId = tab.C;
boolean selected = sectionId.equals(state.C);
onTabClick.invoke(tab, selected, telemetryCtx);     // 预览/埋点回调
onSelect.invoke(new k41.d8(sectionId, 0, true, selected, 0, 50));
// 默认展开 → SelectSection(sectionId, reset=1 smart, closesOverlays=true, showsList=selected,
//                        startsOver=0, appMade=false)
```

- **切到别的 tab**：reset=2（popToRoot）→ 关闭可关闭 overlay → 激活新 section、旧 tab 入 MRU 历史、`G=WalksBack`。
- **重按当前 tab**：reset=4（栈拷贝：弹掉 List 类页面、保留/去重 Detail 类 entry）→ 关闭可关闭 overlay → 发 `ShowList` 效果。
- **“回到第一页”语义**（`ww.C0`，`d48/ww.java:743-775`）：tab item 用 `j99.c5.BV(v, canGoFirst, role = new m9.r(4), onClick = onSelect)` 建立可点击语义；`canGoFirst = selected && !b65.G`。当 `canGoFirst` 为真时额外加 `contentDescription = "Go to the first page"` 与点击处理（`m9.x.C(..., new b87(...))`）→ 重按已选中的 tab 会触发列表回到顶部/第一页（`b65.G` 为真时禁用）。
- 未选中项的无障碍描述 = tab 标题（`m7.g.B(tab.D)`），选中态被 `ww.C0` 覆盖为 “Go to the first page”。

### 2.4 长按预览 / 展开面板（`p6`、`p2`、`bc0`）

- `p6`（`d48/p6.java`）是“tab 预览面板”状态：`H = BooleanState(展开?)`、`G = current p2`、`J = 当前高亮 item key`、`Q = 已展示过预览的 tab key 集合`、`R = 本次禁用预览的 tab key 集合`、`K = itemKey → 预览数据`、`S = 剩余可用条数`。
- 预览内容 `p2 = (tab, section? , items)`（`N(tab)` 构造：`b3.C(sectionId)` 当前 section + `b3.B(sectionId)` 该 section 的条目源）。
- 剩余条数 `G()`：`5 - items.size() - (hasNewButton ? 1 : 0)` → **预览面板最多 5 行**（含 “New chat/新建” 行时列表项再少 1）。
- 触发：在 tab 上按住并拖动超过阈值（`d48/pg.java:93`：`Δy > ViewConfiguration 阈值 && p6.L(tab, true)`）时打开预览；首次打开某 tab 时 `L(tab, z)` 建立预览、发埋点 `c67.bp(tab.G, z, 10)`（`G` 即 2.1 表里的埋点码）并异步加载；`M(key)` 处理点击：`"first page"` → 跳到根列表；`"new"` → 新建；其它 → 找对应条目并调用其回调。
- 展开时底栏 `bb8.B` 顶部会多出 “标题 + 操作按钮” 行（`z13`），底部/额外区可带 `p6`（`ww.M` 里的 `ww.Z(tab…)` 在宽屏/侧栏下的展开菜单）。未展开/无预览时就是普通底栏。

### 2.5 底部浮动栏 `bb8.B`（`d48/bb8.java:20-207`）

调用链：`d48.b77` → `d48.wz.B(list, selectedSectionId, ncVar, modifier, z=bg4.F, z10=b65.G)` → 若存在 `b33.B`（CompositionLocal，预览/展开控制器）则构造 `bc0` 再调 `bb8.B(list, selected, ncVar, modifier, bc0, z, z10, …)`。

结构（由 `e5.n.*` 自定义修饰符与其数值）：

1. **背景容器**：
   - 底色：`j37.b1.B(theme).B.C0()`（主题 surface 色）矩形背景（`d6.t.K(mod, color, RectangleShape)`）。
   - 窗口 insets：`e5.n.BQ(v, new e5.cl(new e5.dl(windowInsets), 57))`（57 = start|end|top|bottom 全边）；再叠加 `e5.dg.B2(…, 80.0f)`。
   - 内边距 `e5.n.BF(mod, start=0, top, end=0, bottom, 5)`：
     - `top = (有预览标题或回调) ? 12 dp : 3 dp`
     - `bottom = (有额外底部内容) ? 12 dp : 3 dp`
2. **（可选）预览头**：`wz.D(title, subtitle, modifier)`（标题 + 副标题，来自 `bb9.bc0.B`）与 `wz.F(button)`（右侧操作 `bc0.C`）。
3. **tab 行**：
   - `float fDG = density.DG(66.0f)` → **66 dp**，用于嵌套滚动/自动收起行为控制（`ww.B5(fDG, fArr2, c7Var)` 与 `j37.b1.B(bf).B.C0()` 配色、9dp 圆角指示 `j99.k1.G(v, dfVar, color, 9.0f, …)`）。
   - 指示背景：`d6.t.B7(mod, dfVarB0, …)`（底部条/指示器动画，`fArr2[0]` 是滚动进度状态）。
   - 行排列：`e5.k(4.0f, true, …)` → **tab 项间距 4 dp**。
   - 每个 tab 项：
     ```kotlin
     ww.P(tab, selected = tab.B == selectedId, onSelect = ncVar,
          modifier = j93.g.J(mod, gd(9.0f, { ripple… })),   // 9dp 按压/水波圆角
          mode = 2, z10 = z, z11 = z10, …)
     ```
   - 行容器：`e5.n.BC(…, 0.0f, 9.0f, 1)` → 水平 0、**垂直 9 dp（top 9dp + bottom 9dp）**（`e5.n.BC/BB` 构造 `cs(start, top, end, bottom)`，实参 `(0, 9, 0, 9)`）。
4. **（可选）尾部内容**：`wz.C(bb4, null, …)`（预览面板列表 / 额外内容）。
5. 栏高核算：普通态（z13=z14=false）= 背景 top 3 + bottom 3 + 行容器 top 9 + bottom 9 + 图标 24 = **48 dp**；预览态（z13=z14=true）= 12 + 12 + 9 + 9 + 24 = **66 dp**（恰好等于 `bb8.B` 里的 66 dp 常量）。

**tab item 的内部构造 `ww.P`（`d48/ww.java:9764-9958`）**：

- 标题文案：`stringResource(tab.D)` → 用于文本布局 `g97.f.K(str, false, null, false, …)`（`g97.b` 是可做字形级过渡的文本状态）与无障碍描述。
- 选中态：`z12 = selected && !z10_param`（`z12` 传入 `ww.C0` 决定 “Go to the first page”）；`z18 = z11_param`。
- 图标：24 dp 容器（`e5.dg.W(j5.r.X, 24.0f)` / `g74.k.DV = 24`）。
  - 未选中：`ww.S(tab, str)` → `g74.b.D(tab.F, str, null, null, color = theme.B.DK(), …)`（`g74.b.D` → `g74.fp.B` 图标字体字形；若 `tab.K != null` 改用 `d6.t.G(tab.K, str, size = e5.n.B9(e5.dg.W(color, 24dp), 2dp), …)`，即 **24dp 容器内 2dp 内边距** 绘制 `ClaudeSparkIcon`）。
  - 选中：`j0.J(tab, z, str)`（`d48/j0.java:3275-3306`）→ `d6.t.C(…, size 24dp, str, d43.cj(…, case 5))` → `d48.n2.C(canvas, sizePx, ink, flourish, reduceMotion?, dotProgress)`。
- 文本与图标合成：`g97.f.D(textLayout, g97.b2.C(style = g97.f.K(...), h0.n0.B(mode=1, 16.0f, …), text, …, iconLambda, …))`；其中 `16.0f` 是 `h0.n0.B` 的尺寸参数（16 dp，文本/图标过渡的度量）。*（bb8 主路径最终只调 `b88` 画图标；文本是否实际绘制取决于 `g97.b2.C` 的布局，R8 合并后无法在字节码层面 100% 区分，复刻时以实际截图为准：图标常显，标签为选中态/紧凑栏显示。）*

### 2.6 选中动效精确数值

#### (a) 底部栏（`bb8.B`）的动画状态

| 动画 | 位置 | 初值 → 目标 | Spec | 说明 |
|---|---|---|---|---|
| **lit tab**（选中下标，用于指示背景在 tab 之间滑动） | `d48/b94.java:65` | 当前 `i`（-1 则保持） | **Spring(dampingRatio = 1.0, stiffness = 1500, visibilityThreshold = 0.01f)**（`d4.j.B6(0,1500,null,5)` → 实际为 1.0/1500） | `mz.B`，`remember(list keys, selectedId)`；无选中时 `-1`，有则 `i` |
| **lit tab alpha**（指示背景透明度） | `d48/b94.java:66` | `selectedIndex >= 0 ? 1f : 0f` | **Spring(1.0, 400)**（`j37.c3.B = B6(0, 400, null, 5)`） | `mz.C` |
| **tab ink**（选中颜色/着色进度） | `d48/j0.java:3283` | `1f`（选中） / `0f` | **Spring(1.0, 800)**（`j37.c3.C = gk.J = B6(1.0, 800, …)`） | label `"tab ink"`，`animateFloatAsState` |
| **tab flourish**（选中图标的强调动效进度） | `d48/j0.java:3284` | `1f`（选中） / `0f` | 选中：**tween(460 ms, delay 0, LinearEasing)**（`B7(460,0,d4.bg.F,2)`，`d4.bg.F = bf(0)` 恒等）；取消：`new d4.ch()`（**Snap：0 ms 直接跳到 0**） | label `"tab flourish"` |
| **tab dot**（未选中 tab 上的提示点） | `d48/j0.java:3296` | `(!selected && bh1.C(tab)) ? 1f : 0f` | Spring(1.0, 800) | `bh1.C` 当前版本恒为 `false`（`s1.java:case 26 → Boolean.FALSE`）→ **badge dot 实际永不显示**，但绘制代码与动画仍在 |
| 其余进度 | `d48/j0.java:3286` | `BZ(bf)`（滚动/按压相关状态） | — | 传入 `d43.cj` 第 4 个参数 |

**指示背景（pill）几何**（`d48/b94.java:11-25`）：

```text
cellW = (totalWidth - 2 * pad) / count
x     = pad + lerp(litTab, 0, count - 1) * cellW      // RTL 时 x = totalWidth - x - cellW
rect  = Rect(x, 0, x + cellW, totalHeight)
```

#### (b) 选中图标绘制 `d48.n2`（`d48/n2.java`）

`n2.C(canvas, sizePx, ink, flourish, reduceMotion, dot)`：

- 若 `dot <= 0`（当前恒成立）→ 直接 `B(canvas, sizePx, ink, flourish, reduceMotion)`：
  - 颜色：`color = lerp(selected ? f.F : f.D, f.G, ink.clamp01)`（`k2.k.W(colorA, colorB, fraction)` 两色插值）。`ink=0` 时：选中项用 `f.F`、未选中项用 `f.D`；`ink=1` 时都趋近 `f.G`。默认色来自 `d48.j0.BF()`：`f.D = theme.CL()`（未选中基色）、`f.F = theme.DK()`（选中基色）、`f.G = theme.BQ()`（最终高亮色）、`f.H = theme.D()`（dot 色）；若 `M != 0` 则 `f.C (单色图标) = null`，改由 `d48.ns` 的三层 token 颜色（`nq.C/F/G/H/D`）绘制。
  - 图标层绘制（`d48.ns.B`，`iX = d3.fk.X(M) = M − 1`）按 `M = 1..5` 分支：
    - **`M=1`**（iX=0，`n2.java:94-103`）：单层图标，`translateY = −1.5 × (size/24) × flourish`
    - **`M=2`**（iX=1，`n2.java:106-223`）：两层自绘 + 缓存图层：`fB2 = ease(min(flourish/0.88, 1))`、`fB3 = ease(max((flourish−0.12)/0.88, 0))`；绘制区 `clipRect(−size/4, −size/4, 1.25·size, 1.25·size)`；上半层 `translateY = −2.6·fB2·scale`、圆点半径 `7.7·scale`（中心 `10.2, 10.2`）与圆角矩形 `(5,10)-(5,8)`，点半径 `max(fB2,fB3)·10` 截断到 1；下半层 `translateY = −2.6·fB3·scale`、`translateX = 11·fB3`、圆点 `(10, 5)` 半径 `7.5·scale`
    - **`M=3`**（iX=2，`n2.java:225-236`）：三次 `ns.C(canvas, fB, scale=size/24, sizePx, layer, color, a0, a1, lineWidth)` 分段：`(0 → 4.7，线宽 4.4)`、`(4.7 → 8.4，线宽 2.2)`、`(8.4 → 24，线宽 0)`
    - **`M=4`**（iX=3，`n2.java:238-290`）：三层 `D/F/H`：`translateX = −1.3·fB·scale`，镜像层 `scaleX = −1`（围绕中心翻转）后再次绘制
    - **`M=5`**（iX=4，`n2.java:295-383`）：多层自绘：`translateY = 7.5·fB` 与 `−4·fB`、`translate(8.42, 14.12)`（`× scale`）、圆角矩形 `(4.98, 0.9)-(15.04, 18.28)` 圆角 `4.5·scale`、镜像层与附加 `translateY = −4.24·scale`
  - `fB = nx.B(f65)` 是 `flourish` 的缓动（`nx.B` = 原生曲线映射）。
- 若 `dot > 0`（仅函数测试/未来开关）：在 24dp 图标右上画点：
  - 中心 `(cx + 11dp·dir, cy − 10dp)`（LTR dir=+1，RTL −1；`n2.java:392`）
  - 挖空圆半径 `6dp × ease(0.3, 1.0, dot)`（`l28.g.BN(0.3,1,dot)`）
  - 实心点半径 `4dp`，颜色 `this.H`，alpha `min(dot, 1)`（`n2.java:393-409`）

#### (c) 颜色/尺寸汇总（底栏）

| 项 | 数值/来源 |
|---|---|
| 图标尺寸 | 24 dp（`g74.k.DV = 24`；`e5.dg.W(j5.r.X, 24.0f)`） |
| 项间距 | 4 dp（`e5.k(4.0f, true, …)`） |
| 栏内边距 | 左/右 0，top = 3dp（无预览）/12dp（有预览），bottom = 3dp（无额外内容）/12dp（有额外内容） |
| 行容器垂直内边距 | 9 dp（top 9 + bottom 9，`e5.n.BC(…, 0.0f, 9.0f, 1)`） |
| 按压/水波圆角 | 9 dp（`j93.gd(9.0f, …)`） |
| 嵌套滚动阈值 | 66 dp（`density.DG(66.0f)`） |
| 图标颜色 | `lerp(selected ? F : D, G, ink)`：未选中 `ink=0` → `D = theme.B.CL()`；选中 `ink=1` → `G = theme.B.BQ()`；`F = theme.B.DK()` 是选中瞬间的起始色 |
| 图标状态 `BF(tab, colorA, colorB, …)` | 默认参数 `0L, 0L` + mask 6（bit2 → `jCL = theme.B.CL()`；bit4 → `jDK = theme.B.DK()`，`d48/j0.java:301-320`）；构造 `n2(ns, mVar, D=jCL, F=jDK, G=theme.B.BQ(), H=theme.B.D())`；`M != 0` 时同时构造 `ns(style, 三层颜色)`（颜色来自 `k9`/`g74.d` 图标层 token `nq.C/F/G/H/D`）并把单色图标 `g74.m` 设为 `null` |

> `j37.c3` 里还有一组共享常量（`j37/c3.java:8-56`）：`B = Spring(1.0, 400)`；`C = gk.J = Spring(1.0, 800)`；`D = gj.B = Spring(0.6, 800)`；`F = gk.D = Spring(0.9, 1400)`；`G = gk.G = Spring(1.0, 1600)`；`H = Spring(1.0, 1600)`（带 transformOrigin 变体）；缓动 `M/N/R = cubic-bezier(0.2,0,0,1)`、`P = (0,0,0,1)`、`Q = (0.3,0,1,1)`、`S = (0.1,0.1,0,1)`；`W = tween(200, 0, (0,0,0,1))`；`V = 30.0f`。这些是全局动效 token，复刻时可直接作为常量表。

### 2.7 紧凑 tab 栏 `b63.B`（`d48/b63.java`）

用于 `d48/b77.java:1008,1804` 的非浮动/列表场景（当底栏不显示但 `c7Var17` 标志为真且 `g1Var == null` 时）：

- 常量：`B = RoundedCornerShape(10.dp)`、`C = RoundedCornerShape(12.dp)`、`D = n6.b1.DZ`（字重 token）、`F = j9.j.H(j5.r.X, s1(21))`（渐变/配色修饰）。
- 选中胶囊填充 `kVarC`：`d4.l.C(active ? 1.0f : 0.825f, j37.c3.C [Spring(1.0, 800)], 0f, "pill fill")` → alpha **0.825 ↔ 1.0**。
- 胶囊尺寸动画：`new b62(active ? 70.0f : 89.0f, 0)`（70/89 dp 的宽度/高度动画状态）。
- 背景色：dark → `theme.B.BK()`，light → `theme.B.C0()`；次级色 `dark ? theme.DF : blend(theme.C0(), theme.DD)`（`j37.cf.V(color, alpha)` 混色）。
- 布局：`e5.n.BC(v, 21.0f, 0.0f, 2)` + `e5.dg.M(v, height = G(active), 0f, 2)`；`G(active) = (active ? 48.0f : D(bf)) + 4.0f`，其中 `D(bf) = 58.0f + (k11.x.F(12, bf) − 12.0f) + 0.0f`（即 **未选中高 ≈ 46 dp + 字体缩放修正，选中高 48 dp，行高再 +4 dp**）。
- 内容：每项 `C(tab, selected, …)`：
  - 图标 `ww.C0(vVarM, selected, …, 0)`，其中 `vVarM = e5.dg.M(r, D(bf), 0, 2)`（高 = 46dp+）
  - 图标本体 `ww.S(tab, null)`（`g74.b.D` 24dp 图标 / badge 图标）
  - 文案 `h0.ln.C(title, e5.n.BC(r, 8.0f, 0.0f, 2), color = theme.B.DK(), …, font = F(bf)，maxLines = 1, overflow = Ellipsis)` → **图标 + 标题文字（8 dp 间距）**，使用主题 `V` 字号 token（`F(bf)` 由 `B`/`D` 圆角与 `n2.bs` 文本样式模板拼成，`b63.java:148-161`）。
  - 选中态 `z` 同时控制 `bc` 的 `z42 = b65.D` 以及 `ww.C0` 的 `canGoFirst`。

### 2.8 宽屏侧栏 / 导航栏（`d33.g1` + `ww.M`）

- 当宽屏布局生效（`g1Var != null`，`d48/b77.java:913-960`）时：不再用底部浮动栏，而是 `g1Var.B(list, selectedId, z=bg4.F, c7Var, hVar2, bf, f55, bVar, modifier, …)` → `ww.M(list, str, onSelect, f, …)`（`d48/ww.java:1117+`）。
- `ww.M` 内维护 `nw` 状态（`list.size()` 个 `nt` 项，`nt.K` 是每项的动画进度），点击时 `nw.Z = index; nt.K = 0f; nw.H()` 重启动画，并把上一项进度归零（`d48/ww.java:1236-1251`）。
- 图标使用 **三变体动画图标**：`j0.BF(tab, selectedColor, unselectedColor, …)` → `d48.ns`（3 个图层 `C/D/F`，`B` 为样式 1..5），`ns` 内部 `H/J` 是两个 `k2.h` 着色器/缓存，按 `progress` 在未选/过渡/选中三层之间插值。
- 文案：`g97` 文本系统 + `e5.dg.K/H` 的内边距 `f + 24dp`、`f + 190dp`（`d48/ww.java:1331-1332`，`f` 为侧栏输入的额外偏移参数）。
- 侧栏底部渐隐/滚动：`e5.n.BF(v, 0, 32dp, 0, f55, 5)`（`d48/b77.java:985` 为另一处窄屏侧边面板的留白）。
- `d33.g1` 自身含 `"tab bar ground"` 动画：`animateFloatAsState(z17 ? 1f : 0f, z17 ? Snap(0) : Spring(1.0, 800))`（`d33/g1.java:220`）；同文件 249 行另有 `fontScale > 1.3f` 的大字号分支。

### 2.9 复刻速查表（底栏）

| 属性 | 值 |
|---|---|
| tab 顺序 | Home(homeProject) → Chat/Claude(chats) → Projects → Code → Artifacts（当 Claude 变体启用时第 1 项 Home 与第 2 项 Claude 都使用 home 图标） |
| 图标 | 24 dp；Home=`home`、Chat=`chatSimple`、Claude 变体=`home`+badge `ClaudeSparkIcon`、Projects=`projects`、Code=`code`、Artifacts=`artifacts` |
| 标题 | Home / Chat(Claude) / Projects / Code / Artifacts |
| 底栏背景 | 主题 surface `theme.B.C0()`，无模糊/无描边（矩形） |
| 栏高 | 24dp 图标项 + 行容器垂直 9dp×2 + 容器 top(3/12) + bottom(3/12)（普通态约 48dp，预览态约 66dp） |
| 项间距 | 4 dp |
| 选中指示 | 指示背景：宽度 = 等分单元宽，位置随 `lit tab` 滑动；`Spring(1.0, 1500)`；透明度 `Spring(1.0, 400)` |
| 选中着色 | `tab ink` `Spring(1.0, 800)`；颜色 `lerp(selected ? F : D, G, ink)`（未选 `D=CL()` → 选中 `G=BQ()`） |
| 图标 flourish | 选中 `tween(460 ms, Linear)`；取消 `Snap(1.0 → 0)` |
| 按压圆角 | 9 dp |
| 重按当前 tab | 栈拷贝 reset + overlay 关闭 + ShowList 效果 + “Go to the first page” 语义（`b65.G` 为真时禁用） |
| 隐藏条件 | 可见 tab ≤ 1 时整栏隐藏 |
