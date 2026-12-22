# Claude Android 导航 / 路由 / 转场动效 / 首页 Tab 逆向分析报告 v2

> 目标 APK：`/home/dev/Documents/Project/claude-reverse/apk/claude.apk`
> 版本：**1.261124.19**（versionCode 26112419），SHA-256 `a4b543e6c137dd599dfc512fde9642fdac0c47906c764420c59fe803a06b2a75`
> 分析工具：REA 7.2.0（`rea-agents`，jadx-headless-mcp 0.8.0 + JDK 21）＋ `work/jadx_out/sources` 全量反编译（58,744 个类）＋ `work/smali_out` 回查；资源来自 `work/apktool_out`
> 本文所有“直接验证”的结论都给出 `类路径:行号`（JADX 输出）或 REA Evidence 文件；标注“推断/未能唯一确定”的部分请勿当作 100% 事实。

---

## 0. 本轮新增结论 & 对 v1 报告的修正

| # | v1 说法 | v2 核实结果 | 证据 |
|---|---|---|---|
| 1 | tab 切换是 `Fade`，`spec = dp(130, 16)` | tab/根页切换确实是 `Fade`，但默认时长是 **300 ms**（`d43.dp(300,16)` 返回 300），缓动 `cubic-bezier(0.4, 0, 0.2, 1)`；另有 **150 ms** 的 Fade 特例（`k02.fz.B`，`dp(150,16)`） | `k02/k.java:1176,1261,1477,1562,1767,1852`；`d43/dp.java:16`；`k02/fz.java:7` |
| 2 | Push 进入子页是整页横移 / 退出页左移 1/3 + scale 0.92（这是 v1 给 rikkahub 的建议值，不是 Claude 的真实值） | Claude 真实 Push：**内容只位移 ±30 dp**（不是整页）、进入页 `alpha = 1 - p`、200 ms `tween` + 缓动 `min(t + 9%, 1)`（即 0.09 → 1，182 ms 走完）、位移曲线是归一化的 `cubic-bezier(0.2,0,0,1)`，**末尾有约 4.9% 的微过冲**（eased(1)=1.049）；场景宿主的时钟是 300 ms（可 seek 时 200 ms） | `f88/f.java:52-300`；`f40/f3.java:192`；`f88/k.java:14-18`；`f88/g.java`；`f5/d9.java:147-262` |
| 3 | 预测性返回里 `d4.l.C(f, ...)` 等是“spec 默认 spring” | 所有 `Animatable` 的默认 spec 明确为 **`Spring(dampingRatio=1.0, stiffness=1500, visibilityThreshold=0.01)`**（`d4/h.java:31` → `d4/ck.java:37`） | `d4/h.java:31`；`d4/ck.java:9-40` |
| 4 | 首页 tab 未涉及 | 完整拆出：5 个 tab 配置（`homeProject/chat/projects/code/artifacts`）、动态变体（`chat` → “Claude” + home 图标 + badge）、可见性规则（OPEN/UNLISTED/CLOSED）、底栏 `bb8.B`、tab item `ww.P`、选中动效全套数值、紧凑栏 `b63.B` | 见第 2 节 |
| 5 | `fd("projects", …, 130)` / `fd("cowork", …, 124)` 被当成配置值 | 130/124 只是 4 参构造的默认掩码位（bit4=是否用默认 keep-rule `bq.C`）；`G` 字段统一为 `k24.bn.B = 3`，经 `SelectSection` 的 `W()` 映射后：切到别的 tab → reset=2（popToRoot）；重按当前 tab → reset=4（栈拷贝），并附带 `ShowList` 效果 | `k41/fd.java:16-24`；`k24/bn.java:12`；`n30/b2.java:1347-1417` |
| 6 | Back 优先级只写了 5 档 | 实际第一优先级是 **按 hint 计算的“认领优先级”** (`n30.m.H`)，只有开启 `f4.B == 1` 且无 overlay 时才走这条；其余层次与 v1 一致 | `k41/b5.java:2562-2674` |
| 7 | （未提及） | 底部栏选中态有一个 **“lit tab”** 动画（`Spring(1.0,1500)`）、alpha 动画 `Spring(1.0,400)`、图标 “ink” `Spring(1.0,800)`、“flourish” 选中 `tween(460ms, Linear)` / 取消 `Snap`；badge dot 动画存在但当前版本恒为关闭 | `d48/b94.java:9-75`；`d48/j0.java:3275-3306`；`d48/s1.java:case 26` |
| 8 | （未提及） | 底栏是全宽矩形 surface 条（不是浮动胶囊）：背景 `theme.C0()`，普通态高 48dp（3+9+24+9+3）、预览态 66dp（12+9+24+9+12），项间距 4dp，按压圆角 9dp；宽屏改用侧栏 `d33.g1`/`ww.M` | 2.5~2.9 |
| 9 | （未提及） | tab 图标来自打包的图标字体 **`assets/cds_icon_symbols.ttf`**（字形码 `home=57482, chatSimple=57399, projects=57545, code=57416, artifacts=57367`），默认 24dp；选中态用字形轮廓做多层动画 | `g74/c.java`、`g74/m.java`、`g74/n.java`、`d48/n2.java` |

---

## 1. 路由与导航架构

### 1.1 总览

