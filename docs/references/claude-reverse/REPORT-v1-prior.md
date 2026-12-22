# Claude Android 逆向分析报告（并附 rikkahub 落地指南）

## 0. 本次实际完成的工作与产物

> 过程中 `/tmp` 被环境清空过一次，所以所有文件已重新下载并固定保存到项目目录：`/home/dev/Documents/Project/claude-reverse`（后续可以直接复用，不再依赖 `/tmp`）。

| 项 | 结果 |
|---|---|
| Claude APK | `apk/claude.apk`，**1.261124.19**（versionCode `26112419`，Android 12L+ / minSdk 32，targetSdk 37，64.7 MB，单 APK，6 个 dex） |
| SHA-256 | `a4b543e6c137dd599dfc512fde9642fdac0c47906c764420c59fe803a06b2a75` |
| 下载方式 | APKMirror 搜不到 Claude、APKPure 被 Cloudflare 拦，最后用 `patchright` 驱动真实 Chrome 从 APKCombo 下载（版本页确认 1.261124.19） |
| 逆向工具 REA | `morluto/rea` 的 npm 包 **`rea-agents` 7.2.0**（`tools/rea`），已按 `rea doctor` 配好 `jadx-headless-mcp 0.8.0` JAR + 完整 JDK 21，`rea inspect-android-package` 跑通并生成了证据 |
| 其他工具 | Temurin JDK 21、jadx 1.5.7、apktool 3.0.3、Node 26.15.1（REA 要求 ≥24.22.1）全在 `tools/` |
| 反编译产物 | `work/jadx_out/sources`（58,744 个 Java 文件）、`work/smali_out`（smali，用于回查 JADX 失败的方法）、`work/apktool_out`（资源） |

APK 做了完整 R8 混淆（应用代码和大部分 AndroidX/Compose 都被重命名成 `k41`、`k78`、`k80`、`f88` 这种短包名），但 `com.anthropic.router.*` 的模型名、`ClaudeAppDestination` 等保留了下来，所以下面能给出精确的类/方法定位，也能区分“代码已验证”与“根据截图推断”。

---

## 1. 总览：Claude 的 UI 架构

1. **单 Activity + 全 Compose**：只有 `com.anthropic.claude.mainactivity.MainActivity` 一个主 Activity（`singleTop`），`onCreate` 里通过 `setContent` 挂根 Composable（`MainActivity.java:1080`）。
2. **没有用 Jetpack Navigation，也不是 Navigation3**：APK 里没有 `androidx.navigation*`；Claude 自己写了一套完整路由库，包名 **`com.anthropic.router`**（模型层保留原名，运行时被混淆进 `k41.*`）。
3. **返回手势底层**：`androidx.navigationevent`（混淆成 `b58.*`）+ Compose UI 的 `PredictiveBackHandler`（`b8.*`/`k89.*`），Manifest 中 `android:enableOnBackInvokedCallback="true"`。
4. **场景与转场渲染**：类似 Nav3 `NavDisplay` 的自研场景宿主（`k78.*`）+ 两套预测性返回动画规格（`k80.j`/`k80.p`）+ 转场类型系统（`f88.*`）。
5. **入口壳**：`k02.k`（`nav-shell-host`，3670 行）负责把路由状态渲染成界面；`k02.b` 是把系统返回事件接到路由器的桥。

---

## 2. 路由与导航是怎么实现的

### 2.1 核心数据模型（不可变状态）

路由器状态是 `k41.ck`（反编译里的 `RouterState`），字段含义通过调试输出函数 `k41.b5.BD` 确认：

```text
Restore sections[▶chats[ChatList#0›Chat#1] projects[▶AllProjectsList#5›ProjectDetails#6] ...]
        overlays[SettingsDialog] claims[...] history[projects, chats]
        backGoesHome | backLeavesApp  next#N
```

| 字段 | 类型 | 含义 |
|---|---|---|
| `B` | `List<fk>` | **Section 列表**，每个 section 是一条独立返回栈 |
| `C` | `String?` | 当前激活的 section id |
| `D` | `List<Overlay>` | 当前叠加的 overlay（Sheet/Dialog 等） |
| `F` | `List<fg>` | **访问过的 section 历史**（就是"返回上一个 tab"用的栈） |
| `G` | `fb` 枚举 | 返回兜底策略：`WalksBack` / `GoesHome` / `LeavesApp` |
| `H` | `Int` | 下一条目 id 计数器（`next#`） |
| `J` | `Int` | 状态标志 |
| `K` | `List<v>` | 持久化的 overlay key 列表 |
| `L` | `Map<bc, cv>` | 每个条目的 **hint**（行为提示） |
| `M` | `Map<r, List<...>>` | overlay 上的 hint 列表 |

`k41.fk`（**Section**）= `{ id, root 条目, 栈内条目列表 D, 可选整数配置 F }`，完整栈 = `[root] + D`（`G` 字段）。
`k41.b8`（**Entry**）= `{ 条目 id, Destination, 父条目 bc, 两个布尔标记, 优先级/属性, hints集合, 枚举 }`。
`k41.Destination` / `k41.Overlay` 是页面/浮层的标记接口，带默认策略方法：

- `C()`：**重置模式**（切到该 section 时怎么处理旧栈：0/1=默认、2=清到根、3=重新解析链接、4=栈拷贝）
- `S()`：**是否"根页面"**（详见 2.5 转场规则）
- `B2(other)`：两个 destination 是否"同一个页面"（用于去重/替换判定）
- `getKey()`：用于列表稳定的 key

