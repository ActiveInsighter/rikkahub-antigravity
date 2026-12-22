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