```
MainActivity (singleTop, setContent)
  └─ 自研路由控制器 k41.b4  (StateFlow<k41.ck> + Channel<一次性效果>)
        ├─ 状态 k41.ck  (Section 列表 + 当前 section + overlays + history + back 兜底)
        ├─ 命令 cf: d2(Open) / d8(SelectSection) / cw.B(Back) / d3(Pop) / d4(PopTo)
        │           dd(ShowOverlay) / d0(DismissOverlay) / cx(ClaimBack) / d5(ReleaseBack)
        │           cz(ConsumeHint) / d1(MovePages) / d6(Remove) / d7(Replace)
        │           bh(SectionsChanged) / bj(SessionChanged) / bg(Restore) / bk(SwapDestinationInPlace)
        ├─ 纯函数 reducer: k41.b5.B3(state, link, cmd, deps, graph) → k41.f5(state', effects, graph, link)
        └─ 路由图 k41.bv(List<fd>, disabledSectionIds, wideFlag)
  └─ 自研场景宿主 k78.* (类 Nav3 NavDisplay)
        ├─ 场景选择 → 转场规格 f88.f (Fade/EvenFade/FadeOut/Push/Slide/SlideUp)
        ├─ 普通转场：Transition + 每场景 f88.k.B 修饰符（alpha/位移/圆角/zIndex）
        └─ 预测性返回：k78.j 状态机 + k80.t 规格（手机 k80.j/k80.g；宽屏 d43.f3/k80.p）
  └─ 系统返回：androidx.navigationevent (b58.*) → PredictiveBackHandler (b89/k89.*) → k02.b
```

Manifest 中 `android:enableOnBackInvokedCallback="true"`；应用里没有任何 `androidx.navigation*` 依赖，全部是 `com.anthropic.router` 模型层 + R8 重命名后的 `k41`（运行时代码）。

### 1.2 状态模型（全部不可变 data class）

#### `k41.ck` — RouterState（`k41/ck.java:18-27`）

| 字段 | 类型 | 含义 |
|---|---|---|
| `B` | `List<fk>` | 所有 section，每个 section 是一条独立返回栈 |
| `C` | `String?` | 当前激活 section 的 id |
| `D` | `List<Overlay>` | 当前叠加的 overlay，**列表尾部 = 最顶层** |
| `F` | `List<fg>` | 访问过的 section 历史（MRU，尾部最近，不含当前 section） |
| `G` | `fb` | 返回兜底策略：`Z=WalksBack(0)`、`DS=GoesHome(1)`、`DT=LeavesApp(2)`（`k41/fb.java`） |
| `H` | `int` | 备用计数 |
| `J` | `int` | 状态标志（默认 1） |
| `K` | `List<v>` | 持久化附加列表，序列化字段名 `claimTimes`（每项 `v` 带一个 int owner id；`X()` 清理时按 `V()` 只保留仍有效的项） |
| `L` | `Map<bc, cv>` | entryId → hint（`bc` 是 entryId 的 value class） |
| `M` | `Map<r, List<f>>` | back 认领表：owner（overlay 或 entryId）→ 认领列表 `f(key, hint)` |

关键方法（全部返回新 `ck`）：

```java
// k41/ck.java:105  ★ 切 section 的核心：MRU 去重历史
ck B(String sectionId) {
    if (sectionId.equals(C)) return this;
    hist = F 去掉 sectionId 和 当前C;
    hist.add(new fg(C));        // 旧 section 入历史尾部
    return copy(C = sectionId, F = hist, G = WalksBack);
}
// k41/ck.java:236  ★ 返回上一个 tab：激活并从历史移除
ck R(String sectionId) { return copy(C = sectionId, F = F 去掉 sectionId, G = WalksBack); }

// k41/ck.java:290  ★ 设置返回兜底策略并重置 history
ck W(int mode) {
    // mode=1 → G=GoesHome，history 清空
    // mode=2 → G=WalksBack，history = [K()]  （K() = 当前列表第一个 section；即“新 section 打开时记住来源”）
    // mode=3 → G=LeavesApp，history 清空
}
// 其它：Q(fk) 替换同 id section；S(id) 查找 section；G() 当前 section；M() 当前栈顶 entry；
//       H() owner = 顶层 overlay 否则顶层 entry；F(entryId) 全局找 entry；L() 当前 destination；N(id) 取 entry hint（仅当该 entry 存在）
```

#### `k41.fk` — Section（`k41/fk.java:7-14`）

| 字段 | 含义 |
|---|---|
| `B` | section id（字符串，如 `"chats"`、`"projects"`） |
| `C` | root entry（`b8`） |
| `D` | root 之上的 entry 列表（`List<b8>`，栈底→栈顶） |
| `F` | 可选 `Integer` 配置（保留） |
| `G` | 完整栈 = `[root] + D`（缓存） |

方法：`F()` = 栈顶 entry；`G(entryId)` = 下标（找不到 -1）；`B()` = 清空到 root；`H()` = 弹栈顶；`J(list)` = 用完整 entry 列表替换栈（必须仍以原 root 开头，否则抛错 “Section X: the new entries must start with the section's root entry”）。

#### `k41.b8` — Entry（`k41/b8.java:7-16`）