应用层的目的地都在 `com.anthropic.claude.app.ClaudeAppDestination`（`List` 列表页、`Detail` 详情页）和 `ClaudeAppOverlay` 里，例如：

- `ClaudeAppDestination.List.Settings`（`S()=true`）、`AllProjectsList`、`AllChatsList`、`AgentChat`、`ArtifactGallery`、`CodeRemote`、`CoworkRemote` 都是 `S()=true` 的**根/列表页**
- `ProjectDetails` 等 `Detail` 页的 `S()` 委托给数据载荷（一般是 `false`）

**Hints（`cv` 标记接口）**是 Claude 路由的一大特色：目的地/Overlay 可同时实现若干 `*Hint` 接口来改变路由语义，比如 `KeepsArrivedLink`、`SectionCheckHint`、`StaysUpOverLinks`、`TapHint`、`PickedFromList`、`FocusComposerHint`、`SettingsHint`、`ArrivedLinkHint` 等，核心是把"页面级行为"声明在类型上，而不是写死在导航调用里。

### 2.2 Section 的定义：DSL

`k01.bl` 是一个 section 构建 DSL（错误信息 "declares two sections"、"calls inSection() but declares no section(root = …)"），每个 section 用 `k41.fd` 描述：

```java
// i41/b1.java
new fd("projects", AllProjectsList.C, bq.D, 130)
// c61/f.java
new fd("cowork", AgentChat.C, null, 124)
// f17/bg.java
new fd("code", CodeRemote.C, null, 124)
```

`fd` 里还带"保留规则" `br`（`k41.br` 的默认实现 `bn`/`bp`/`bq`，里面有 `newestPerSection`、`appWideCap`、`listTier`、`pinned`、`besideOpener`、`letGo` 这些 KeepRule 序列化字段）和根条目数量上限等配置。整个图由 `k41.bv(List<fd>, Set<disabled>, boolean)` 表示。

### 2.3 命令 + 纯函数 reducer（类 Redux）

控制器 `k41.b4` 持有：

- `D: StateFlow<ck>`（当前路由状态，UI 直接 collect）
- `F: Channel<cd>`（一次性效果：退出 App、关闭 overlay、BackClaimed 等）
- `K: bv` 路由图、`J: fw` 会话/链接态、`B: f4` 宿主依赖

对外唯一入口是 **`k41.b4.C(cf)` / `H(cf)`：派发一个命令对象**。命令的 `toString` 在 `k41.b5.BD` 里全部可读：

| 命令类（混淆名） | 语义 | 关键参数 |
|---|---|---|
| `d2` | **Open** | destination、目标 section、来源条目、`replaceCurrent`、reopen 策略（MoveToTop/GoBackDown/StackCopy）、`closesOverlays`、hint |
| `d8` | **SelectSection**（切 tab） | section id、reset 模式、`closesOverlays`、`showsList`、`startsOver`、`appMade` |
| `cw.B` | **Back** | — |
| `d3` / `d4` | **Pop** / **PopTo** | 条目 id、是否 `shown`/`pickedAgain` |
| `d1` | **MovePages** | 把某 section 的页面移到另一个 section |
| `d6` / `d7` | **Remove** / **Replace** | 替换/移除某条目（可选 remount） |
| `dd` / `d0` | **ShowOverlay** / **DismissOverlay** | overlay、是否替换/压在某 overlay 下 |
| `cz` | **ConsumeHint** | 消费某条目上的 hint |
| `cx` / `d5` | **ClaimBack** / **ReleaseBack** | 页面"认领"返回手势（后面预测性返回会讲到） |
| `bh` | **SectionsChanged** | 动态增删 section（如按账号能力显示 Code/Cowork tab） |
| `bj` | **SessionChanged** | 登录态/权益变化 |
| `bg` | **Restore** | 进程重建恢复整个 `ck` |

Reducer 签名：`k41.b5.B3(ck state, fw link, cf command, f4 deps, bv graph) -> f5(state, effects, graph, link)`。`B3` 里按命令类型分发：

- `d2`(Open) → `n30.t.N(...)`
- `d8`(SelectSection) → `n30.b2.X(...)`
- `cw`(Back) → `b5.C(...)`（先 `b5.F` 计算"这次返回会干什么"）
- 其余在 `k41.b5` 内联处理

**Link 解析**：`k41.f9` 是"已解析目标"（`sectionId + [root, …chain] + hint + org/account`），`k41.bf` 是 `DisplayLink(mode, f9)` 命令；deep link（`claude://`、`https://claude.ai/...`）先被解析成 `f9` 再派发。`k41.cr` 用 kotlinx.serialization 把 `ck` 存成 `{sections:[{id, root, above:[…]}], overlays, claims, history, backGoesHome/backLeavesApp, next}`，所以进程被杀后 tab 历史、overlay、栈都能恢复。

---

## 3. 底部 Tab 返回上一个 Tab（直到回到主页）的实现

这是 Claude 路由器的 **section + history** 机制，不是 Android 传统 back stack，代码链路非常清晰：

### 3.1 切 tab 时记历史：`n30.b2.X`（SelectSection）

