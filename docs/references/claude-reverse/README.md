# Claude Android 导航 / 路由 / 转场 / 首页 Tab 逆向资料

本目录是对 **Claude Android APK 1.261124.19**（versionCode `26112419`，minSdk 32 / targetSdk 37，SHA-256 `a4b543e6c137dd599dfc512fde9642fdac0c47906c764420c59fe803a06b2a75`）做逆向分析得到的完整资料，用于在 rikkahub 中精准复刻 Claude 的导航、路由、过渡动效与首页底部 Tab 行为。

> 分析工具：REA 7.2.0（`rea-agents`，jadx-headless-mcp 0.8.0 + JDK 21）＋ jadx 1.5.7 全量反编译（58,744 个类）＋ apktool 3.0.3 资源解包；R8 混淆后的类名都是 `k41`、`d48`、`f88`、`k80` 这种短名，**只对当前 APK 版本有效**。

## 目录

| 路径 | 内容 |
|---|---|
| `REPORT-v2.md` | **主报告**（约 1100 行）：路由架构、首页 Tab 全量数值、转场/预测性返回公式、各 tab 内容页入口、复刻参数表、REA 证据清单 |
| `REPORT-v1-prior.md` | 上一轮报告（v1）；v2 第 0 节列出了对 v1 的 7 处修正（Fade 300ms、Push 仅 ±30dp、默认 Spring(1.0,1500)、首页 tab 数据等） |
| `parts/01-router.md` … `parts/06-evidence-replication.md` | 主报告的分节源文件，便于单独阅读某一主题 |
| `evidence/INDEX.md` | 24 个 REA Evidence bundle 的索引（evidence_id / 表示 java 或 smali / 目标方法或类） |
| `evidence/m_*.bundle.json` | 13 个方法级 REA Evidence（`d48.rc#invoke`、`d93.bf4#invoke` 为 JADX 失败后 REA 自动回退的 smali） |
| `evidence/cls_*.bundle.json` | 11 个类级 REA Evidence（`d48.bb3`、`d48.bb2`、`f88.l`、`f88.k`、`f88.f`、`k80.j`、`k80.p`、`k41.ck`、`k41.d8`、`d48.b94`、`k89.f`） |
| `scripts/` | 本地复现脚本（`rea.sh`、`collect_rea_evidence.sh`、`collect_rea_classes.sh`），依赖 `/home/dev/Documents/Project/claude-reverse` 里的工具链（Node 26.15.1、JDK 21、jadx-headless-mcp JAR、APK），不是本仓库构建的一部分 |

## 一页速查（精确数值）

### 路由（`k41.ck` / `k41.fd` / `k41.d8` / `n30.b2.X`）
- 状态 `ck { sections: List<fk>, activeSection: String?, overlays: List<Overlay>, sectionHistory: List<fg>, onRootBack: fb, nextId, nextOpenTick, claimTimes }`；`onRootBack ∈ {WalksBack, GoesHome, LeavesApp}`。
- `ck.B(section)`：切 section 时 **MRU 去重历史**（把旧当前 section 压入 `sectionHistory` 尾部，`onRootBack=WalksBack`）；`ck.R(section)`：返回时激活并**从历史移除**。
- Tab 点击 = `SelectSection(sectionId, reset=1 smart, closesOverlays=true, showsList=isCurrentTab, startsOver=0)`：
  - 切到别的 tab → reset=2（popToRoot）；
  - **重按当前 tab** → `defaultReset=3` 映射成 reset=4（栈拷贝：跳过 `Destination.C()==1` 的 List 页，Detail 页去重保留）+ 发 `ShowList` 效果 + “Go to the first page” 语义。
- Back 判定优先级（`k41.b5.F`）：
  1. 优先级认领（按 hint 计算 `n30.m.H`，仅 `f4.B==1 && graph.D && overlays 空`）→ `BackClaimed`
  2. 顶层 owner（顶层 overlay，否则栈顶 entry）的认领 → `BackClaimed`
  3. 顶层 overlay 拒绝（`J()==false`）→ `Rejected(OverlayStaysOnBack)`
  4. 有 overlay → 弹 overlay
  5. 当前 section 栈可弹（`section.D` 非空 且 `B1(graph, section) != 栈大小`）→ 弹栈顶
  6. root entry 认领 → `BackClaimed`
  7. 到底：`WalksBack` → `history.last()`（可空则回 home 重解析）；`GoesHome` → 重解析当前 section；`LeavesApp` → `ExitApp`
- 持久化字段：`NavStateCodec.Envelope { version, key, state }`；`NavState { sections, activeSection, overlays, sectionHistory, onRootBack, nextId, nextOpenTick, claimTimes }`。