| 字段 | 含义 |
|---|---|
| `B` | 自增 entryId（`int`，由 `e33.c0.H()` 分配，从 `next#` 计数器开始） |
| `C` | `Destination` |
| `D` | 父 entry id（`bc?`） |
| `F` / `G` | 两个布尔标记（如 reused / 栈拷贝标记，`n30.b2.X` 会写 `G=true` 表示“与旧栈同位置复用”） |
| `H` | 优先级/属性整数 |
| `J` | hint 集合 `Set<fg>`（`fg` 只是字符串包装，hint 实际是 `k41.fg(sectionId)` 等） |
| `K` | 整数属性（`dh` 归并结果，用于 back 认领优先级初始值） |

#### `Destination`（`com/anthropic/router/model/Destination.java`）

| 方法 | 默认 | 语义 |
|---|---|---|
| `C()` | 0 | 重置模式类别：List 页默认 1，Detail 默认 2，Extra 默认 3（见 `ClaudeAppDestination`） |
| `S()` | false | 是否“根/列表页”（决定转场：两端都是根页 → Fade；否则 Push） |
| `B2(other)` | false | “同一页”判定（去重/替换），例如 `Chat.B2` 比较会话 id |
| `BG()` | 1 | 深度/层级标记（3 表示“不参与某些合并”） |
| `getParent()` | null | 父 destination（用于栈中补全父链） |
| `getKey()` | this | 列表稳定 key |

提示接口（`com/anthropic/router/model/*Hint.java`、`k01.*`）只做**类型级声明**：`KeepsArrivedLink`、`SectionCheckHint`、`StaysUpOverLinks`、`ArrivedLinkHint`、`SettingsPageHint` 等；entry/destination 实现接口即改变路由语义。

### 1.3 命令层（`k41.b5.J(cf)` 里是可读的命令名表，`k41/b5.java:2724-2781`）

| 命令类 | 名称 | 关键参数 |
|---|---|---|
| `k41.d2` | `Open` | destination、目标 section、来源 entry、`replaceCurrent`、reopen 策略、`closesOverlays`、hint |
| `k41.bf` | `DisplayLink` | 已解析链接 `f9`（sectionId + `[root..chain]` + hint + org/account） |
| `k41.d8` | `SelectSection` | 见 1.5 |
| `k41.cw.B`（单例） | `Back` | — |
| `k41.d3` / `d4` | `Pop` / `PopTo` | entryId / 目标 entryId |
| `k41.d1` | `MovePages` | 把某 section 的一段 entry 移到另一个 section |
| `k41.d6` / `d7` | `Remove` / `Replace` | entryId、可选 remount |
| `k41.dd` / `d0` | `ShowOverlay` / `DismissOverlay` | overlay、`replace`、`beneath` |
| `k41.cz` | `ConsumeHint` | entryId + hint |
| `k41.cx` / `d5` | `ClaimBack` / `ReleaseBack` | ownerId、claimKey、priority |
| `k41.bh` / `bj` / `bg` | `SectionsChanged` / `SessionChanged` / `Restore` | 动态增删 section / 登录态 / 进程恢复 |
| `k41.bk` | `SwapDestinationInPlace` | 原地替换 destination（同 entryId） |

Reducer 入口（`k41/b5.java:246`）：

```java
k41.f5 B3(ck state, fw link, cf cmd, f4 deps, bv graph)
// f5 = { ck state; List<cd> effects; bv graph; fw link }
```

分派：`d2(Open) → n30.t.N(...)`，`d8(SelectSection) → n30.b2.X(...)`，`cw.B(Back) → b5.F` 判定后 `b5.C` 执行，其余在 `b5.B3` 内联；每个分支都是纯函数，返回新 `ck` + 效果列表（`c5 BackClaimed`、`c6 ExitApp`、`c7 Rejected(cmd, ch)`、`cc ShowList` 等）。

### 1.4 Section 图与全部 section

路由图 `k41.bv(List<fd> sections, Set<fg> disabled, boolean wide)`（`k41/bv.java`）；`fd` 是 section 声明（`k41/fd.java`）：

| 字段 | 含义 | 默认 |
|---|---|---|
| `B` | section id | — |
| `C` | root `Destination` | — |
| `D` | keep-rule（未超宽/普通） | `bq.C`（4 参构造 bit4 置位时） |
| `F` | keep-rule（超宽/wide，`graph.D==true` 时用 `C(boolean)`） | 可空 |
| `G` | 重按当前 tab 的默认 reset 值（1/2/3 → 映射成 2/3/4） | `k24.bn.B = 3` |
| `H` | section 可重置/重解析谓词 `(fk)→boolean`（`b5.X()`），为空视为 true | `b5.C`（`f6` 恒 true） |
| `J` | 其它 flag | false |

`k01.bl` 是 section 构建 DSL（`root = …`，`declares two sections`、`calls inSection() but declares no section(root = …)`）。全部 `k41.fh`（section provider）实现：