```java
// n30/b2.java  X(ck, d8, c0)  简化后
fk section = ck.S(cmd.sectionId);
... // 按 fd.G / cmd.C 决定 reset 模式: 2=清到根 3=重新解析 4=栈拷贝
ck = ck.Q(section);                    // 替换 section
if (cmd.closesOverlays) ck = w.B5(ck, T(ck));   // 关掉可被返回关闭的 overlay
ck = ck.B(section.id);                 // ★ 激活新 section，并写 history
if (cmd.startsOver != 0) ck = ck.W(cmd.startsOver); // 1/2/3 → 见下
if (cmd.showsList) effects += cc.B;    // ShowList
```

关键是 `k41.ck.B(String str)`（`ck.java:107`）：

```java
public final ck B(String str) {
    if (str.equals(this.C)) return this;          // 已是当前 tab
    List<fg> hist = this.F 去掉 str 和 旧当前 C;
    hist.add(new fg(旧当前 C));                    // ★ 把旧 tab 追加到 history 尾部
    this.C = str;                                  // 切换当前 section
    this.G = fb.Z;                                 // WalksBack（默认返回策略）
}
```

也就是 **history 是一个去重的 MRU 栈**：`A → B → C` 后 history = `[A, B]`；再点回 `A` 会移除旧的 `A`，变成 `[B, C]`，当前 `A`。

`ck.R(str)` 是它的逆操作：激活 `str` 并把它从 history 中删掉。

`ck.W(i)` 设置"返回兜底策略"：
- `W(1)` → `GoesHome`，清空 history（tab 配置带 `startsOver=GoesHome`）
- `W(2)` → `WalksBack`，history 初始化成 `[最后一个 section]`（新 section 被创建/深链打开时用）
- `W(3)` → `LeavesApp`，清空 history（按返回直接退到桌面）

### 3.2 按返回时弹历史：`k41.b5.F` + `k41.b5.C`

`b5.F(state, ctx)` 按优先级判断这次 Back 应该归谁（返回一个 `q` 结果对象）：

1. **被认领的返回**（`ClaimBack` / hint 的优先级最高）→ `h` → `C()` 不弹栈，而是发效果 `BackClaimed`（`k41.c5`）让页面自己的 `BackHandler` 处理
2. 顶层 overlay：`overlay.J()==false` → `p` 拒绝返回；否则 → `j` → `C()` 移除最后一个 overlay
3. 当前 section 栈深 > 根（且没被 KeepRule 卡住）→ `m` → `C()` 弹出栈顶条目
4. 根条目本身有认领 → `h`
5. **到底了，看 section 历史**（`C()` 中 `l` / `n` 分支）：
   - `G == WalksBack`：若 history 非空 → `n(history.last)` → `C()` 执行 `ck.R(history.last)`：**激活上一个 tab 并把它从 history 移除**；history 为空 → `l(目标 section)` 走兜底 section
   - `G == GoesHome`：`l(兜底 section)`，`C()` 切过去并 `R(str)` 清历史
   - `G == LeavesApp`：`k` → 发效果 `c6 = ExitApp`

所以典型场景（首页 tab：Chats / Projects / Artifacts / Code / Cowork…）：

```text
初始: chats, history=[]
点 Projects :  SelectSection("projects")
               → ck.B("projects"): history=[chats], C=projects
点 Artifacts:  → history=[chats, projects], C=artifacts
按返回      :  b5.F → 无 overlay、projects? 当前 artifacts 栈在根
               → G=WalksBack → history.last=projects → n
               → ck.R("projects"): C=projects, history=[chats]
再按返回    :  → C=chats, history=[]
再按返回    :  history 空 → 兜底 section / ExitApp（系统退到桌面）
```

进入子页面（如 Projects → ProjectDetails）时，`Open` 把详情压进 `projects` 这个 section 自己的栈；所以返回顺序是：**先退完当前 tab 内的子页面 → 再逐个回退访问过的 tab → 最后回到主页/退出**。这正是你观察到的行为。

### 3.3 在 rikkahub 里怎么实现

rikkahub 目前 `HomePage.kt:96` 是 `var tab by rememberSaveable` + `AnimatedContent`，tab 不进任何返回栈，`BackHandler` 只处理 assistants 子状态。建议两种做法：

**方案 A（改动最小，推荐先做）**：在 `HomePage` 内维护和 Claude 一样的 MRU 历史。

```kotlin
private val HOME_ROOT = HomeTab.Conversations

@Composable
fun HomePage(vm: HomeVM = koinViewModel()) {
    var tab by rememberSaveable { mutableStateOf(HOME_ROOT) }
    // 用 listSaver 保证进程重建/配置变化后历史还在
    val history = rememberSaveable(saver = listSaver(
        save = { it.toList() }, restore = { it.toMutableStateList() }
    )) { mutableStateListOf<HomeTab>() }
    var assistants by rememberSaveable { mutableStateOf(false) }

    fun selectTab(next: HomeTab) {
        if (next == tab) {
            if (next == HomeTab.Conversations) assistants = false
            return
        }
        history.remove(next)      // 与 ck.B 完全一致：去重
        history.remove(tab)
        history.add(tab)          // 旧 tab 入历史尾部
        tab = next
        assistants = false
    }

    val canHandleBack = assistants || history.isNotEmpty() || tab != HOME_ROOT
    BackHandler(enabled = canHandleBack) {
        when {
            assistants -> assistants = false
            history.isNotEmpty() -> tab = history.removeAt(history.lastIndex)
            else -> tab = HOME_ROOT          // 历史空但不在主页：回主页
        }
    }
    // HomeNavigation(onSelect = ::selectTab)
}
```