### 首页底部 Tab（`d48.bb3` / `d48.bb2` / `d48.bb8` / `d48.j0` / `d48.b94` / `d48.n2`）
- 配置顺序：`Home(homeProject)` → `Chat(chats)` → `Projects` → `Code` → `Artifacts`；图标字体 `assets/cds_icon_symbols.ttf`（`home=57482, chatSimple=57399, projects=57545, code=57416, artifacts=57367`），默认 **24 dp**。
- “Claude” 变体：第 2 项改为 `Claude` + `home` 图标 + `ClaudeSparkIcon` 星芒 badge；过滤后只剩 ≤1 个 tab 时整栏隐藏。
- 底栏 `bb8.B`：**全宽矩形 surface 条**（不是浮动胶囊）；普通态高 **48 dp**（3+9+24+9+3），预览态 **66 dp**（12+9+24+9+12）；项间距 **4 dp**；按压圆角 **9 dp**。
- 选中动效：
  - 指示背景滑动 “lit tab”：**`Spring(dampingRatio=1.0, stiffness=1500)`**，`visibilityThreshold=0.01`
  - 指示背景 alpha “lit tab alpha”：**`Spring(1.0, 400)`**
  - 图标着色 “tab ink”：**`Spring(1.0, 800)`**，颜色 `lerp(selected ? F : D, G, ink)`（未选 `CL()` → 选中 `BQ()`）
  - 图标 flourish：选中 **`tween(460 ms, LinearEasing)`**，取消 **Snap**（立即归零）
  - 图标有 5 种字形轮廓动画形态（`M=1..5`）；badge dot 当前恒为关闭
- 可用性（`com.anthropic.claude.app.cw.B`）：OPEN / UNLISTED / CLOSED；激活非 tab 页（如 `settings`）时底栏不高亮任何项（`bg4` 推导见报告 2.2(e)）。
- 宽屏改用侧栏 `d33.g1` + `ww.M`（三变体动画图标）。

### 转场（`f88.l` / `f88.f` / `k02.j.C` / `f5.d9`）
| 类型 | 时长 | 缓动 | 效果 |
|---|---|---|---|
| `Fade`（tab/根页切换） | **300 ms**（默认；`k.G` 兜底也是 300） | `cubic-bezier(0.4, 0, 0.2, 1)` | `alpha = 1 − |p|`，进入 0→1，退出 1→0，**无位移** |
| 特例 Fade | 150 ms | 同上 | `k02.fz.B` |
| `EvenFade` | 300 ms | Linear | alpha 同 Fade |
| `FadeOut` | 300 ms | `cubic-bezier(0.4, 0, 0.2, 1)` | 仅进入侧淡入，退出侧保持不透明 |
| `Push`（子页） | 内容进度 **200 ms**；宿主时钟 **300 ms**（特定开关打开时 200 ms） | 内容进度 `min(t + 0.09, 1)`；宿主 `cubic-bezier(0.4,0,0.2,1)(min(t + 0.10, 1))` | 见下 |
| `Slide` / `SlideUp` | 300 ms | `cubic-bezier(0.4, 0, 0.2, 1)` | `f88.h` case 0 布局修饰符（smali 见 `m_d93_bf4_invoke`） |

**Push 精确公式**（`f88.f.B` + `d93.r2` case 1 + `f5.d9` case 3）：
- 内容进度 `p`：进入 `1 → 0`，退出 `0 → 1`；`tween(200ms, easing = min(t + 0.09, 1))`。
- 归一化位移曲线：`eased(p) = bezier(0.2, 0, 0, 1)(p·2/3) / bezier(0.2, 0, 0, 1)(2/3)`（分母 0.95349；`p=1` 时 ≈ **1.049**，有约 4.9% 微过冲）。
- 位移：`tx = (front ? +1 : −1) × 30 dp × (entering ? eased(p) : 1 − eased(p))`（仅 **±30 dp**），四舍五入到整像素，RTL 取反。
- alpha：`ENTER_FRONT / EXIT_FRONT = 1 − p`；`ENTER_BACK = floor(1 − p)`、`EXIT_BACK = floor(p)`（过渡中不可见）。
- zIndex：front 角色 0，back 角色 −1；取整位移为 0 时有 `scale = 1 + 0.05·p` 的细节层。
- 场景角色（`k78.r.G`）：Push → 旧栈顶 `EXIT_BACK`、新栈顶 `ENTER_FRONT`；Pop → 揭示页 `ENTER_BACK`、被关页 `EXIT_FRONT`。

### 预测性返回（`k80.j/k80.g` 手机；`d43.f3/k80.p` 宽屏）
- 所有 `Animatable` 默认：**`Spring(dampingRatio = 1.0, stiffness = 1500, visibilityThreshold = 0.01f)`**。
- **手机**（`k80.j` 初始：`p<0.05 → B=p,D=0`；否则 `B=1`, `D=lerp(0.4,1,(p−0.05)/0.95)`；commit：`B→1, G→1`；cancel：`B→0, D→0`）：
  - 顶页：`alpha = 1−B`，`scale = 1−0.1B`，`tx = +0.5·width·B`，圆角 `16dp×B`
  - 底页：`alpha = lerp(D, 1, G)`，`scale = lerp(lerp(0.95, 0.9, D), 1, G)`，`tx = lerp(−0.15·width, 0, alpha)`，圆角 `16dp×lerp(D, 0, G)`
  - 圆角：16 dp 可被屏幕物理圆角替换（替换后 `isFixed=true` 不随进度缩放）