| section id | provider 类 | root destination | root 来源 / 备注 | 可用性 |
|---|---|---|---|---|
| `"chats"` | `d49.f2` | `List.AllChatsList`（app 层）／`com.anthropic.claude.chat.navigation.AllChatsList`（chat 模块，实际列表 UI 用后者） | `fd.B(base, resolver, null, null, 59)`（`d49/f1.java:24`）；`C()` 依赖登录态 `v.F(g00.b)` | 登录后 open |
| `"homeProject"` | `h26.p` | `com.anthropic.claude.homeproject.HomeProjectPage`（`S()=true`） | `h20/l.java:121` `blVar.K(homeProjectPage, "homeProject")`；由 `h26.k` 提供 `bk.B()` | `isOpen = 存在 home project` |
| `"projects"` | `i41.b2` | `com.anthropic.claude.project.navigation.AllProjectsList` | `i41/b1.java:17` `new fd("projects", AllProjectsList.C, bq.D, 130)` | 条件 open（projects 功能开关） |
| `"artifacts"` | `d67.v` | `ArtifactGallery`（`com.anthropic.claude.app...`） | `d65/gl.java:93` `blVar2.K(artifactGallery, "artifacts")` | `g00.b.F`（artifacts 权限/开关） |
| `"code"` | `f17.bh` | `CodeRemote` | `f17/bg.java:12` `new fd("code", CodeRemote.C, null, 124)`；`D()` 可动态换 keep-rule | `f10.c8.H()/D()` 或 `CLAUDE_CODE_WEB` 能力 |
| `"cowork"` | `c61.m` | `AgentChat` | `c61/f.java:12` `new fd("cowork", AgentChat.C, null, 124)` | `dw.B` 能力 |
| `"coworkRemote"` | `d49.lm` | `CoworkRemote` | `d49/lv` 区域定义 | `dw.D.G()/D()` |
| `"routines"` | `d49.q0` | `CodeRoutines` 相关 | `d49.lv` 区域定义（定时任务） | `f33.c.B()` |
| `"onDemandOne"` | `d49.np` | `OnDemandOne` | `d49.nz` 定义 | `isOpen` 受能力控制 |
| `"incognitoChatApart"` | `d49.n1` | `IncognitoChatApartRoot` | 基于 `in94.t` 的 section 拷贝 | 特定条件 |
| `"settings"` | `d49.qz` | `Settings`（`List.Settings`，`S()=true`） | 始终存在，`C()=true` | 始终 open |
| `"dispatch"` | `b7.k`（经 `d49.ks`） | `Dispatch` 相关 | `c61.j` 注册链接 `"dispatch"` | — |

> 说明：`i41.b2.C()` 的表达式是 `((Boolean) this.B.N.getValue()).booleanValue() && !((Boolean) new b5(this,27).invoke()).booleanValue()`（`i41/b2.java:26-30`），即两个数据源共同决定。`d48.b14` 里列出了所有 section id 常量：`B="chats", C="projects", D="code", F="artifacts", G="coworkRemote", H="settings", J="cowork", K="onDemandOne", L="routines", M="incognitoChatApart", N="homeProject"`（`d48/b14.java:6-18`）。

### 1.5 `SelectSection`（`k41.d8`）精确算法

`k41.d8` 构造参数（`k41/d8.java:9-21`，`i82` 为默认掩码）：

```java
d8(String sectionId, int resetMode /*B*/, boolean closesOverlays /*C*/, boolean showsList /*D*/,
   int startsOver /*F*/, boolean appMade /*H*/)
// 默认：resetMode=1, closesOverlays=false, showsList=false, startsOver=0, appMade=true
// tab 点击时：new d8(tab.sectionId, 0, true, isCurrentTab, 0, 50)
//   → 50 = 0b110010 → resetMode=1(默认), closesOverlays=true, showsList=isCurrentTab, startsOver=0, appMade=false
```

Reducer `n30.b2.X(state, cmd, ctx)`（`n30/b2.java:1368-1418`）：

1. `section = state.S(cmd.sectionId)`；不存在 → `SectionUnavailable`（若在图 disabled 集合里）或 `UnknownSection`，返回拒绝效果。
2. `spec = graph.B(sectionId)`；`defaultReset = (spec == null || spec.G == 0) ? k24.bn.B(3) : spec.G`。
3. **reset 解析** `W(state, cmd, defaultReset)`（`n30/b2.java:1347-1366`）：

   | cmd.resetMode | 目标 section 与当前关系 | 生效 reset 值 | 含义（后续 `fk.X(i)=i-1` 取 ordinal） |
   |---|---|---|---|
   | `1`（smart，tab 点击默认） | 不同 section | `2` | ordinal 1 → **popToRoot** |
   | `1`（smart） | 同一 section（重按当前 tab） | `defaultReset=3` → ordinal 2 → 值 `4` | **栈拷贝**（若 spec.G=1 → 值 2 → popToRoot；若 spec.G=2 → 值 3 → 重新解析） |
   | `2` | 任意 | `2` | popToRoot |
   | `3` | 任意 | `3` | 重新解析 root 链 |
   | `4` | 任意 | `4` | 栈拷贝 |
   | `0`（其它调用方直接用 0 时） | 任意 | `0` → `d3.fk.X(0)` 直接抛异常；所以有效调用必须给 1..4 | — |

   - 若生效值 ∈ {3, 4}（重新解析 / 栈拷贝）且 `!b5.X(ctx, section)`（spec.H 谓词返回 false）→ 强制降级为 `2`（popToRoot）。