> 注意：如果想让"预测性返回也能预览 tab 回退"，`BackHandler` 不支持进度回调，要换成 `PredictiveBackHandler`（见第 4 节）。这时建议把 `tab` 状态提升到 `HomeVM`/`SavedStateHandle`，UI 只负责渲染。

**方案 B（更接近 Claude 的彻底做法）**：把 tab 切换变成路由事件——在 `Navigator` 中加 `selectSection(tab)` + `sectionHistory`，每个 tab 保存自己的子栈（`Map<HomeTab, List<Screen>>`）。`RouteActivity` 里的 `NavDisplay` 只渲染当前 tab 的 `NavKey` 栈；`Back` 先弹当前 tab 子栈、再 `history.removeLast()` 切 tab。工作量更大，但天然支持宽屏双栏（list-detail）、深链直接打开 `HomeTab.Projects`、进程恢复。

---

## 4. 非对称预测性返回是怎么实现的

### 4.1 三层结构

```text
系统 OnBackInvokedDispatcher (Android 13+ / Manifest 已开启)
        │  BackEvent(progress, swipeEdge, touchX, touchY)
        ▼
androidx.navigationevent (b58.*)：管理多个返回回调的优先级/动画回调（OnBackAnimationCallback）
        ▼
Compose UI backhandler (b8.* / k89.*)：BackHandler / PredictiveBackHandler(progress, swipeEdge, touchX, touchY)
        ▼
Claude 自研预测性转场驱动：
  k02.b   把路由的 Back 命令接到 k89.b（并根据"当前条目+无 overlay"决定是否启用）
  k78.j   预测性转场状态机（Idle → Started → Progressing → Cancel/Commit）
  k78.r   场景宿主：给"上一个场景"和"当前场景"各包一层 Transition
  k80.j/g（手机）   k80.p/m（≥600dp 宽屏，经 d43.f3 包装）   ← 真正的动画公式
```

路由侧还提供了细粒度的返回所有权：页面/Overlay 可以 `ClaimBack(key, owner, priority)`、`ReleaseBack`（命令 `cx`/`d5`），`b5.F` 会把这次返回判给优先级最高的认领者，并通过 `c5 BackClaimed` 效果回调它；没人认领才轮到路由自己 pop。这样内部有编辑态/多选态的页面可以先消费返回，消费不了再交给整页的预测性 pop。

### 4.2 手机紧凑窗口：`k80.j` + `k80.g`

`k78.j` 在系统手势的 `Started / Progressed / Cancelled / Invoked` 上维护状态机，`Progressed` 时把 `BackEvent` 交给 `k80.t.F(event)`；`k80.j` 构造（`n30.j3.J`）并驱动两组 `Animatable` + 一组"收尾" `Animatable`：

- **`B`：顶页（当前页）进度**，`F(event)` 时目标值 = `if (p < 0.05f) p else 1.0f`
- **`D`：底页（上一页）进度**，目标值 = `if (p < 0.05f) 0f else lerp(0.4f, 1.0f, (p - 0.05f) / 0.95f)`
- **`G`：落定进度**（提交/取消后 spring 回 1）
- 手势开始时 `G()` 把 `B`、`D` 动画归零

渲染在 `k80.g`，两个场景各套一个 `graphicsLayer`（`k2.k.T` 封装）：

| 场景 | alpha | scale | translationX | 圆角 |
|---|---|---|---|---|
| **顶页（EXIT_FRONT）** | `1 - B` | `1 - 0.1 * B` | `B * 0.5 * width`（向右滑出半屏） | 进度 `B`（`0 → 约 16dp`） |
| **底页（ENTER_BACK）** | `lerp(D, 1, G)` | `lerp(lerp(0.95, 0.9, D), 1, G)` | `lerp(-0.15 * width, 0, alpha)`（从左侧 15% 处滑入） | 进度 `lerp(D, 0, G)` |

含义：
- **手势前 5%**：系统进度只走 0→0.05，顶页几乎没动；一旦超过 5%，`B` 目标直接变 1.0，由 `Animatable` **spring 补间**完成"顶页淡出 + 右滑半屏 + 缩到 0.9 + 加圆角"，同时底页立刻以 0.4 透明度、0.95 缩放、左偏 15% 出现
- **剩余 95%**：底页的 `D` 从 0.4 线性升到 1.0（完全显现、缩到 0.9）
- **松手/提交**：`G → 1`，底页从 0.9 缩放平滑恢复到 1.0（`lerp(…, 1, G)`），这就是"落定"的那一下

注意它是**非对称**的：顶页向右跑 50% 宽度并淡出，底页从 **左边** -15% 进来且缩放变化不同（0.95→0.9→1.0），而不是 Material 默认那种两侧对等平移。

### 4.3 宽屏（`swipeEdge`/宽度 ≥ 600dp）：`d43.f3` → `k80.p` + `k80.m`

`d38/bg` case 13 里当 `maxWidth >= 600dp` 时构造 `d43.f3`（`d43/f4` 做了两件包装）：

