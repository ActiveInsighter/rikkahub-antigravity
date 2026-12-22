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