4. 应用 reset：
   - `2`：`section.B()` → 只保留 root。
   - `3`：`ctx.N(section)` → 通过 resolver 重新解析 root 链（`e33/c0.java:277-302`：重算 root link，保留仍匹配的旧 entry，追加新解析出的链；结果等于原栈则沿用原对象）。
   - `4`：`b5.BM(section, new f3(1))`（`k41/b5.java:2379`）→ 从 `[root]` 重新累积，跳过 `destination.C() == 1` 的 entry（即 List 页），对 `C()!=1` 的 entry 若与栈顶“同一页”(`B8`) 则替换、否则追加。
5. `state.Q(section)` 替换该 section。
6. 若 `cmd.closesOverlays`：`state = n30.w.B5(state, n30.b2.T(state))` —— `T` = 所有 `overlay.L() == true`（可被 Back 关闭的 overlay），全部移除。
7. `state = state.B(sectionId)` —— 激活 section：**MRU 历史更新**（去掉目标与旧当前，把旧当前追加到 `F` 尾部），`G = WalksBack`。
8. 若 `cmd.showsList`：效果列表加 `k41.cc.B`（`ShowList`，名为 `ShowList` 的单例，`k41/cc.java`）。
9. 若 `cmd.startsOver`（`cmd.G`）非 0：`state = state.W(cmd.G)`（1/2/3 见 1.2）。
10. 返回 `new f5(state, effects, 12)`。

**Tab 点击的完整语义**：

- 点其它 tab：目标 section popToRoot → 关闭可关闭 overlay → 激活并把旧 tab 压入 MRU 历史 → 不发 ShowList → `G=WalksBack`。
- 重按当前 tab：栈拷贝（弹出 root 之上的 List 类页面、保留/去重 Detail 类 entry）→ 关闭可关闭 overlay → 激活自身（历史不变）→ 发 `ShowList` 效果；同时 tab item 上启用了 “Go to the first page” 语义（`ww.C0`，见 2.3）。

### 1.6 `Back` 判定树（`k41.b5.F`，`k41/b5.java:2562-2674`；执行 `b5.C`，`2499-2534`）

按优先级从高到低：

1. **优先级认领（`BackClaimed`）**：仅当 `f4.B == 1`（deps 的开关枚举 ordinal 0）且 `graph.D == true` 且 overlay 列表为空时：  
   计算当前栈顶 entry 的优先级（`b8.K` 经每个认领 hint 用 `n30.m.H(state, entryId, hint)` 逐次 `dh = max` 归并），再遍历 root 之上的所有 entry，取 `n30.m.H > 栈顶优先级` 的**最大者**；若存在 → `h(ownerEntryId, bestHintKey)` → `C()` 发效果 `c5(owner, key)`，状态不变（由页面自己的 back handler 消费）。  
2. **顶层 owner 的认领**：`owner = state.H()`（顶层 overlay，否则栈顶 entry）；`claim = state.C(owner).lastOrNull()`；非空 → `h(owner, claim.key)` → 发 `BackClaimed`。
3. **顶层 overlay 拒绝返回**：`overlay.J() == false` → `p`（`StaysOnBack`）→ 返回 `Rejected(Back, OverlayStaysOnBack)`，状态不变。
4. **有 overlay**：`j` → `C()` 弹出最后一个 overlay（`D` 去掉尾部 1 个）。
5. **当前 section 栈可弹**：`section.D` 非空 且 `b5.B1(graph, section) != section.G.size()`（`B1` 计算 keep-rule 要求**至少保留**的 entry 数：root + 从栈顶向下连续满足 keep-rule 的 entry；两者不等说明还有可弹出的 entry，`k41/b5.java:55-73`）→ `m(section)` → `C()` 执行 `state.Q(section.H())`（弹栈顶）。
6. **root entry 自身有认领**：`claim = state.C(bc(section.C.B))` 非空 → `h(rootEntryId, key)` → `BackClaimed`。
7. **到达 section 底部，按 `state.G`（`fb`）兜底**（进入条件：`state.B` 非空且 `currentSection != null`）：
   - `WalksBack`（ordinal 0）：取 `F` 最后一个 `fg`（`str3`）；若存在 → `n(str3)` → `C()` 执行 `state.R(str3)`：**激活上一个 tab 并把它从 history 移除**（G=WalksBack）。若 history 为空 → `l(currentSection)` → 见下。
   - `GoesHome`（ordinal 1）：`l(currentSection)` → `C()`：若 `b5.X(ctx, section)` 为真则 `state.Q(ctx.N(section)).R(sectionId)` 并关闭可关闭 overlay，否则 `state.R(sectionId)`（即重解析后留在 home）。
   - `LeavesApp`（ordinal 2）：落到 `k` → `C()` 发效果 `c6`（ExitApp，交还系统退出）。
8. 异常兜底：以上都不满足（例如没有任何 section）→ `k`（Exit）。

辅助方法：
- `b5.B8(d1, d2)`：两个 destination 是否“同一页”（`d1 == d2 || d1.B2(d2) || d2.B2(d1)`，`k41/b5.java:1944`）。
- `b5.D(section, index, ctx)`（`2536`）：弹栈时处理链式 entry —— 如果被弹 entry 之后的所有 entry 都与它“同页”或可重置，则一起弹掉，否则只弹到该位置；另有 deps 开关控制是否保留 back 栈上的 entry。
- `b5.BM` 栈拷贝的跳过谓词就是 `new k41.f3(1)`：`((b8)obj).C.C() == 1`（`k41/f3.java:case 1`）。