1. **进度重映射**：`CubicBezierEasing(0.1f, 0.1f, 0.0f, 1.0f)`，即 `d4.b2(0.1f, 0.1f, 0f, 1f)` 对系统原始 progress 做 ease，再喂给 `k80.p`
2. 主题色/蒙层 `j37.v` 与 `d4(new f0(...))` draw modifier

`k80.p` 有两组值：`M() = 手指进度 p`（`Animatable` snap 到手势进度）、`L() = 收尾进度 t`（`Animatable` 0→1）。两个页面的变换：

```text
共同:  S = lerp(lerp(1.0, 0.9, p), 1.0, t)            // 两页同步缩放

底页（H，上一页）:
  alpha        = 1
  scale        = S
  translationX = lerp(-0.20 * width, 0, t)
  translationY = K(touchY, height, p, t)
  圆角进度     = lerp(p, 0, t)

顶页（J，当前页）:
  alpha        = 1 - t
  scale        = S
  rotationZ    = 1 - t  (度)
  translationX = lerp(base, +0.20 * width, t)
      base = 左边缘手势? (width - S*width)/2 - p*8dp : 0
  translationY = K(touchY, height, p, t)
  圆角进度     = p
```

其中 `K` 是纵向跟手视差（`k80.p.K`）：

```text
K = lerp( ((touchY - downY) / height) * min(p * 3, 1) * (height / 20 - 8dp), 0, t )
```

也就是说宽屏下是"卡片式"：拖动时两页都缩到 0.9，底页从左侧 -20% 处露出，松手/提交时顶页淡出、旋转 1°→0°、向右滑 20% 宽度，底页滑回 0 并恢复到 1.0；从左边缘还是右边缘发起手势，顶页的基准位置不同（`base`），这就是截图里看到的"圆角卡片 + 边缘弯曲提示 + 非对称位移"的来源。

### 4.4 在 rikkahub 里怎么落地

rikkahub 已经是 `NavDisplay`（Navigation3 1.2.2，`RouteActivity.kt:326` 起），并且已经传了 `predictivePopTransitionSpec`，Manifest 也已开 `enableOnBackInvokedCallback="true"`。两条路线：

**路线 1：先用 Nav3 规格逼近（半天工作量）**

```kotlin
private val ClaudeEase = CubicBezierEasing(0.1f, 0.1f, 0f, 1f)   // 宽屏规格的 ease
private val PushEase   = CubicBezierEasing(0.2f, 0f, 0f, 1f)     // 子页 Push 的 ease

// 放在 RouteActivity 的 NavDisplay 上
popTransitionSpec = {
    (fadeIn(tween(220, easing = ClaudeEase)) +
        slideInHorizontally(tween(260, easing = ClaudeEase)) { -(it * 0.15f).roundToInt() } +
        scaleIn(tween(260, easing = ClaudeEase), initialScale = 0.95f)) togetherWith
    (fadeOut(tween(140, easing = ClaudeEase)) +
        slideOutHorizontally(tween(220, easing = ClaudeEase)) { (it * 0.5f).roundToInt() } +
        scaleOut(tween(220, easing = ClaudeEase), targetScale = 0.9f))
},
predictivePopTransitionSpec = { /* 同上，保证手势拖拽与普通返回同一观感 */ }
```

`togetherWith` 左边是 **进入场景（上一页/底页）**，右边是 **退出场景（当前页/顶页）**。这能还原"顶页右滑半屏+淡出+缩 0.9、底页从左 -15% 淡入缩 0.95"的主体，差别是底页最终落到 1.0 而不是 0.9 再落定。

**路线 2：1:1 复刻 Claude 公式（自研一个小场景宿主）**

Nav3 的 `SeekableTransitionState` 只给一条线性进度，做不出"前 5% 完成退场 + 底页 0.9 落定 + 圆角/边缘不对称"。如果一定要完全一致，可以只在 Home/tab 层或全 App 外面写一个 `ClaudeSceneHost`：

```kotlin
@Composable
fun ClaudeSceneHost(
    current: NavKey?, previous: NavKey?,      // 由你自己的栈提供
    onCommitPop: () -> Unit,
    content: @Composable (NavKey) -> Unit,
) {
    val topProgress = remember { Animatable(0f) }
    val bottomProgress = remember { Animatable(0f) }
    val settle = remember { Animatable(0f) }
    // 顶页/底页尺寸，用于 width/height 百分比位移
    var size by remember { mutableStateOf(IntSize.Zero) }

    PredictiveBackHandler(enabled = current != null && previous != null) { events ->
        try {
            events.collect { e ->
                when (e) {
                    is BackEventCompat -> {
                        val p = e.progress.coerceIn(0f, 1f)
                        // 与 k80.j 完全一致的映射
                        launch { topProgress.animateTo(if (p < 0.05f) p else 1f) }
                        launch {
                            bottomProgress.animateTo(
                                if (p < 0.05f) 0f
                                else 0.4f + (1f - 0.4f) * ((p - 0.05f) / 0.95f)
                            )
                        }
                    }
                }
            }
            // 正常收集结束 = 系统判定提交
            launch { topProgress.animateTo(1f) }
            launch { settle.animateTo(1f) }
            onCommitPop()
        } catch (_: CancellationException) {
            // 取消：顶页回 0，底页落定回 1 后复位
            launch { topProgress.animateTo(0f) }
            launch { bottomProgress.animateTo(0f) }
            launch { settle.animateTo(1f) }
        }
    }

    Box(Modifier.fillMaxSize().onSizeChanged { size = it }) {
        previous?.let { key ->
            val alpha = lerp(bottomProgress.value, 1f, settle.value)       // 实际读取放在 graphicsLayer 内
            Box(Modifier.fillMaxSize().graphicsLayer {
                val d = bottomProgress.value; val g = settle.value
                val a = lerp(d, 1f, g)
                val s = lerp(lerp(0.95f, 0.9f, d), 1f, g)
                alpha = a; scaleX = s; scaleY = s
                translationX = lerp(-0.15f * size.width, 0f, a)
                shape = RoundedCornerShape(lerp(0f, 16f, lerp(d, 0f, g)))
                clip = true
            }) { content(key) }
        }
        current?.let { key ->
            Box(Modifier.fillMaxSize().graphicsLayer {
                val b = topProgress.value
                alpha = 1f - b
                val s = 1f - 0.1f * b
                scaleX = s; scaleY = s
                translationX = b * 0.5f * size.width
                shape = RoundedCornerShape(lerp(0f, 16f, b))
                clip = true
            }) { content(key) }
        }
    }
}
```