- **宽屏/平板**（`d43.f3` 先做 `CubicBezier(0.1,0.1,0,1)` 重映射 + clamp 1；`p` 拖拽时恒 0、提交后 `0→1`；`t` 跟随手势进度、提交落定到 `lerp(cur,1,min(target,1))`；都 `Spring(1.0,1500)`）：
  - 共同 `S = lerp(lerp(1.0, 0.9, p), 1.0, t)`
  - 底页（`k80.p.H`）：`alpha=1`，`scale=S`，`tx = lerp(−0.20·width, 0, t)`，圆角 `shape(lerp(p,0,t))`
  - 顶页（`k80.p.J`）：`scale=S`，`alpha = 1−t`，`tx = lerp(base, +0.20·width, t)`，其中 LEFT 边手势 `base = (w − lerp(1,0.9,p)·w)/2 − p·8dp`，否则 `base=0`；圆角 `shape(p)`
  - 触 Y 视差：`lerp(((touchY − downY)/height) · min(p·3, 1) · (height/20 − 8dp), 0, t)`
  - 圆角：`width ≥ 600dp` 时 `RoundedCornerShape(28dp × progress)`，否则回退 16dp 布局角；背景色规则：深色 `DT()`（宽）/ `DT()` 73%（非宽）；浅色 `D7` 50%（宽）/ 透明（非宽）
- 是否走宽屏规格：`d38.bg` case 12 的布尔谓词 + `d31/c2.java` 提供的 `f88.v.B` 工厂；同一布尔控制 `f88.k.B`（非空时 Push 宿主时长 200 ms）。

## 与当前仓库实现的对应

`personal/main` 上已有相关实现提交（`12931ad9a`、`bbc31afc9`），改动集中在：

| 文件 | 对应报告主题 |
|---|---|
| `app/src/main/java/me/rerere/rikkahub/ui/components/nav/PredictiveBackMotion.kt` | 第 4 节：预测性返回（手机/宽屏公式） |
| `app/src/main/java/me/rerere/rikkahub/ui/components/nav/SmoothLargeTopAppBar.kt` | 报告 6 / v1 第 6 节：大标题连续 morph |
| `app/src/main/java/me/rerere/rikkahub/ui/pages/home/HomePage.kt` | 第 2、3、4 节：tab 内容切换、底部栏接线 |
| `app/src/main/java/me/rerere/rikkahub/ui/pages/home/HomeBottomBar.kt` | 2.5~2.9：底栏视觉与动效 |
| `app/src/main/java/me/rerere/rikkahub/ui/pages/home/HomeTabHistory.kt` | 1.5/1.6：MRU tab 历史与返回语义 |
| `app/src/main/java/me/rerere/rikkahub/RouteActivity.kt` | 3.2：页面转场选择（Fade/Push） |

> 注意：本目录记录的是 **Claude APK 的原始实现**（反向工程结论），不是对 rikkahub 当前实现的描述；对照时可检查上述文件是否与报告数值一致。

## 证据强度与未定项

- **代码/字节码直接验证**：第 1~4 节全部数值与公式、2.1 全部字段、2.2 可用性/过滤、2.6 动画 spec、2.7 紧凑栏、2.2(e) `bg4` 推导（smali）、第 5 节各 tab 入口类与状态机。
- **仍需逐像素确认**：第 5 节各 tab 内容页的行高、卡片圆角、字号等（UI lambda 被 R8 合并，需继续对 `f03.bn.C`、`i41.bt.B`、`c61.g`、`c65.*`、`d65.*`、`h26.k` 下钻）。
- **合理推断/未唯一确定**：bb8 底栏 tab item 是否同时绘制标题文字；`SelectSection` 的 `ShowList` 效果在消费端的具体行为；宽屏预测返回 `p` 在拖拽期恒 0 的时间线（按 `k80.p`/`e1.b`/`b56.f` 代码严格得出，但可能有上层包装额外驱动）。
- 详细证据强度说明见 `REPORT-v2.md` 第 7.4 节。

## 复现分析（本机）

```bash
# 需要本地工具链（不在本仓库）：/home/dev/Documents/Project/claude-reverse
ROOT=/home/dev/Documents/Project/claude-reverse
$ROOT/analysis/rea.sh inspect-android-method "$ROOT/apk/claude.apk" d48.j0 J --overload-index 0 \
    --detail complete --evidence_output evidence/m_d48_j0_J.bundle.json

# 反编译产物（未入库，体积大）：
#   $ROOT/work/jadx_out/sources   （58,744 个 Java 文件）
#   $ROOT/work/smali_out          （smali，用于回查 JADX 失败的方法）
#   $ROOT/work/apktool_out        （资源与 strings.xml）
# 脚本见 scripts/（默认 ROOT 指向本地 claude-reverse；迁移时改脚本头部 ROOT 即可）
```