### 1.7 持久化（kotlinx.serialization，实际字段名）

- **外层信封** `k41.cl`：`com.anthropic.router.model.NavStateCodec.Envelope { version: Int, key: String, state: NavState }`（`k41/cl.java:11-14`）。
- **`NavState`** `k41.cj`（`k41/cj.java:11-20`）共 8 个序列化字段：

  | 字段名 | 对应 `ck` 字段 | 类型 |
  |---|---|---|
  | `sections` | `B` | `List<Section>`（每项含 `id`、`root`、`above` 链） |
  | `activeSection` | `C` | `String?` |
  | `overlays` | `D` | `List<Overlay>`（多态序列化） |
  | `sectionHistory` | `F` | `List<fg>`（就是 MRU tab 历史） |
  | `onRootBack` | `G` | `fb` 枚举（WalksBack / GoesHome / LeavesApp） |
  | `nextId` | `H` | `Int`（下一条 entryId） |
  | `nextOpenTick` | `J` | `Int` |
  | `claimTimes` | `K` | `List<v>` |

  `L`（entry hint map）与 `M`（back 认领表）**不持久化**，属于运行期状态。
- 编码入口 `k41.cr.C(ck, key)` / 解码 `k41.cr.B(key, default, …)` / `D(navState, …)`；`bg Restore` 命令即用解码结果替换整个状态。进程重建后：当前 tab、每个 tab 的子栈、overlay 栈、**tab 返回历史**、返回兜底策略全部恢复。

### 1.8 路由层还要知道的两个细节

- **`Open`（`n30.t.N`）**：默认把新 destination 压到目标 section 栈顶；若目标 section 不存在会走 `SectionUnavailable/UnknownSection`；带 `replaceCurrent` 时替换栈顶；带 `reopen` 策略时处理“目标已在栈中”的情况（`MoveToTop / GoBackDown / StackCopy`）；`closesOverlays` 同 `SelectSection`。
- **入口/启动**：`SessionChanged` / `SectionsChanged` / `Restore` 后，初始 section 与 `G`（兜底策略）由 `b5.BP`、`b5.BJ` 等根据可用 section 列表 + 登录态计算；`b5.BN` 在移除 section 时同步清理 history，并在当前 section 被移除时回退到 `F.last()` 或列表第一个 section。
- **Overlay**：`ClaudeAppOverlay` 共有 40+ 种（`ViewerCover`、`ArtifactFullScreen`、`ArtifactLinkViewer`、`CodeArtifactViewer`、`ImageGalleryFullScreen`、`ExperienceSpotlightSheet`、`UpgradeToProBottomSheet`、`FeedbackSheet`、`MemoryManageWeb`、`BuyCreditsBottomSheet`…）；实现 `StaysUpOverLinks` 的 overlay 不会被 `closesOverlays` 关闭，实现 `MovesToSideSheet` 的在宽屏移入侧栏（`Extra.Page`/`SideSheet`）。
- **宽屏双栏**：`Destination.F()` 返回 `k41.b`(默认单栏)、`j16.b.B`(登录态相关双栏)、`j16.c.B`(list-detail 双栏)；`ClaudeAppDestination.F()` 里 `BM()` → `j16.c.B`（如 `AllProjectsList`、`ProjectDetails`、`ProjectMemory` 等），`BP()` → `j16.b.B`（如 `AllChatsList`、`ArtifactGallery`、`Chat`、`Chat` BP=true → `j16.b.B`）。这是宽屏下 Projects 页左右分栏的来源。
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
---

## 5. 首页各 Tab 内容页：根节点、结构、已验证细节

> 说明：Claude 的每个 tab 页都是 1000~3500 行的 Compose 巨型函数，R8 把绝大多数 UI lambda 合并进了 `f10.* / c63.* / e63.*` 之类的合成类。下面给出每个 tab 的**入口类、根节点/状态、已验证的布局/文案/交互**，并标注哪些还需要按第 6 节的方法继续下钻。

### 5.1 总表