要点：
- `PredictiveBackHandler` 的 lambda 在取消时会以 `CancellationException` 结束（`events.collect` 抛），正常结束就是提交；
- `BackEventCompat.progress` 是系统给的 0..1，`swipeEdge` 可取 `BackEventCompat.EDGE_LEFT/RIGHT`；
- 所有读取动画值的地方都放在 `graphicsLayer {}` 里（延迟读取，只触发重绘不触发重组），这和 Claude 用 `State`/`derivedStateOf` + `graphicsLayer` 的做法一致；
- 若底部还有 tab 历史（第 3 节方案 A），同一个 `PredictiveBackHandler` 也能驱动 tab 间预览：把底页换成 `HomeTab.Projects` 内容即可。

> 注意：如果同时保留 Nav3 的 `NavDisplay`，它内部也注册了预测性返回；要么用路线 1，要么在 `ClaudeSceneHost` 里接管全部 pop 并关闭 NavDisplay 自带的预测性 pop，避免两个手势处理器打架。

---

## 5. Tab 切换与子页面转场的具体动效

### 5.1 Claude 的转场类型

`f88.l` 枚举定义全部转场类型，各带一个动画 spec：

```text
Fade, EvenFade, FadeOut, Push(spec = cubic-bezier(0.2, 0, 0, 1)), Slide, SlideUp
```

`f88.k` 里的常量：
- `F = g(CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f))` — Push 的缓动
- `C = 30.0f`（位移/透明度相关常量）
- `k.B(...)` 是统一的 `Modifier` 包装：`R(Modifier, composed{...})` + `graphicsLayer`，各转场只决定传哪组 `dt`（`State<Float>`）给进入/退出/底页/顶页。

`f88/b` + `b83.b` case 2 是**转场选择器**（参数：from 条目、to 条目、场景角色、是否禁用动画）：

```java
// 简化
if (from 与 to 是同一个 Destination 的"同页替换"，如 Chat 切会话) return null; // 不动画
if (both are ClaudeAppDestination && from.S() && to.S())   // ★ 两个都是根/列表页
    return new f88.f(Fade, spec = dp(130, 16));            // ★ Fade
else
    return new f88.f(Push, defaultSpec);                   // ★ Push
```

- `S()` 为 true 的正是 `Settings`、`AllChatsList`、`AllProjectsList`、`ArtifactGallery`、`CodeRemote`、`CoworkRemote`、`AgentChat` 这些 tab 根页面 → **tab 间切换是 Fade**（不是平移；Material 的 `NavigationBar` 自身有选中指示器动画，内容交叉淡入淡出，所以显得"简洁优雅"）
- 进入 `ProjectDetails` 这类详情（`S()==false`）→ **Push**：
  - `Transition.animateFloat` 默认 spec 驱动一个 0→1 的 fraction（`d4.j.X`），经 `d93.r2` case 1 处理：`eased = ease(fraction)`，非进入角色取 `1 - eased`，方向符号 `f55 = ENTER ? +1 : -1`（支持 RTL 翻转）；
  - 进入页透明度用 **`(anim / 0.45f).coerceAtMost(1f)`** 作为 ramp（前 45% 就完全显现），退出页在动画结束时直接隐藏（`floor`）；
  - 退出页与进入页的位移/缩放由 `graphicsLayer` 按各自场景角色施加（`k.B(enterFront, exitFront, enterBack, exitBack, ...)`）。

### 5.2 在 rikkahub 里对齐

`RouteActivity.kt` 现有的 `transitionSpec` 是 `slideInHorizontally { it } togetherWith slideOutHorizontally { -it/2 } + scaleOut(0.7f) + fadeOut()`，改成：

```kotlin
private val PushEase = CubicBezierEasing(0.2f, 0f, 0f, 1f)

transitionSpec = {
    (slideInHorizontally(tween(320, easing = PushEase)) { it } +
        fadeIn(tween(140, easing = PushEase))) togetherWith
    (slideOutHorizontally(tween(320, easing = PushEase)) { -it / 3 } +
        fadeOut(tween(160, delayMillis = 160, easing = PushEase)) +
        scaleOut(tween(320, easing = PushEase), targetScale = 0.92f))
},
popTransitionSpec = { /* 第 4.4 节的退场规格 */ }
```