| Tab（tab key） | section | 根 destination（`S()`=true） | 根页面入口类 | 页面主要状态/依赖 |
|---|---|---|---|---|
| Home（`homeProject`） | `homeProject` | `com.anthropic.claude.homeproject.HomeProjectPage` | `h26.k.B(bc, v, bf)`（`h26/k.java:30`） | 状态机 `h26.n`（`h26/n.java`）：`J0()` → `v` 状态（`r`=Finding、`s(projectId, title)`、`q(boolean)`）；`J1()` → `x`（`HomeProjectWords`：`screen_title / chat_label / missing_title / missing_subtitle / empty_title / empty_subtitle`，`h26/w.java`）；数据来自 `h26.g`（`g01.k` 设置存储里的 home project + `d9` + `f89.b`，`g.B()` 返回 `d(id, x)` 或 null） |
| Chat（`chat`） | `chats` | `List.AllChatsList` / `com.anthropic.claude.chat.navigation.AllChatsList` | `com.anthropic.claude.chat.navigation.c.B`（`c.java:107`）→ `f03.bn.C`（`f03/bn.java:704`） | `j83.b` nav entry、`f03.n` 列表状态机、`c65.z`、`p.D(bf)` 列表数据（`cf` 工厂列表）、`k41.bc` entryId、`c10` 列表 filter（`F/G/H/J/K(bf)`）、`wd`、`bh` 等 |
| Projects（`projects`） | `projects` | `com.anthropic.claude.project.navigation.AllProjectsList` | `i41.t.C`（`i41/t.java:158`）→ `i41.bt.B(...)` | `k01.cd` 当前条目（`b7.K`）、`j`/`z` 状态、列表数据 `c4`；子页 `ProjectDetails` 走 `i41.t.D` |
| Artifacts（`artifacts`） | `artifacts` | `ArtifactGallery`（`List.ArtifactGallery`） | 由 `d65.gl` case 7 的 `k01.bl` 注册（`d65/gl.java:71-130`）；`ArtifactGallery.D` 序列化器/显示目标在 `d65/*`、`c72/h.java` | `ArtifactGallery` 挂 `d67.p` 链接表（`"artifacts", "public", "artifact", "code", "invitation"`）；另有 `ArtifactFullScreen` overlay、`ArtifactDetailPage`、`ArtifactLinkViewer` 等 |
| Code（`code`） | `code` | `CodeRemote`（`List.CodeRemote`） | `c65.b0` 等 `c65.*`；section 由 `f17.bg` 定义，`f17.bh` 提供动态 keep-rule | `CodeRemote`（`S()=true`，`T()=true`，`C()=2`）；`CodeRemote` 子页 `CodeRoutines`、`CodeNotifications`、`CodeProjects`、`CodeOriginalChat` 等（见 `ClaudeAppDestination.List`） |
| Cowork（不在默认 5 个底栏项里，按能力动态出现） | `cowork` | `AgentChat`（`List.AgentChat`，`S()=true`） | `c61.g`（`c61/g.java`） | `c61.f` 定义 section `"cowork"`；`c61.m` provider；`coworkRemote`（`CoworkRemote`）、`routines`、`onDemandOne`、`incognitoChatApart` 为关联 section |

> Cowork 为何不在 `d48.bb3.B` 的 5 项里：底栏配置只列了 `homeProject / chat / projects / code / artifacts`；`h38.c.COWORK` 仅作为 `bb2.H` 的分类枚举与可用性判断（OPEN/UNLISTED/CLOSED）以及 `cw.H(cat)` 的根页映射存在。也就是说 **Cowork 入口来自其它 surface（首页/设置/动态入口或 Claude 变体），不在这条默认底栏列表里** —— 如果后续版本把 Cowork 加进 `bb3.B`，只需在列表追加一项并沿用同样的字段即可。

### 5.2 Chat（Chats / Claude）tab 已验证细节

- **双层入口**：`com.anthropic.claude.chat.navigation.c.B` 负责取依赖并拼 `f03.bn.C` 的 25 个参数；`f03.bn.C` 是主列表屏。
- **列表数据**：`p.D(bf)` 得到列表控制器；`f03.bn.N/P/Q` 计算列表行、`Q(ck, i)` 及 `R/S` 取会话信息（`c.java:916-1402`）。
- **可见文案**（`f03/bn.java` 引用的字符串资源）：`Chats`、`Recents`、`Loading`、`Stopped selecting`、`Delete`、`This can’t be undone.`、`Couldn’t load more. Try again.` → 列表包含 **Chats / Recents 两组**；多选模式（`Stopped selecting` 取消选择、`Delete` 删除确认弹窗 `This can’t be undone.`）；分页失败提示 `Couldn’t load more. Try again.`。
- **使用中的 UI 组件**（`f03/bn.C` 里可见的调用）：
  - 顶部/列表滚动与折叠：`j93.k.R(mod, jg, …)` / `j93.k.Q(mod, z58, …)`（`j93.k` 系列是滚动联动的修饰符/模糊/阴影渐变；`f03/bn.java:3434-3438`）
  - `bn.D(...)`：包裹列表内容 + `j99.cs.J(...)`（`f03/bn.java:3381,3405,3491`）
  - 选中/长按：`e73.cr` case 27 回调
  - 列表行：`bn.B(...)`（`f03/bn.java:118`，`d48` 系列的行组件）
- **多选/删除/重命名/置顶**等 session 操作由 `f03.n` 状态机与 `d45.n`、`d49.*` 的 action 类处理（`java` 侧可见 `ChatRow`、`Delete`、`Delete selected` 等埋点上下文）。
- **标题与搜索**：`Chat` tab 的标题即 `bb2.D` 的 “Chat”/“Claude”；列表顶部有搜索/新建入口（`f03.bn.F/G/H/J` 是相关的辅助 composable，`f03/bn.java:3584-3752`）。

### 5.3 Projects tab 已验证细节

- **入口**：`i41.t.C(bc, v, bf)` 收集 `k01.cd` 当前条目、`j`/`z` 依赖与 `c4` 列表数据，调用 `i41.bt.B(...)`（`i41/t.java:158-281`）。
- **空态文案**：`i41` 包引用 `Looking to start a project?`。
- **详情页**：`i41.t.D(bc, ProjectDetails, dc, …)`（`i41/t.java:284`）为项目详情；`ProjectDetails.getKey() = new j74.dn(projectId)`，`getParent()` 指向 `ProjectDetails`；`S()` 委托数据（`isRoot`）。
- **宽屏**：`AllProjectsList.BM()=true` → `F() = j16.c.B`（list-detail 双栏）。

### 5.4 Artifacts tab 已验证细节

- section 注册（`d65/gl.java:71-130`）：`blVar2.K(artifactGallery, "artifacts")`；`blVar2.J(Destination, ArtifactGallery, serializer)`；`blVar2.D = ArtifactGallery.class`；`blVar2.M = new e17.c(…, fVar /* 显示目标 */, xx /* 事件 */, fVar2 /* 埋点 */)`。
- 路由链接（`d65/gl.java:95-102`）：`/artifacts/{rest...}`、`/public/artifacts/{rest...}`、`/artifact/{rest...}`、`/code/artifact/{rest...}`、`/code/frame/{rest...}`、`/invitation/{rest...}`。
- 关联 overlay：`ArtifactFullScreen`、`ArtifactInvitationPage`、`ArtifactLinkViewer`、`CodeArtifactViewer`（`MovesToSideSheet`，宽屏进侧栏）、`ImageGalleryFullScreen`、`SharedChatFullScreen`。
- 依赖包：`d65`（405 个类）与 `c72.h`。

### 5.5 Code tab 已验证细节

- section 定义：`f17.bg.B = new fd("code", CodeRemote.C, null, 124)`（`f17/bg.java:12`）。
- provider `f17.bh`：`C()` = `c8.H() || g00.b.B(CLAUDE_CODE_WEB)`；`D()` 默认返回 `bg.B`，如果 `df.invoke()` 返回自定义 keep-rule 则用 `fd.B(bg.B, null, rule, null, 119)` 替换（动态 keep-rule）；`isOpen()` = `c8.D()`。
- 根 `CodeRemote`：`S()=true, T()=true, C()=2`（`ClaudeAppDestination$List$CodeRemote`）。
- 子目的地（`ClaudeAppDestination.List`）：`CodeNotifications`（S=false）、`CodeProjects`（S=false）、`CodeRoutines(toolbar)`（S=false）、`CodeRoutineDetails`、`CodeRoutineHistory`、`CodeOriginalChat`（Detail）。
- 根页入口在 `c65.*`（62 个类，`c65.b0` 等）。

### 5.6 Cowork / 关联 section 已验证细节

- `c61.f.B = new fd("cowork", AgentChat.C, null, 124)`；provider `c61.m`（`D()=f.B`，`C()/isOpen()` 走 `dw.B` 能力）。
- `AgentChat`：`List.AgentChat`，`S()=true`，`C()` 默认 1（List 默认）。
- 关联：`coworkRemote`（`d49.lm`，`CoworkRemote`）、`routines`（`d49.q0`）、`onDemandOne`（`d49.np`）、`incognitoChatApart`（`d49.n1`）。

### 5.7 Home（homeProject / “Home” / “Claude” tab）已验证细节

- `HomeProjectPage` 是 `S()=true` 的根 destination，`B()` 返回 4（稳画面/层级），序列化器 `D`。
- 页面注册：`h20/l.java:108-125`（`blVar.K(homeProjectPage, "homeProject")`；`blVar.M = new e17.c(HomeProjectPage, HomeProjectPage, null, null, contentLambda)`）。
- 状态机 `h26.n`（`h26/n.java`）：初始 `DV = mutableStateOf(r.B)`（Finding）；`J0()` 返回当前 `v` 状态（`r`/`s`/`q`）；`J1()` 取 `h26.d.C`（`x` = words）；`J2/J3()` 处理一次性聚焦/初始化；`J()` 协程监听 `h26.g`（`B()` → `d(id, x)`）。
- `h26.g.B()`：从 DI 设置里读 `homeProject` 数据 → 仅当 `id` 非空、`x != null`、`f89.b.B()` 为真、`d9.B()` 为真时才返回。
- 渲染：`h26.k.B` 用 `k38.g.R(...)` 取得 `h26.n` 实例；`x = n.J1()`；`s = n.J0() as? h26.s`；按 `s.C != null` 等条件渲染 `n52.f.B(...)` 或 `bj.C(...)`（带 `b0` 状态 + `k91.h`/`k90.b` 工具）；无数据时使用 `h26.r.B`（Finding）→ 占位。
- 文案字段：`HomeProjectWords(screen_title, chat_label, missing_title, missing_subtitle, empty_title, empty_subtitle)`（`h26/x.java`、`h26/w.java` 描述符 `com.anthropic.claude.homeproject.HomeProjectWords`）。

### 5.8 需要继续下钻的部分（方法已备好）

各 tab 内容页的逐项像素值（列表行高、卡片圆角、字号/行高、顶栏高度、图标尺寸、颜色 token）分散在 `f03.bn.C`（2850 行）、`i41.bt`、`c61.g`、`c65.*`、`d65.*` 的合成 lambda 里，JADX 已全部输出在 `work/jadx_out/sources`；按 `analysis/rea.sh` 的用法可以对任何具体 composable 或失败方法（如 `d48.rc.invoke`、`d93.bf4.invoke`）拉取 REA evidence 并用 smali 回查。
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