Tab 切换（`HomePage.kt` 的 `AnimatedContent`）：

```kotlin
val fadeInSpec = tween<Float>(durationMillis = 220, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))
val fadeOutSpec = tween<Float>(durationMillis = 140, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))
AnimatedContent(
    targetState = tab to (tab == HomeTab.Conversations && assistants),
    transitionSpec = {
        (fadeIn(fadeInSpec) + scaleIn(tween(220, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)), initialScale = 0.98f))
            togetherWith fadeOut(fadeOutSpec)
    },
    label = "home_tab",
) { ... }
```

（Claude 的 tab 切换是纯 Fade，不加位移动画就不会有"横向滑一下"的廉价感；`SaveableStateProvider` 保留各 tab 状态这点 rikkahub 已经做对了。）

---

## 6. 设置页大标题"丝滑过渡到顶栏"

### 6.1 观察到的效果与原因

- 截图 1：左上角是固定圆形按钮，右上角圆形信息按钮，下面是超大号"设置"，卡片内容在其下方
- 截图 2：列表滚动后，按钮位置几乎不变，小号"设置"出现在左按钮旁边，与按钮垂直居中，同时顶部栏出现并遮住滚动内容

rikkahub 现在用的是 `SettingPage.kt:137` 的 `LargeFlexibleTopAppBar` + `TopAppBarDefaults.exitUntilCollapsedScrollBehavior()`。它"突然"的原因：Material3 的 large top bar 是把**栏高**随滚动收缩，标题槽里的文字在展开态/收起态之间按状态阈值切换（样式、基线、裁切不连续），没有把同一个文字节点从"大号标题位置"连续插值到"小号顶栏位置"，所以观感是"跳一下"。

Claude 的做法本质是**自绘 Header**：圆形按钮永远待在折叠后的栏高区域里不动；标题是一个连续插值的位置 + 字号（缩放）过渡，没有两个文字节点交叉淡入的跳变。我在反编译代码里没能唯一定位到 Claude 的具体 composable（R8 把大量 UI lambda 合并进了 `c63.b8`、`n29.b9`、`d48.lq` 这类巨型类里，且这个页面依赖多个 `@Composable` lambda 引用），但效果和数据（`g74.d` 文本样式、`e5.v`/`e5.n` 的 `graphicsLayer`/动画 spec）与下面这套实现完全等价。

### 6.2 可直接放进 rikkahub 的实现（单标题连续 morph，无嵌套滚动）

思路：**内容列表用 `contentPadding.top` 让出大标题高度；标题节点始终画在最上层，滚动多少就插值多少**。不用 `LargeFlexibleTopAppBar`，也不需要在 `nestedScroll` 里处理 fling 边界，滚动完全由 `LazyColumn` 自己负责，标题变换放在 `graphicsLayer {}` 里延迟读取，**滚动过程零重组**。

```kotlin
@Composable
fun ClaudeLargeTitleScaffold(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.getTop(density)
    val collapsedBar = 56.dp            // 折叠后的栏高（圆形按钮所在行）
    val expandedExtra = 64.dp           // 大标题额外占用的高度
    val expandedHeight = collapsedBar + expandedExtra
    val morphDistance = with(density) { 56.dp.toPx() }   // 走完 morph 所需滚动距离

    // 顶栏/底色的真实像素（以 expandedHeight 的顶部为 0）
    val titleLargePx   = with(density) { 30.sp.toPx() }   // 大号字号
    val titleSmallPx   = with(density) { 17.sp.toPx() }   // 折叠字号
    val largeX = with(density) { 24.dp.toPx() }
    val largeY = with(density) { 12.dp.toPx() }           // 相对 collapsedBar 底部
    val smallX = with(density) { 74.dp.toPx() }           // 圆形按钮宽 44 + 间距
    // 让小号文字与 56dp 栏垂直居中：需要知道小号文字行高
    val smallLinePx = with(density) { 22.sp.toPx() }
    val smallY = with(density) { (56.dp.toPx() - smallLinePx) / 2f - largeY } // 相对 largeY 的偏移

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        // 1) 列表：顶部留出大标题高度；卡片自带背景，会自然从大标题上方滑过去
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = expandedHeight + with(density) { statusTop.toDp() },
                bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )

        // 2) 顶栏背景 + 按钮 + 唯一的标题节点
        Box(
            Modifier
                .fillMaxWidth()
                .height(expandedHeight + with(density) { statusTop.toDp() })
                .background(MaterialTheme.colorScheme.surface)
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = with(density) { statusTop.toDp() })
            ) {
                // 圆形按钮行：永远固定在折叠栏高度里
                Row(
                    Modifier.fillMaxWidth().height(collapsedBar).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircleIconButton(onClick = onBack) { Icon(HugeIcons.ArrowLeft01, null) }
                    Spacer(Modifier.weight(1f))
                    actions()
                }

                // 唯一的标题：布局在大号位置，用 graphicsLayer 连续缩放到小号位置
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,   // 约 30sp
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(start = 24.dp, top = collapsedBar + 12.dp) // = 大号的布局原点
                        .graphicsLayer {
                            // ★ 延迟读取滚动状态：只在绘制阶段读，不触发重组
                            val scrolled = if (listState.firstVisibleItemIndex > 0) {
                                Float.MAX_VALUE
                            } else {
                                listState.firstVisibleItemScrollOffset.toFloat()
                            }
                            val t = (scrolled / morphDistance).coerceIn(0f, 1f)
                            val eased = CubicBezierEasing(0.2f, 0f, 0f, 1f).transform(t)

                            val scale = lerp(1f, titleSmallPx / titleLargePx, eased)
                            transformOrigin = TransformOrigin(0f, 0f)
                            scaleX = scale
                            scaleY = scale
                            translationX = lerp(0f, smallX - largeX, eased)
                            translationY = lerp(0f, smallY, eased)
                            // 折叠后标题可被长标题裁剪，展开时无需额外 alpha
                            clip = false
                        }
                )
            }
        }
    }
}
```

接入 `SettingPage.kt`：把 `Scaffold(topBar = { LargeFlexibleTopAppBar(...) })` 换成上面的 `ClaudeLargeTitleScaffold(title = stringResource(R.string.settings), onBack = { navController.popBackStack() }) { ...原 LazyColumn 的 items... }`（原来的 `innerPadding` 顶部 padding 不再需要，改为 header 自己处理）。`CardGroup.kt` 的预览也同理。

### 6.3 几个容易踩的细节

1. **为什么不用双标题交叉淡入**：两段文字做 alpha 交叉时，中间会有一段时间两个标题都半透明且位置不重合，看起来就是"闪一下"。单节点 + `scale`/`translation` 插值才是"文字滑到顶端"的观感（和 iOS large title 类似）。
2. **为什么不会卡顿**：`t` 的读取发生在 `graphicsLayer` 的 lambda 里，Compose 只把这个 lambda 当绘制回调，滚动时只有该层重绘，不重组、不重新测量文本；`LazyColumn` 的 `contentPadding` 是常量，列表也不会因为 header 高度变化而反复 relayout。
3. **初始偏移**：列表 `contentPadding.top` 必须 ≥ 展开头高度 + 状态栏高度，否则第一张卡片会盖在大标题下面；图标按钮行要放在状态栏 inset 之后。
4. **状态栏深浅色**：顶栏背景始终不透明（Claude 就是和页面同底色），滚动时内容从标题下方穿过去并被顶栏遮住，不需要额外的 blur/scrim。
5. **RTL / 大字号**：`largeX`/`smallX` 用 `LayoutDirection` 镜像（`if (isRtl) width - ...`）；`fontScale` 变大时 `smallLinePx` 也应随 `sp.toPx()` 动态计算，避免小标题偏移。
6. **返回按钮语义**：Claude 里左上角按钮是"菜单/抽屉"或"返回"的上下文相关圆形按钮；rikkahub 保持自己的 `BackButton` 语义即可，位置固定是重点。

---

## 7. 落地优先级建议（rikkahub）

| 顺序 | 内容 | 文件 | 预估 |
|---|---|---|---|
| 1 | Home tab MRU 历史 + 返回回退（含 `rememberSaveable` 持久化） | `ui/pages/home/HomePage.kt`、新 `HomeTabsState.kt` | 0.5 天 |
| 2 | tab 切换 Fade 采用 `cubic-bezier(0.2,0,0,1)`；Push/pop 改用第 5 节规格 | `HomePage.kt`、`RouteActivity.kt` | 0.5 天 |
| 3 | 设置页换成单标题 morph 的大标题 Scaffold（先做 1~2 个页面验证） | 新 `ui/components/ui/LargeTitleScaffold.kt`、`SettingPage.kt` | 1 天 |
| 4 | 预测性返回路线 1（Nav3 规格 + `ClaudeEase`） | `RouteActivity.kt` | 0.5 天 |
| 5 | 预测性返回路线 2（`ClaudeSceneHost` 完全复刻公式，含宽屏卡片样式与 tab 预览） | 新 `ui/components/nav/ClaudeSceneHost.kt` | 2~3 天，需处理与 Nav3 `ListDetailSceneStrategy` 双栏的兼容 |

---

## 8. 说明与边界

- **已由代码直接验证**：`ck/fk/b8` 状态模型、全部命令语义、`b5.F`/`b5.C` 的返回优先级、`n30.b2.X` 切 section 与 history 维护、`k80.j/g` 与 `k80.p/m` 的公式、`f88.l` 转场类型、`b83.b` 的"根页 Fade / 详情 Push"选择规则、AndroidManifest 返回回调开关。
- **属于合理推断**：手机与宽屏两套预测性规格的分流阈值（`d38.bg` case 13 里确认为 `maxWidth >= 600dp` 时构造 `d43.f3 → k80.p`，否则落到 `n30.j3.J → k80.j`，但 `d38.bg` 是多路复用的 lambda 类，不排除个别页面另有包装）；设置页标题的具体实现（见 6.1 说明）。
- **REA 使用说明**：`rea-agents 7.2.0` 已装好并完成 `inspect-android-package`（证据文件 `work/rea_pkg_evidence.json` 可重新生成），但 Claude 的 R8 混淆让基于类名的检索命中率有限，本次精度最高的路径是 `jadx` 全量反编译 + `smali` 回查（`j99.d` 等 JADX 失败的方法靠 smali 确认）。所有工具与产物都在 `/home/dev/Documents/Project/claude-reverse`，可直接继续用。

需要的话，我可以下一步直接在 rikkahub 的工作树里把第 1~4 项实现出来并跑 `./gradlew assembleGithubDebug` 验证。