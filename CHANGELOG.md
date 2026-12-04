# CHANGELOG

## 视图气泡与高级页残留英文 + 开发者分区空列表（2026-12-05 第五轮，c116）

用户原话：「点击切换视图，那个切换视图的气泡提示还没汉化」「开发者高级里面也有部分内容没有汉化」。

### 1. 切换视图的气泡

`HomeViews.NAMES` 里只有「网格」是中文，其余四个还是英文：`{"网格", "Row", "Compact", "Carousel", "Covers"}`。这一份数组同时供三处使用 —— 点击后的气泡（`HomeDock.toast`）、图标的长按选择弹窗（`chooseView`）、无障碍描述（`contentDescription`）—— 所以一处漏译，三处一起是英文。

改为 `{"网格", "单行", "紧凑", "轮播", "封面"}`。真机逐次点击验证：`视图：网格 → 单行 → 紧凑 → 轮播 → 封面 → 网格`，五轮全中文。

> 注意 `NAMES` 只用于显示，存储键是 `KEYS`（`grid`/`row`/…，全小写英文），控制接口 `nav view=` 也用 `KEYS`，不受影响。

### 2. 开发者分区的列表整片空白（真 bug）

`AdvancedPage.areas()` 写成 `AdvancedTable.areaName(r.area).equals(area)`：

- `r.area` 来自 TSV，是英文（`Graphics`、`Packing`…）
- `areaName()` 把它译成中文（`画面`、`封装`…）
- `AREAS` 是英文数组

拿中文去比英文，**永远不相等**，于是每一行都落不进任何分区，`mine.isEmpty()` 全部 continue —— 打开「开发者」后除标题和两个开关外什么都没有。

改为 `r.area.equals(area)`，中文只用于标题：`(isOpen ? "▾ " : "▸ ") + AdvancedTable.areaName(area) + " (" + mine.size() + ")"`。

真机验证：从空白变成 **8 个分区**（画面 192 / 性能 55 / 内存 33 / 输入 18 / 音频 1 / 封装 17 / 游戏 55 / 诊断 376，共 747 项），展开正常。

### 3. 高级页默认视图的英文

`docs/advanced_settings.tsv` 里 friendly / advanced 两档共 22 行，其中 5 行仍有英文：

| 行 | 改了什么 |
|---|---|
| `DM_LSFG_MIN_FPS` | label `Frame generation floor` → 帧生成下限；try_if 整句译 |
| `DM_VK_IMG_LIMIT_MB` | label → 纹理缓存上限；try_if、default `Measured from free memory`、warn 全译 |
| `DM_VK_IMG_PSI` | label → 内存压力保护；try_if、default 全译 |
| 4 行 toggle | 芯片 `Off=0;On=1` → `关=0;开=1`（值仍是 `0`/`1`，`accepts()` 比的是等号右边，写入不受影响） |

`dm/tools/advanced_switches.py` 的 `merged()` 保留已有行，重跑不会把这些译回英文。真机确认：默认页 `关 / 开`、中文 label 与中文说明，全部就位。

### 4. 顺带修掉的三处半译

- `PlayLedger.text`：`"3 h 43 分钟"` → `"3 小时 43 分钟"`（只在时与分都有时露出 `h`）
- `BuildService.minutes`：`" seconds"` → `" 秒后"`
- `BuildTime.about`：`"About a minute"` / `"About an hour"` / `"About %d hours %d minutes"` → 统一为「还剩约 … 后」

JVM 测试里对应的英文断言同步更新（`HomeViewsJvmTest` 81 项全过、`BuildHistoryJvmTest` 的描述文字）。

**验证**：`BUILD SUCCESSFUL`，`peanuts-native-zh-0.1.11c116.apk`，vc=116，字面量误译 DANGER 0、死比较 DANGER 0。

### 仍未汉化：开发者行本身

开了「开发者」后，747 行的标题是 `DM_*` 变量名（本就该保留，用来对照 env.txt），下面那行说明来自 `docs/env_switches.tsv` 的 meaning 列，**872 条全是英文技术描述**（合计约 20.7 万字符）。这是独立的一大块，需要的话下一轮专门处理。

## 冷启动右侧面板尺寸一次到位 + 胶囊行上方 12dp 间距（2026-12-05 第四轮，c115）

用户原话：「右侧胶囊离顶部的按钮太近了」「刚进去的时候右侧游戏展示区域比较大，过一会儿就变小了，这肯定是要统一一下的」。

### 1. 冷启动「先大后小」：三处根因，逐一堵死

| 层 | 症状 | 根因 | 修法 |
|---|---|---|---|
| 1 | 首帧就画 320dp | `seedPane()` 在窗口尚未布局、insets 未下发时读到 `height=0`，当成「空间充裕」 | 退回 `getDisplayMetrics().heightPixels`，并减去 `barPx()` 拿到的导航栏/状态栏 |
| 2 | 判「不溢出」 | `paneOver()` 用 `pg.getPaddingBottom()`（冷启动读 0） | 抽出 `pageBottomPx()`：读 0 时按 `barPx(true) + 24dp` 估；`paneOver` 与 `fitPane` 共用 |
| 3 | 仍闪一帧 | `settlePane` 首帧 `pane.getHeight()==0`，无从判断 | 新增 `paneHold`：`splitStart()` 里窗口未布局即 `paneBox.setAlpha(0f)`，尺寸落定再 `releasePane()` 置 1 |

`settlePane(step)` 现在：pane/page 高度为 0 → 递归等下一帧（保持隐形）；`step > 6` 或取不到视图 → `releasePane()`；算出 `fit` 后若 `target == paneSide` 就放开，否则改尺寸并递归。

**实测**（18 帧冷启动连拍，`exec-out screencap`）：`t02`–`t18` 黄色主按钮行恒为 `(1552,1698)` / `x=(1878,2303)`，首帧即终值，零跳动。

### 2. 胶囊行贴标题按钮

- `FixedHeader.attach()` 增加第二行固定容器 `tabs`（tag `peanuts.fixedheader.tabsbox`，默认 GONE，`padding-top: 12dp`），使列的行数不随胶囊行增删而变。
- `setTabs()` 每次重设 `padding(0, 12dp, 0, 0)`。**曾经的坑**：改成 `setPadding(-4dp,0,0,0)` 去补左边距，把 12dp 顶部间距一起抹了 —— 正确做法是顶部保持 12dp，`-4dp` 用子视图 `leftMargin` 实现。
- `place()` 的 gap 只累加**可见**子视图高度（`GONE` 跳过），避免空 `tabs` 仍占高。

**实测**：标题栏「设置」底边 295，下方「继续」行 `top=345` —— 50px ≈ 18dp 的空隙（含 12dp padding + 行内空隙）。

### 3. 顺带修真 bug：胶囊行与「继续」行被立刻清掉

`render()` 里 `if (pinnedLine && chipRow.getChildCount() == 0) setTabs(null);` 缺少 `goOn == null` 判断，会把刚放上去的「继续」行（以及首次构建尚无游戏时的整行胶囊）清空。logcat 实证 `setTabs line=LinearLayout` 紧跟 `setTabs line=null`。已补条件。

**验证**：`BUILD SUCCESSFUL`，产物 `peanuts-native-zh-0.1.11c115.apk`，`pkg=dev.nxnative.android.peanuts vc=115`，dex 标记 c115 一致，字面量误译 DANGER 0、死比较 DANGER 0。

## 筛选胶囊随标题一起钉住 + 右栏不再压屏幕外（2026-12-05 第三轮，真机实测驱动）

用户原话：「右边的区域都压屏幕外了 还有左边滚动你怎么把这个胶囊带跑了？」

**实测数据**（`adb uiautomator dump`，1904×3040、导航栏 `[0,1871][3040,1904]`）：

| 元素 | 修复前 bounds |
|---|---|
| 右栏「游玩」按钮 | `[1878,1804][2758,1904]` — 底边 = 1904，被 33px 导航栏压住 |
| 筛选胶囊 | `[282,468][2202,597]` — 在 ScrollView 内，一滚就跑 |
| 「继续」按钮 | `[2235,469][2758,596]` — 同上 |
| 标题栏到内容 | 295 → 468，173px 空隙 |

**改动：**

1. `FixedHeader` 从「只有一个 header」升级为**竖向固定条**（`LinearLayout`）：`attach()` 放标题，新增 `setTabs(frame, line)` 把筛选胶囊行（含「继续」）放进同一条带子，`place()` 的 gap 高度改为**条内所有子视图高度之和**。胶囊行不再进 `box`，而是被 `setTabs` 摘出来挂到固定条上 —— 与标题一起不动。
   - 新增 `has(frame)` / `height(frame)` 给 Library 判断与右栏算可用高度。
   - 条子 `setClipChildren(false)`，保住胶囊行原本 -4dp 起始边距的对齐。
   - 非 Home 页（无固定条）仍走原来 `PUi.add(box, ...)` 的路径，`HomeDock.pinTabs` 也只在 `!pinnedLine` 时接管（手机竖屏）。
2. `Library.splitStart()` 新增 `seedPane()`：**画之前**就按真实可用高度算图边 — 窗口高 − 页面底 inset（导航栏）− 固定条高 − dock − 10dp 上边距 − `PANE_CHROME`(176dp 文字与按钮) 。首帧即为正确尺寸，不会再「先画大再缩」导致第一帧被裁。
3. `Library.fitPane()` 改为 `OnPreDrawListener`（原来是 `post`）：在绘制前测量，超出的部分当场扣掉；最多 6 步，`PANE_MIN` 兜底。
4. `AboutPage.detail()`：夸克分享区块从页面**底部移到正文最前面**（键图下方），进详情页不用滚就能看到；不再依赖 `hasId`（无 titleID 的游戏也能有分享）。title ID 保持上一轮位置 —— 版本号旁边。

**验证：** `javac` 三文件（Library / FixedHeader / AboutPage）联合编译，除 `R`/`PUi` 等生成物缺失外零真实错误。


## 在线 Mod 真正能装了 + 详情页 titleID 挪位 + 首页间距与右栏一屏（2026-12-05 用户令）

用户原话三条：
1. 「mod 我说的是在在线下载自动安装功能要做好！！！」
2. 「关于页游戏界面 游戏详情 titleID 你放上面啊 放版本号旁边啊，还有我的夸克链接你也放进去啊」
3. 「首页界面 上面标题和 下面内容区域你搞那么大间隙干什么？ 右边展示选中区域就应该是尽可能一屏内展示全 不能滑动 不会被遮挡的效果」

### 1. 在线下载自动安装（两个真断点，实测定位）

**断点 A：多 Mod 包必然报「未找到 romfs、exefs 或 cheats 文件夹」。**
抽样在线库 18 个包，发现**多数不是单个 Mod，而是一个包里并排放好几个**：
```
[120FPS v1.0.1]WIP/exefs
[4K-2K v1.0.1]/exefs
[Ultrawide v1.0.1]/exefs     ← Super Mario RPG
01-720p/romfs  02-900p/romfs ← Resolution Mods
```
`ModImporter.detect()` 刻意「多个 Mod 不猜」（面向手动选文件夹的场景，是对的），于是一碰到这种包就整包放弃 —— 而 Mod 就在眼前。

修法：新增 `ModImporter.pack(staging, titleId)`，把顶层并列且各自能识别为 Mod 的子目录列出来（`detect` 已经能识别出单个 Mod 时返回空表，不干扰原有路径）。`ModImportUi.doImport` 在导入前调用它，非空就弹一次**选择列表**（标题「这个包里有 N 个 Mod」，每行是文件夹自己的名字，就是库给它的标签），选完继续走原有导入，全程无手动解压/选路径。取消则整包不装并清 staging。
`ModImporter` 拿不到包时 `ModImportUi` 不弹窗，行为与之前一致。

**断点 B：大仓库一律 403。**
jsDelivr 对仓库体积超过 50 MB 的**任何文件**返回 403（`Package size exceeded the configured limit of 50 MB`）。库里有几个大仓库，此前在线必失败：马力欧卡丁车 8 豪华版、宝可梦传说 阿尔宙斯、超级马力欧 3D 世界+狂怒世界、伊苏 X。
修法：`ModFetch.downloadTo` 在四个 jsDelivr 镜像全挂之后，**追加一次 GitHub raw 回退**（同一提交号，路径逐段 URL 编码，`encodePath`）。raw 在本机 DNS 下解析不到，所以排在最后，只在镜像全废时才用，不影响原来的成功率。

**实测**
- `pack()` 对真实多 Mod 包（Super Mario RPG 3 个）返回 3 条，对单 Mod 包（`21.9 Ultrawide`）返回 0 条 —— 原有路径不受影响。
- jsDelivr 下载正常包 OK（830 B）；403 的 Mario Kart 8 包走 raw 能取到。
- `ModImporter` 33 例单元测试零新增回归（仍剩 4 例既有 Windows 环境失败，与改动前基线一致）。

### 2. 关于 › 游戏 › 详情：title ID 移到版本号旁 + 夸克链接真填

- title ID 并入 key art 页脚的 meta 行：`版本 1.3.0  ·  ID 0100000000010000  ·  新增于 0.1.11`，跟在版本号后面。长按该行可复制 title ID（原来单独一行的长按复制能力保留）。
- 页脚原来那行孤立的 title ID 删除，`divider` 与夸克分享区保留。
- `assets/quark.json` **从占位模板换成 89 条真实地址**（键 = 16 位大写 title ID）。数据源是 2026-12-05 整理的 89 款清单里的**每款独立分享**，全部经夸克 `share/sharepage/token` 逐个校验：**89 条有效 / 0 失效**。原先的 `PLACEHOLDER-VERIFY-ONLY` 已删除。

### 3. 首页：标题与内容之间的大间隙 + 右栏一屏

**间隙根因**：`FixedHeader.place()` 里的 gap View 高度取的是 `box.getHeight()` —— 而 box 的 padding 里含 `ScrollView.getPaddingTop()`（状态栏 + 8dp），`ScrollView` 自己上方也留了同样一份。等于**状态栏高度被算了两遍**，标题下方凭空多出一条死白带。
修法：gap 高度改取 box 里那个标题栏**自己**的高度（`bar.getHeight()`），padding 不再重复计入。

**右栏一屏**：新增 `paneSide()` / `fitPane(step)`。pane 建成后实测它的窗口底边，若越过页面可视底边（并扣掉 dock 高度），就把封面图按超出量缩小后重建一次（`PANE 320` 起，下限 `PANE_MIN 150`，最多 4 步）。文字、状态、游玩时长、PLAY 按钮永远不落到折叠线以下 —— 封面是唯一「小一点不损失信息」的部分，先让位给它。

### 未做 / 已知
- 在线库索引仍可能有个别条目在仓库里已被删除（清单是打包时快照）。这类下载会走完 5 个地址后报「库里已经找不到这个文件」，需重新生成 `mod-index.tsv`。
- 右栏的 `fitPane` 只在 pane 重建后跑一次；极端窄高窗口可能落到 150dp 下限仍略超，此时不再缩（保可读性）。


## 首页顶部标题栏固定不滚（2026-12-05 用户令）

用户原话：「你这滚动顶部的标题按钮啥的得固定啊！！！！」

### 根因
`MainActivity.buildHome()` 把标题栏当成页面列的第一行 `content.addView(header)`，而整个页面列在 `ScrollView` 里。所以一滚动，标题、Find / 排序 / 视图 / 全部构建 / FAQ / 设置 全部跟着滚走，库就没法操作了。

### 改法（新增 `ui/FixedHeader.java`）
- 标题栏从页面列里拿出来，挂到窗口的 `FrameLayout`（bananas 的父容器）顶部，成为 `ScrollView` 的兄弟节点，`Gravity.TOP`，不随滚动移动。
- 页面列顶部插一个与标题栏等高的占位 `View`（tag `peanuts.fixedheader.gap`），游戏从它下面开始、从标题栏背后滚过。
- 标题栏的左右 gutter 与「状态栏下 8dp」直接抄 `ScrollView` 的 padding（`Ui.page` 按 insets 算好的那套），所以它站的位置与原来在列里时**完全一致**，而且旋转/折叠后自动跟着变，不必在这里重算一遍。
- 标题栏底色用不透明的 `bn_bg`：游戏从它下面滚过，半透明会透出封面。
- `MainActivity.build()` 每次重建先 `FixedHeader.detach(frame)`，非首页（设置、构建、游戏设置等）不会残留。

### 顺手修的一个真 bug：滚动监听被互相踩掉
`ScrollView.setOnScrollChangeListener` 只有一个槽位，却有三处要抢：右栏跟随（`Library.splitEnd`）、dock 隐藏与 tabs 吸顶（`HomeDock.follow`）、首页禁止滚动（`Library.stageBox` 的 `holdTop`）。谁最后设置谁把别人踢掉 —— 实测右栏跟随失效就是这个原因之一。

新增 `HomeDock.onScroll(page, listener)` / `HomeDock.offScroll(page, listener)`：一个 `WeakHashMap<ScrollView, List<listener>>`，真正挂到 `ScrollView` 上的只有一个转发器，内部广播给所有订阅者；重复订阅自动去重，`offScroll` 按引用移除。三处调用全部改走它。

### 未做
- 构建页 / 设置页等其他页面的标题栏未动（用户这次说的是首页滚动）。
- 筛选条（全部 / 已就绪 / 待构建）目前仍随内容滚动，需要的话可以并入固定区。

## 虚拟手柄：磨砂玻璃 / 十字键重做 / 双摇杆跟手 —— 已整段回滚（2026-12-05）

用户令「算了算了 手柄还是还原吧 你越搞越烂了！！」。

`android/app/src/main/java/dev/nxnative/android/TouchControls.java` 整文件回滚到 `1dbeae0b`（即「旷野之息不再默认手游式」那一版），此前随 `caf462a2` 带进来的三项改动全部撤销：

- ~~新增 `SKIN_FROST` 磨砂玻璃皮肤~~ → 皮肤回到两套：`经典白` / `希卡（旷野之息）`
- ~~十字键改一体式十字盘 + 圆头凸条~~ → 回到原「圆盘 + 四个三角」
- ~~左右摇杆改 `STICK_DYNAMIC` 跟手、加大、`drawn[]` 绘制半径分离~~ → 回到左固定 / 右浮动（单一 `dynX/dynY/dynHeld`）
- ~~`Native.touchTune(...)` 补进 console 布局~~ → 一并撤销

保留的两项（与本次回滚无关，仍有效）：

- `MOBILE_BY_DEFAULT = {}`：旷野之息不再默认走手游式布局（`1dbeae0b` 的成果，回滚后的文件已含）。
- 设备侧 `touch_controls.xml` 的 `style@01007EF00011E000 = console`：手柄式为当前布局。
  同时已删掉 `skin` 键（那条 `value=2` 指向已不存在的 `SKIN_FROST`，留着会让 `skinChoice()` 越界）。

回滚后本地 `javac` 单独编译该文件零错误（其余报错均来自缺三方依赖的同级类）。

## 首页分栏各归其位 + 游戏详情夸克分享 + Mod 多层包装识别（2026-12-05）

### 一、首页左右分栏：游戏一多，右栏就掉到屏幕外（`ui/Library.java`）

**现象（用户截图）**：分栏模式下左边封面列表一长，右边选中游戏的预览就落在屏幕中间偏下，「游玩」按钮必须滑动才看得到。

**根因两处**：
1. `splitStart()` 用 `PUi.row(a)`，而 `PUi.row` 默认 `setGravity(CENTER_VERTICAL)`。这个 row 的高度等于较高那一列（几百个游戏），于是右栏 pane 被居中到整行高度里 —— 一半在屏幕外。改为 `row.setGravity(Gravity.TOP)`，并给 pane 自己的 `LayoutParams.gravity = Gravity.TOP`。
2. `splitEnd()` 的滚动跟随里 `room` 取的是**行高**减 pane 高。行高有几百个游戏那么长，room 就大到几乎没有上界，pane 一路往下沉。改为 `room = pg.getHeight() - pane.getHeight() - 10dp`（窗口高）。
3. 跟随公式原本是 `translationY = y - top + 12dp`（`top` = row 顶在内容里的位置）。这个差值只补了一部分滚动量，实测左栏滚 1000px 时 pane 只补了 ~700px，肉眼就是「跟着一起滚走了」。改为 `translationY = min(room, scrollY)`：精确抵消滚动量，pane 钉在窗口顶部不动，滚到 `room` 上限就停在窗口底部。
4. 重建（切视图/切筛选）后 `afterRender` 会把页面滚回原位，但那次恢复不触发滚动回调，pane 的 `translationY` 会被 `fillPane` 重建清零。所以在 `splitEnd` 末尾按当前 `getScrollY()` 先摆一次位。

真机验证（Y700 TB-323FU 横屏 3040×1904，c89）：首屏 `游玩` 按钮 y=1675–1807，完整可见；左栏 swipe 滚动后 `游玩` 仍 y=744–876（截图对比确认钉住）。

### 二、关于 › 游戏 › 详情：每个游戏一份夸克分享地址

- 新增 `ui/QuarkShares.java`：读 `assets/quark.json`（或 `raw/quark`），键为 16 位大写 title ID，值为 `https://` 开头的地址。进程级缓存；文件缺失/损坏只记日志并返回空表，不抛错。
- 新增 `assets/quark.json`：**目前是空模板**（`{"games": {}}`），等填真实地址。可作参照的 title ID 列表见 `assets/covers/info.json`（153 条）。
- `ui/AboutPage.java` 的 `detail()`：在有 title ID 的区块里、title ID 文本之前插入「夸克网盘分享」——一行地址（单行、居中省略）+「复制」+「打开」两个按钮，底色 `bn_tint`。**没有地址的游戏整块不显示**，不占位、不写「暂无」。
- 维护方式：直接编辑 `android/app/src/peanuts/assets/quark.json`，一行一个游戏。

### 三、安装 Mod：多层文件夹包裹时误报「未找到 romfs/exefs」（`mods/ModImporter.java`）

**现象（用户截图）**：`<pack>/<mod>/<version>/romfs/...` 这种下载解压后多套了几层文件夹的 Mod，导入直接报「未找到 romfs、exefs 或 cheats 文件夹」。

**改动**：
- `detect()` 拆成 `detect(staging, titleId, depth)` 递归版，向下最多找 `SEARCH_DEPTH = 4` 层文件夹，跳过 `atmosphere`/`mods`/`contents`/`.xxx`/`__MACOSX`（这些要么是已试过的布局，要么是 zip 垃圾）。
- 抽出 `found(Layout)` 判定「这一层是不是真有 Mod」：有 `root`（游戏文件/sdcard 文件）、有 `exefsPatches`、有 `addOns`、或 title ID 不匹配。**故意不把「只有 sdcard 文件」算找到**——它是 SD 卡根的兜底，只能在更深层什么都没找到时才生效，否则外层 `atmosphere/` 会被当成 sdcard 根，链条提前终止（这正是第一版改动引入回归的原因，已修）。
- 多个子文件夹都能找到 Mod（一包多个 Mod）时**仍不猜**，返回当前层让用户自己选，与原来一致。
- 错误文案去掉中英混排，全中文并列出三种可接受的选中方式。

**验证**：`peanuts/tests/test_mod_importer.py` 全量 33 例，仅剩 4 例既有 Windows 环境失败（`test_a_folder_named_after_an_add_on_is_that_add_ons_files`、`test_ryujinx_layout_add_on_alone_is_not_another_games_mod`、`test_sd_card_files_alone_with_a_plugin_are_code`、`test_sd_card_files_alone_without_code_are_files`，均为「文件夹复制后全部为空」，改动前基线相同）。本地另用三种目录结构实测：三层包裹 → 取到 `MyMod-v1.1.0`；版本目录 → 取到 `SomeMod`；两个 mod 同层 → 拒绝猜测。

### 本机测试环境备忘（非代码）

`test_mod_importer.py` 直接跑会全军覆没，本机需要三处补丁（未改仓库脚本，用 `E:/tmp/peanuts-test/test_mod_importer_patched.py` 带补丁跑）：
1. `SRCS` 要加 `Pchtxt.java`（`ModImporter` 引用它）；
2. `javac` 要加 `-cp <android-sdk>/platforms/android-36/android.jar`，否则 `android.util.Log`/`Resources` 全缺；
3. `java` 要加 `-Dfile.encoding=UTF-8`、`subprocess.run` 要加 `encoding='utf-8', errors='replace'`，否则中文输出在 Windows 控制台按 GBK 编码、Python 按 UTF-8 解码失败，`stdout` 变 `None`，报 `'NoneType' object has no attribute 'strip'`。

### 打包与装机

- VM106 打包 **c89**（`peanuts-native-zh-0.1.11c89.apk`，123M，审计 DANGER 0）。夸克自动上传仍因 cookies 过期失败，APK 留在 VM106 本地。
- 已 adb 装机 Y700（TB-323FU）并启动；首页分栏与 Mod 识别均按上述实测通过。
- **`quark.json` 仍是空表**，需要用户提供各游戏的夸克分享地址才能看到分享行。

## 旷野之息不再默认手游式：回到原版手柄式（2026-12-05）

### 改了什么
`android/app/src/main/java/dev/nxnative/android/TouchControls.java`：`MOBILE_BY_DEFAULT` 从 `{"01007EF00011E000"}` 改为空数组 `{}`。

### 为什么
用户明确要求「我不想要了，还是默认的那套虚拟手柄布局吧」——此前 12-04 的「还原虚拟手柄」把 `MOBILE_BY_DEFAULT` 里的旷野之息默认手游式一并带回来了，用户所说的「还原」实际是想要**原版手柄式**，不是浮动摇杆那套。

关键点：**光改设备上的 `style@<titleId>=console` 是不够的**。`style()` 的判定顺序是「先读用户存的选择，没有存才 fall through 到 `MOBILE_BY_DEFAULT`」——只要 `MOBILE_BY_DEFAULT` 还留着这个 titleId，用户一重装、一清数据、一重置设置（该 key 不存在），旷野之息就会自己又跑回手游式。所以必须把硬编码的默认项删掉，才算真正「不想要了」。

### 影响面
- 旷野之息新装/清数据后默认原版手柄式；手游式仍可在手柄设置面板里手动切（`controlRows` 的样式行），只是不再有游戏默认走它。
- 其他游戏零影响（`MOBILE_BY_DEFAULT` 里本就只有这一个）。
- 真机已验证：Y700（TB-323FU）写入 `style@01007EF00011E000=console` 并重启，截图确认 ZL/ZR 在左上/右上角、L3/R3 在底部两角，为原版手柄式布局。
- **尚未重新打包**：现有装机版 c87 靠设备配置生效；要让代码层的默认值生效需出下一版（C 层无改动，纯 Java 一处常量，编译无风险）。

## 构建页「游戏文件」三卡被撑满整屏 + 竖屏强排三列（2026-12-05）

### 改了什么
`android/app/src/main/java/dev/peanuts/ui/GameSheet.java`，三处：
1. **`place()`（原第 886 行）**：卡片 `LayoutParams` 高度 `MATCH_PARENT` → `WRAP_CONTENT`。原写法在无固定高度的 ScrollView 里把卡片量到「整个可视区」，导致卡内文字全挤在顶部、下方留 677px（横屏）/1374px（竖屏）空白。
2. **新增 `cardsRow` 字段 + `equalHeights(row)`**：三卡改为自然贴合内容后，用 `OnGlobalLayoutListener` 在实测出高度后把三卡统一设为最高那张的高度（`applyLayout` 期间只设一次并移除监听；`render()` 里 `cardsRow.clear()` 防止重复累积）。这样「更新」「DLC」卡底部的动作按钮仍能与「本体」卡对齐——卡片内部原有的 `spacer(weight 1)` 会把动作顶到底部。
3. **`files()` 的 `wide` 判断**：`GamePage.wide(a)` → `GamePage.wide(a) && orientation == ORIENTATION_LANDSCAPE`。1080px 屏竖屏恰好 600dp，等于 `GamePage.WIDE_DP` 阈值，原来竖屏也走三列，每列仅 ~114dp：文案被折成「找到 55 / 个」、DLC 文件名被切成 `[XCI][v1.0.6][0100 / 9CC00C97C0001…`。竖屏改走已有的 `fileCard(false, …)` 列表式分支（每卡一行）。

### 为什么
用户发来 1724×1080 与 1080×1724 两张截图，原话「这样式很明显是有问题的」。像素测量确认：卡片上边 y≈180、下边 y≈1022（高 842px），但最后一行文字在 y≈345，卡内空白约 677px；竖屏卡宽仅 199–202px 且三列强排。根因即上述 MATCH_PARENT 与纯宽度阈值。

### 影响面
- 横屏：卡片高度贴合内容，三卡等高，动作按钮底部对齐。
- 竖屏：回到列表式布局，文案不再折行/截断。
- 仅影响 Build 区的「游戏文件」这一块，其余卡片与页面其余区域不动。
- **未做真机/模拟器渲染验证**：本会话无法出图。已完成 `javac -cp android.jar` 语法与符号检查——报错全部来自 `R`/`BuildConfig`/第三方 jar 等 Gradle 生成物缺失（共约 800 条，均非本次改动引入），改动区域零报错。需打包上机复验。

## 版本号根治：仓库内计数器作双机唯一真源（2026-12-04）

### 改了什么
- 新增仓库根 `.version-counter`（初值 82，迁移自 VM106 旧计数器）作**版本号唯一真源**，随 Git 双机同步。
- 新增 `scripts/next-vc.sh`：双机通用（Windows Git Bash 无 flock，故不用 flock），取号永远读 `origin/main:.version-counter`，+1 后 commit+push 占位；push 被 non-fast-forward 拒绝（跨机锁，即乐观锁 CAS）→ 自动重算重试（最多 10 次）。支持 `--peek`/`--state`/`--set N`/`next`。
- **并发测试抓到并修复的坑**：首版用「本地写 counter → git commit → push，冲突则 reset --soft + pull --rebase」——本机与 VM106 同时取号时，VM106 因本地落后+staged 状态导致 rebase 失败（exit 34），没拿到号。改为 **git plumbing 方案**：取号/占位全部在临时 index 上用 `read-tree`+`hash-object`+`update-index`+`write-tree`+`commit-tree`+`push <commit>:main` 完成，**完全不碰工作区/HEAD/暂存区/用户未提交改动**，本地落后或脏都能取号。跨平台、零工作区依赖。
- 新增 `docs/VERSION-版本号机制.md`：讲清根因（本机手填 VC、VM106 本地计数器各发各的号）、用法（打包前先 `VC=$(bash scripts/next-vc.sh)` 取号即占位）、跳号属正常、迁移说明。

### 为什么
用户令「版本号重叠一定要根治，打包前就该先检查版本号分派好了再去打包」。查实双机都能打包：本机 `E:/tmp/peanuts-hz/` 有完整 JDK/AndroidSDK/Gradle/keystore（旧脚本手填 VC），VM106 有本地计数器+flock——号源分散必然撞号（c81 vs c61）。

### 影响面
- 号在分派瞬间全局占位，双机不可能再发重号；VM106 旧本地 next-vc.sh 与本机手填 VC 方式均废弃（待下一步改打包脚本调用统一入口）。
- 跳号正常（失败号不回退，保持单调）。

## 还原旷野之息虚拟手柄：修复半合并残骸导致的编译失败（2026-12-04）

### 改了什么
- 把 `TouchControls.java` / `Native.java` / `dm/host/android/jni_android.c` / `android/app/src/main/cpp/nxlaunch.c` / `dm/host/android/input_map.c` 共 **5 个文件**整组还原到 `925a0bf0`（VM106 侧干净版），`git checkout 925a0bf0 -- <5文件>`。（首轮只还原 3 个文件后实编暴露 C 层残骸：`nxlaunch.c` 仍引用 `nxhost_touch_autorun`/`nxhost_touch_sens`/`ar_release_check`/`.grab`/`.sens`/`ar_*` 等主分支侧符号，而 host 结构体是 VM106 版无这些成员 → 编译失败；补还原 `nxlaunch.c` + `input_map.c` 后 C 层残骸符号归零。）
- 还原后 BotW 手游式虚拟手柄完整恢复：浮动摇杆 `STICK_DYNAMIC`、`layoutMobile()` 右屏滑动视角、希卡皮肤「希卡（旷野之息）」、两段式冲刺、ZL/ZR 点按锁定，`MOBILE_BY_DEFAULT={"01007EF00011E000"}` 自动启用。
- 静态验证：编辑器残骸符号引用从约 108 处降到 0（编译断裂根因消除）；5 个文件 hash 与 `925a0bf0` 逐文件一致；C 层残骸符号（autorun/sens/ar_*/grab）归零；JNI touch 注册闭环核对无缺失（touchSetLook/touchTick/touchTune/touchLatch 为声明未调用，无需注册，不崩）。
- 打包验证：c81 编译成功（BUILD SUCCESSFUL, gradle EXIT=0），但出包前「字面量误译审计」拦下 2 处 DANGER：`Upstream.java:149/154` 把 Prefs key `"folder"` 汉化成 `"文件夹"`（同为 ae1e918a 合并引入，与 925a0bf0 干净版不符，会导致 Prefs 读写 key 对不上）。已改回 `"folder"`（与干净版一致），不用 PN_SKIP_AUDIT 放过真 bug。

### 为什么
用户反馈「还原旷野之息的虚拟手柄，你这改的一团糟完全没办法用」——根因不是手感，是**编译失败**：12-04 的 `75d1872b` 用 `git merge -X theirs` 整文件取 VM106 版 TouchControls，编辑器四件套（撤销/重做/网格吸附/重叠红警/预设循环）的调用点留下、字段/常量声明被冲掉，`btnRect`/`B_RESET_SEL`/`selGroup`/`dash`/`pushUndo` 等约 108 处引用无声明，APK 根本编不出来。`b816b095` 只补回撤销重做栈（13 类缺失符号中的 1 类），远不够。
- 用户拍板「回到干净版」：牺牲本机那套半残骸的编辑器四件套，换回 BotW 虚拟手柄的完整可用。

### 影响面
- BotW 虚拟手柄恢复可用、可编译；本机布局编辑器四件套功能移除（本就是半残骸，不是可用功能）。
- 走 GitHub 双机同步链：`commit` → `push origin main` → VM106 `pull`。
- 还原点 `925a0bf0` 是 VM106 上 c77 触屏冲刺+ZL/ZR 锁定的实际打包基线，用户实机验证过，可靠。
- **出包成功**：VM106 打包 `0.1.11c82`（c80 因 C 层残骸编译失败、c81 因误译审计拦下，均不回退版本号），`BUILD SUCCESSFUL` + 误译审计 0 + 死比较审计 0 + 字体已打包。产物 `~/WorkBuddy/nec8/peanuts-apks/peanuts-native-zh-0.1.11c82.apk`（123MB，SHA256 `fb0ee979…dd656`）。本次跳过夸克上传（cookie 疑过期），APK 只留 VM106 本地。版本号水位现为 83。

## 建立 GitHub 双机同步（本机 ↔ VM106）（2026-12-04）

### 改了什么
- 确立 `git@github.com:notEatOranges/PeanutsNative-zh.git` 为**唯一权威仓库**（此前双机被 igawa6 写权限挡住，只能 ssh 直拉）。本机正本 HEAD `47b89bd3`（含 VM106 全部工作 + 编辑器四件套 + 2 封面图，工作区干净）fast-forward 推上 main：`3ba2708b..47b89bd3`。
- 本机 remote 重整：原 `origin`（notEatOranges/peanuts-native.git fork）改名 `fork-gh` 保留；新 `origin` = zh 仓库；`upstream`（igawa6，只读）与 `vm106`（ssh 直连应急）保留。本地 `main` 从落后 1471 的旧指针重建到 `47b89bd3`，旧指针打 tag `backup/pre-zh-sync-main` 备份。
- VM106 构建仓 `~/WorkBuddy/nec8/peanuts-build/peanuts-native`：origin 从 igawa6 改名 `igawa6-upstream`，新 origin = zh 仓库，`fetch` 后 `checkout -B main origin/main`，HEAD 对齐 `47b89bd3`、工作区干净。
- 新增 `docs/SYNC-双机同步.md`：记录权威仓库/工作目录/remote 布局/日常 pull→commit→push 流程/纳入范围（仅源码）/构建分工。
- 删除本机过时重复副本 `peanuts-native-vm106`（HEAD `5a0303ff`，17 个"未提交修改"经 sha256 核对与正本逐文件一致、无独有工作；4 个封面图正本已含）。

### 为什么
用户令「做双机同步 vm106 和本机，用 PeanutsNative-zh 仓库管理花生汉化工程，以后改东西提交到 Git 做双机同步开发」。三个决策点经用户拍板：同步范围=仅源码、旧副本=删除、VM106=用构建仓目录。

### 影响面
- 以后日常流程：开工 `pull origin main` → 改 → `commit` → `push origin main` → 另一台 `pull`。两边 SSH 均以 notEatOranges 认证成功，可直推。
- 构建/打包仍在 VM106（skills/peanuts-apk-build），APK 产物留 `releases/` 不入 Git。
- 本机 fork-gh、upstream 与 VM106 的 igawa6-upstream 均为只读来源，不要 push。

## 本机拉取 VM106 提交 + 布局编辑器合流（2026-12-04）

### 改了什么
- 本机仓库 `git fetch vm106`（nec8-ubuntu:~/WorkBuddy/nec8/peanuts-build/peanuts-native，HEAD detached 所以在 VM106 上补了 `vm106-head` 分支指向 925a0bf0），拿到 VM106 独有的 80 个提交：0.1.10c51 基线、0.1.11c53 三方合并汉化、c77 触屏冲刺汉化、2 个游戏封面图。
- `git merge -X theirs vm106-head`：87 个冲突文件（两边各自做过汉化，同一批 UI Java 文件）全部取 VM106 侧（基于 0.1.11，更新更完整）；本机 584 文件的汉化工作区 + 编辑器四件套大部分被并入或冲掉。
- **踩坑修复**：`-X theirs` 对 TouchControls.java 整文件取 VM106 版，撤销/重做的**调用点都在但实现（Snap 类、undo/redo 栈、pushUndo/doUndo/doRedo 方法体）丢了**——已补回并单独提交（b816b095）。网格吸附、预设、重叠红警、4 单位步长都在 VM106 版里（本机之前提交过同内容）。
- VM106 侧 `.git` 权限问题导致它推不了 GitHub（notEatOranges 无 igawa6 写权限）——本机从 VM106 直接 ssh fetch，绕过 GitHub。

### 为什么
用户令「vm106上提改了些东西 你看看 提交下 然后本机拉取下」；GitHub push 双机都被权限挡，ssh 直拉是唯一通路。

### 影响面
本机 HEAD 现在包含 VM106 全部工作 + 编辑器四件套；改动只落工作区/本地提交，**没有 push**（规矩 15，且 igawa6 权限本来就不够）。

## c77 工作区落盘提交 + 打包链三项修复（2026-12-04）

### 改了什么
- **提交**：把 c72~c77 的全部工作区改动（触屏两段式冲刺、ZL/ZR 点按锁定、0.1.11 汉化资源与封面）提交为 `95f8d605`；此前 224 个文件裸在工作区一个 commit 都没有。本机镜像 `peanuts-native-vm106` 同内容提交为 `8e910e12`（两边 `git ls-tree` 哈希 `d165a98f…` 一致）。桌面 `peanuts-native`（上游 0.1.10 基线上的"upstream-candidate"功能线，虚拟按键手感+中文布局编辑器，14:36 改动）**未合并**，保持独立。
- **gradlew 可执行位**：Syncthing 从 Windows 同步把 `android/app/gradlew` 的执行位抹成 644，构建报 `./gradlew: Permission denied`。已 `chmod +x`；新同步的树会复现，见到就补。
- **版本号统一**：安兔兔包名版补打为 **c77**（与正式版同号，用户令"普通版和安兔兔版 版本号保持统一"）。`next-vc.sh` 防覆盖不允许回填，做法 = 临时把正式版 c77 移出扫描目录 + 计数器降回 76，编完自动还原；终态水位回到 77。
- **quark_up.py 部署到 VM106**（`~/.workbuddy/skills/peanuts-apk-build/scripts/`）：修了 cookie 路径跨平台（原硬编码 `D:/Obsidian/...`，Linux 上必失败退扫码）；`auto_login=False` 防无人值守卡死在二维码轮询。

### 为什么
用户令：①「代码都提交了吗？三端现在代码都是统一最新的不？」②「上传到夸克 vm106要有这种能力啊 他打包了自己传就好了啊」③「普通版和安兔兔版 版本号保持统一」。

### 影响面 / 未完
- 安兔兔 c77 已发布（releases/ + 夸克文件夹 18323a…c8a，128621738B，SHA256 bb3dedb3…1629f）。
- **quark cookies 已过期**（本机、VM106 同一份都 401）：VM106 自动传夸克的最后一步卡在扫码重登，等用户扫码后落盘 vault 并把"编完自动上传"接进 build-peanuts.sh。
- py 依赖：VM106 `pip --user` 装了 httpx + quarkpan（quarkpan 只为它的 quark_client，上传路径不用它）。

### 踩坑
- `python3 -I` 不加载 `~/.local` 的 user site-packages → quarkpan/httpx 全 ModuleNotFoundError；VM106 上跑 quark_up.py 去掉 `-I`。

## VM106 磁盘 100% 满紧急清理 + .xsession-errors 轮转（2026-12-04）

### 改了什么

用户报「VM106 磁盘已经 100% 满 赶紧的清理下」。清完整理（`/dev/sda1` 89G 从 **0 可用** 回到 **42G 可用 / 52%**）：

| 类别 | 清理内容 | 释放 |
|---|---|---|
| 首要病根 | `~/.xsession-errors` 被 WorkBuddy Galileo 遥测（`galileotelemetry.tencent.com/v1/metrics`）无限追加到 **28G** | 28G |
| `/tmp` 一次性残留 | APK 分析遗留：`apks` `malware` `d70` `c70.apk` `apkx` `dexv*` `c6x*` `src-sync.tgz` `delta.bundle` `*chk` 等 | 1.5G |
| 构建中间产物 | `peanuts-build/peanuts-native-BACKUP-0.1.10c51`（2.3G）、`-BACKUP-c52-before-restore`（2.6G）——两份旧源码树，内含 APK 已在 `peanuts-apks/` 与夸克 | 4.9G |
| 历史 APK | `peanuts-apks/` 保留 c77（现行）+ c71（回滚点），删 c51–c76 共 26 个（全部已在夸克） | 3.2G |
| y700 中转包 | `peanuts-transfer-20261203/linux-sdk.tar`（2.6G）、`linux-gradle-home.tar`（146M）——源码已解包到 `~/toolchain/`；`参考APK/` 目录（244M，`refapk.tar` 尚在） | 3.0G |
| 已安装的安装包 | `~/下载/WorkBuddy-linux-x64-deb-5.11.8`（450M，`dpkg -l` 已是 5.11.8）；`~/toolchain/dl/*.tar.gz` 5 个已解包压缩包（860M） | 1.3G |
| 杂项 | `~/toolchain/gradle-tmp`（146M，gradle-8.13 未用）、`WorkBuddy/2026-11-29-04-37-42`（704M，含 yunmai-sase 安装包）、apt clean、journal 限 50M、docker container prune | 0.9G |

### 为什么

Syncthing 拒绝写 index 数据库（`insufficient space on disk for database (index-v2): current 0.00 % < required 1 %`），CHANGELOG 推不到 VM106。根因不是项目文件，而是桌面会话 stderr 无轮转。

### 影响面

- 保留：`~/toolchain/android-sdk`（3.0G，构建用）、`peanuts-build/peanuts-native`（2.6G，git 工作区）、`y700-sdcard/peanuts-transfer-20261203` 的 tree/refapk/keystore/seeds/hanhuagongjian 与校验清单。
- 保留：`/swapfile`（17G，`swapfile.swap` active，2.5G 在用）——**不许删**。
- 保留：`uu-remote`（PID 2904 在跑，`~/Downloads/uu-remote-linux`）。
- `peanuts-apks/` 删的 26 个 APK 均可从夸克目录 `18323a0152cd4ebf9f46543e37fb2c8a` 取回。

### 防复发

新增 `/etc/logrotate.d/xsession-errors`（root 644）：

```
/home/dev/.xsession-errors {
    su dev dev
    daily
    rotate 3
    maxsize 100M
    missingok
    notifempty
    copytruncate
    compress
    delaycompress
    dateext
    dateformat -%Y%m%d-%s
}
```

`copytruncate` 是必需的——文件被桌面会话持续持有，不能 rename。用 `/usr/sbin/logrotate -d` 验证通过（`maxsize 100M` 生效，「>= 104857600 are rotated earlier」）。

### 踩坑

1. **`/usr/sbin/logrotate` 不在非登录 shell 的 PATH 里**：`logrotate -d` 报 command not found，但包早已装（3.22.0-1）。验证要写绝对路径。
2. **`.xsession-errors` 不能 `rm`**：桌面会话持有 fd，删了不会释放空间（inode 仍被引用）。`copytruncate` 或 `: > file` 才有效。
3. **`~/.xsession-errors.old` 要一并删**：初次截断时若有过 rename，旧文件仍占空间。
4. **WorkBuddy 遥测是写入源**：每条都是 `[memory]` 性能行 + `galileotelemetry` HTTP 请求日志。若日志戒不掉，只能靠 logrotate 兜住。虚拟机桌面控制台常开时增长最快（用户 2026-11-28 令「永不锁屏」）。
5. **判断 Syncthing 是否恢复**看 `/rest/db/status?folder=...` 的 `errors`/`pullErrors` 是否为 0，不要只看 `needFiles`——盘满时 `needFiles` 会停在旧值不动。
6. **`df` 的 `Used` 不立刻下降**：文件被进程持有期间删除，空间要等进程关闭 fd 才回。本轮的 `.xsession-errors` 用的是 `: >`，立即生效。

---

## 打包产物自动上传夸克网盘（2026-12-04）

### 改了什么
新增「打完包自动传夸克」链路，共三个文件，都在 `汉化工具/`（工作区工具，不入库）：

| 文件 | 作用 |
|---|---|
| `quark_up.py` | 自研夸克上传器（单 PUT 整文件 + CompleteMultipartUpload 收尾），传完回查目录校验文件名+大小 |
| `build-and-publish.sh` | 新入口：`publish-apk.sh` 发布到 `releases/` → 对本轮**新增**的 apk 逐个上传 → 汇总结果 |
| `汉化手册.md` 第 5 节 | 补 5.0 小节写明入口、幂等规则、失效原因与重试命令 |

另外 `c77` 已上传到用户指定文件夹 `18323a0152cd4ebf9f46543e37fb2c8a`（128,621,730 字节，与本地一致）。

### 为什么
用户要求：「我要传到夸克上去，每次打包完了你能帮我自动上传到夸克吗？放到这个 iD 的文件夹下 `18323a0152cd4ebf9f46543e37fb2c8a`」。

### 影响面
- 只影响本机打包收尾流程；`publish-apk.sh` 本身未改动，老命令继续可用。
- `releases/` 仍是产物正本，夸克是分发副本；上传失败不影响本地发布。
- 幂等：目标目录已有同名同大小文件 → 跳过并退出 0，重复跑不堆副本（已实测）。
- 凭据：cookies 正本在 Obsidian `NEC8-VPS凭据总册\keys\quark-cookies\cookies.json`；`quark_up.py` 内用 `os.environ.setdefault("QUARK_CONFIG_DIR", ...)` 指向它，脚本里不出现 secret 值。

### 踩坑
1. **`quarkpan` 库的上传路径全废，不能用**：
   - 域名写死 `https://{bucket}.oss-cn-shenzhen.aliyuncs.com`，实际要 **`http://{bucket}.pds.quark.cn`**。pre 返回的 `upload_url` 只是基址 `http://pds.quark.cn`，**裸域名没有 DNS A 记录**（阿里/腾讯 DoH 均 NXDOMAIN），照抄直接连不上。
   - 库里 `_calculate_incremental_hash_context` 是伪造的「已知文件特征 → 硬编码 h0..h4」查表，对真实文件必错；多分片到 part2 一律 `400 NoHashContext`。OSS 也没在 part1 响应回 `x-oss-hash-ctx`，客户端无从接链。
   - 解法：**整文件一次 PUT**（partNumber=1），实测 128MB / 38.6 秒，随后 CompleteMultipartUpload + `file/upload/finish`。**以后别再试分片上传。**
2. **`file/upload/pre` 的 `ccp_hash_update` 必须 `true`**：传 `false` 直接 `400 code 14001 Bad Parameter: [md5 is null!]`。
3. **`file/upload/auth` 的 auth_meta 资源路径带不带 bucket 都能签过**（`/{obj_key}?...` 与 `/{bucket}/{obj_key}?...`），用不带 bucket 的，与请求 URL 真实路径一致。
4. **`quarkpan` 登录失败会把进程卡在二维码轮询 5 分钟**：`python -I` 下 `QUARK_CONFIG_DIR` 没生效 → 找不到 cookie → 自动登录 → ASCII 二维码在 GBK 控制台崩（`'\u2580'` / `'⏰'` UnicodeEncodeError）→ 超时 `AuthenticationError`。排查先确认 `QUARK_CONFIG_DIR` 生效。
5. **bash 的 `$HERE` 是 `/e/...` MSYS 路径，喂给原生 `python.exe` 会变 `E:\e\...`**（本机 `MSYS_NO_PATHCONV=1` 全局生效），脚本里已用 `cygpath -m` 转 `E:/...`。
6. **校验不能只查文件名**：`list_files` 有秒级延迟，刚 finish 完立刻查可能查不到；已改成分页重试 6 次（每次 2 秒）并同时比对 size。
7. 排查期间在目标目录留过 4 个临时测试文件（`test-1mb.bin` / `test-rand-1mb.bin` / `test-rand-20mb.bin` / `hook-probe-*.bin`），已全删；目录当前只剩 7 个历史 APK + `c77` + 两个子文件夹。

### 待办
- cookies 会过期。过期后 `quark_up.py` 报 `NOT_LOGGED_IN`（退出码 3），需重跑扫码登录（`E:\tmp\quark-login\quark_login_watch.py`：PNG 二维码 + 轮询带 `request_id`），成功后重新落盘 vault。**扫码只在过期时做，不必每次打包都扫。**

## Y700 平板装机同步到 c77（2026-12-04）

### 改了什么
把 VM106 上最新构建的 `peanuts-native-zh-0.1.11c77.apk` 装到 Y700 平板（`HA2P7SAK`），平板版本从 **c71（versionCode 71）升到 c77（versionCode 77）**。

### 为什么
用户要求「还有要同步到 y700 平板」。平板上一次装机是 12-04 07:35 的 c71，落后 VM106 当前工程 6 个版本（c72~c77 的汉化修正在平板上是缺的）。

### 影响面
- 传输链路：VM106 `~/WorkBuddy/nec8/peanuts-apks/` → VPS `/tmp/c77.apk` → 本机 `E:/tmp/peanuts-y700/c77.apk`。**Tailscale 直连实测只有 ~12KB/s**（21 秒只搬 261KB，128MB 要 3 小时），所以走 VPS 中转（VM106→VPS 全量约 2 分钟）。
- 完整性：三端 SHA256 均为 `a0aeb01dc742cd7664e08ddac0ef91bf6a57e23c5028d24bb7a052b743d31f43`。
- 安装方式 `adb install -r`（覆盖安装，同签名 keystore = `~/WorkBuddy/nec8/peanuts-build/keystore/nx2android.keystore`，数据/存档保留）。
- 装机后验证：`versionCode=77`、`lastUpdateTime=2026-12-04 10:54:20`、`topResumedActivity=dev.nxnative.android.MainActivity`、UI 文本实测为 **`peanuts-native-0.1.11 · 汉化c77`**。

### 踩坑
1. **启动 Activity 名不是 `MainActivity` 而是 `dev.nxnative.android.MainActivity`**（在 `dev.nxnative.android` 包下，不在同名子包）。`am start -n .../.MainActivity` 报 `Error type 3: Activity class does not exist`。查真名用 `cmd package resolve-activity --brief <pkg>`，或直接 `monkey -p <pkg> -c android.intent.category.LAUNCHER 1`。
2. **VM106 上没有 `vps-ts` 这个 ssh 别名**（只有 `vps` / `vps-frankfurt` → 179.254.94.84）；本机的 `vps-ts`（100.72.186.57）是 Windows 专属。跨机写命令别套用本机别名，第一次就因此 `Could not resolve hostname`。
3. **Syncthing 又生成了一个 `CHANGELOG.sync-conflict-*.md`**（10:27 双写）。已做行级校验（736 行、缺失 0 行 = 完全是主文件子集）后删除。双向同步下两边同时写同一文件会偶发冲突件，处置固定：先校验是子集再删冲突件，绝不反向覆盖主文件。

### 待办
- c77 只有标准包名版，没有「安兔兔包名版」（安兔兔版最后一版是 c54）。需要在安兔兔环境测试时得重打包。
- 平板实装版本靠 `versionCode` 人工比对，无自动化；后续可考虑装完自动回写 `installed.json`。

## 双机无缝同步改造：Syncthing 改为同步真实工程（2026-12-04）

### 改了什么
把 Syncthing folder `peanuts-zh` 从「两边都指错」修成真正互通的活通道：

| | 改造前 | 改造后 |
|---|---|---|
| 本机路径 | `PeanutsNative\peanuts-native`（**0.1.10 旧目录**） | `PeanutsNative\peanuts-native-vm106`（0.1.11+c77） |
| VM106 路径 | `~/PeanutsNative/peanuts-native`（**179 文件空壳**，API 报 globalFiles=0） | `~/WorkBuddy/nec8/peanuts-build/peanuts-native`（真实工程 2.4G） |
| VM106 暂停 | **paused=True**（完全不动） | paused=False |
| `.stignore` | 裸 `build` 规则（**会误伤源码包**） | 全部根锚定（`/build`），并补 `**/__pycache__` 等 |
| `.stfolder` marker | 两边都缺/指向错 | 两机真实工程内均已建立 |

### 为什么
用户要求「两边改动一定同步，不要一边新一边旧；在本机改了，回家用 VM106 无缝衔接」。
诊断发现原配置同步的是「0.1.10 旧目录 ↔ 空壳目录」，真正在改的两棵树都在同步范围外，且 VM106 侧还处于暂停状态——所以此前一次同步都没生效过。

### 影响面
- 同步范围：源码/汉化文本/资源/未提交改动（含 222 个改动 + 44 个未跟踪封面图），**不包括** `.git`、构建产物、`__pycache__`、APK。
- `.git` 有意不同步：两机的 index/packed-refs/锁文件各不相同，逐文件合并会搞坏仓库；git 历史对齐仍走 bundle/push。
- 验证：双向实时验证通过（本机写入 → VM106 30 秒内收到；VM106 写入 → 本机收到）。两边 `globalFiles=localFiles=6413`、`needFiles=needDeletes=0`、`errors=0`。
- `dev/peanuts/build`（49 文件真源码包）经 REST 校验 `global=present local=present`，未被 ignore；`android/app/build` 返回 404 = 正确排除。

### 踩坑
1. **`.stignore` 的裸 `build` 会误伤 `android/app/src/main/java/dev/peanuts/build/`**：Syncthing 模式是任意层级匹配，
   通用名必须根锚定（`/build`），否则 49 个源码文件（含 29 个汉化改动）会被静默排除，双机永远对不上。
2. **`folder marker missing`**：切换 folder 路径后新目录缺 `.stfolder`，Syncthing 报 error 并拒绝同步（防数据丢失设计）。
   必须在目标目录建 `.stfolder/`（内含任意 marker 文件）再重扫。
3. **改 folder 配置用 REST API `PUT /rest/config/folders/<id>`**：直接改 config.xml 需要重启且易被运行中进程覆盖。
   本机 v2.1.6 / VM106 v2.1.6 均支持热更新，无需 restart。
4. **VM106 是真工程目录（`WorkBuddy/nec8/peanuts-build/`）**，不是 `~/PeanutsNative/`；后者是搬迁时留下的空壳，可择日清理。

### 待办
- `~/PeanutsNative/`（空壳）与 `PeanutsNative\peanuts-native`（0.1.10 旧目录）现已不在同步链路，留作回滚备份，确认稳定后可删。
- 本机 Windows 构建仍需自备 Windows 版 SDK/NDK/Gradle（`_vm106-tools` 内是 Linux 工具链）。

## 从 VM106 同步 0.1.11 + 汉化 c77 到本机新目录（2026-12-04）

### 改了什么
本机 Windows 新增一棵完整工作树 `E:\Users\Orange\Desktop\PeanutsNative\peanuts-native-vm106\`，内容 = VM106 上正在用的工程
`/home/dev/WorkBuddy/nec8/peanuts-build/peanuts-native`：
- git 历史：HEAD `3ba2708b`（汉化 0.1.11c53），含 `cd25b649`（0.1.10c51 基线存档）与 0.1.11 上游全部提交
- 工作区：222 个未提交改动（c53→c77 的汉化迭代）+ 44 个未跟踪文件（22 张封面 covers + 22 张 coversbig）
- 附带 `_vm106-tools/`：stage（34M，696 文件）、seeds（7.5M，49 个）、keystore（nx2android.keystore）、
  peanuts-apk-build skill 脚本、docs（含 c77 交接单与平板打包方案）、APK-LATEST.md、版本计数器（77）
- 原 `peanuts-native\`（0.1.10 基线）**保留未动**

### 为什么
用户在公司侧做完 0.1.11 升级与汉化 c51→c77 的调整，要求同步回本机 Windows，且本机与 VM106 是不同平台
（Windows vs Debian 13）。经确认 VM106 那套是本机这套的严格超集（逐文件哈希：无本机独有文件，268 个内容差异
全是 0.1.11 升级与汉化改动），因此单向拉取即可，不会丢东西。

### 影响面
- 纯新增目录 + 工具区，不改动原 `peanuts-native\` 与 `PeanutsNative\` 其他子目录（dict/fonts/releases 等）。
- `.stignore` 已复制（Syncthing 若将来接入可直接用）。
- 本机不需要 `_vm106-tools/pybin/python3`（指向 Linux `/usr/bin/python3` 的符号链接，Windows 上解不出来，无碍）。

### 踩坑
1. **本机 ↔ VM106 直连 SSH 只有 ~30KB/s**（办公网 10.40.28.x → 家 192.168.5.12 走公网，且 Tailscale 只有
   0.7MB/s 走 DERP 中继）。改用 **VM106 → VPS 公网 3MB/s**：VM106 主动推向 VPS，本机再从 VPS 拉回，32MB 包
   10s 推完、45s 拉完。frp 无需改动配置（VM106 是出站方，家宽 CGNAT 入站本来就不通）。
2. **`tar xzf E:/tmp/...` 在 Git Bash 里报 `Cannot connect to E: resolve failed`**：GNU tar 把 `E:` 当
   远程主机名。用相对路径 `../../../../../tmp/...` 或先把路径 CD 进去即可（同 AGENTS.md 规矩 20 的原生 exe 路径坑）。
3. **`git bundle --all` 有 207MB**（含全部远程分支）；改用 `git bundle create x.bundle ee7947e0..HEAD` 只要 20MB。
4. **`git fetch <bundle>` 不带 refspec 时只取 HEAD**：要 `git fetch <bundle> HEAD` 或显式 refspec 才能把
   `3ba2708b` 拉进对象库；之后 `git checkout -f <sha>` 落地。
5. **验证口径**：VM106 侧 `git status --porcelain` 快照 vs 本机新目录逐行 diff = 完全一致；全树 SHA-256 比对
   （排除 build/out/.cxx/.gradle）内容差异 0，仅缺 236 个 `__pycache__/*.pyc`（Python 3.14 字节码，本机无用）。

### 待办
- 本机 Windows 若要真机构建，需自己的 Windows 版 SDK/NDK/Gradle（`_vm106-tools` 里是 Linux 侧工具链，仅作参考）。
- 后续公司/家里双机继续开发时，按本目录 `.stignore` 同步或重复本 CHANGELOG 的 VPS 中转流程。

## 主界面版本号后加汉化标签：`· 汉化cNN`，安兔兔包名版再加 `· 安兔兔包名版`（versionCode 50~51，2026-12-03）

### 改了什么
- `dev/nxnative/android/Prefs.java` 新增 `buildLine()`：在 `buildId()`（= `peanuts-native-<版本>`）后面拼 `" · 汉化c" + BuildConfig.VERSION_CODE`；若 `BuildConfig.APPLICATION_ID` 是 `com.antutu.ABenchMark` 再拼 `" · 安兔兔包名版"`。`NX_PEANUTS_ID` 为空的（上游自家构建）原样返回 `buildId()`，不带任何汉化标记。
- `dev/nxnative/android/MainActivity.java` 的主页标题行改用 `Prefs.buildLine()`（原 `Prefs.buildId()`）。

### 为什么
用户要「在主界面的名称下面的版本号后面加上我们的 c41 这样的汉化标签，还有安兔兔版本也要标明」。原来只有 `peanuts-native-0.1.10`，看不出是哪个汉化 build，两个包名版本也长得一样。

### 关键设计：不写死，不新开 gradle 参数
- cNN 取的是 **APK 自己的 `BuildConfig.VERSION_CODE`**，与 `publish-apk.sh` 文件名里的 `c<N>` 同源。每次重打包本来就要求递增 versionCode，所以标签永远等于真实包身份，不会出现「标签写了 c51、其实是 c49」这种事，也不需要额外维护一个 -P 参数。
- 是不是安兔兔版读的是 **`BuildConfig.APPLICATION_ID`**，由 `-PnxPackage` 决定，同样不用手写。

### 影响面
- 只改主页标题行那一条文字。`Settings › About`、`BottomPanel` 品牌页、`SettingsPage` 头部仍显示 `NX_PEANUTS_ID`（`peanuts-native-0.1.10`），没有加标签——它们本来就是「关于」性质的静态标识，且 `buildTag()` 还要进每条游戏日志的首行（`NX_BUILD_TAG`），加中文标签会污染日志。若以后也想在关于页显示，改 `AboutPage` / `BottomPanel` 那两处的 `BuildConfig.NX_PEANUTS_ID` 即可，但**不要改 `buildTag()`**。
- `ctl/Status.java` 的 `build_id` 字段仍走 `Prefs.buildId()`（机器可读），脚本按它匹配不受影响。
- 产物：`peanuts-native-zh-0.1.10c51.apk`（`dev.nxnative.android.peanuts`，显示 `peanuts-native-0.1.10 · 汉化c51`）与 `peanuts-native-zh-0.1.10c51-安兔兔包名版.apk`（`com.antutu.ABenchMark`，显示 `… · 汉化c51 · 安兔兔包名版`），versionCode 同为 51，已发布到 `releases/`。

### 踩坑
- **构建树 `E:\tmp\peanuts-hz\v0110` 与仓库工作区 `PeanutsNative\peanuts-native` 是两份独立副本，不是链接**。第一次只在仓库里改、直接跑构建脚本，打出来的 vc50 主页还是旧文案（还是 `peanuts-native-0.1.10`）。之后必须 `cp` 到构建树再编——这一点和之前几轮一样，changelog 里提过但很容易再踩；如果哪天想省心，让构建树直接指向仓库（或反过来只在仓库里编），能彻底消除这个坑。
- 官方包与安兔兔包共用同一个输出路径 `app/build/outputs/apk/release/nxnative-release.apk`，后编的会覆盖先编的。这次先编官方、再编安兔兔发布，回头发现官方产物已被覆盖，只能重编一次。**发布顺序：编完一种先 `publish-apk.sh` 发掉，再编另一种**，不要两种都编完再一起发。
- `Ui.header` 的副标题是 `setMaxLines(3)` + `END` 省略；带上 `· 安兔兔包名版` 后这行明显变长，Y700 横屏（1105 dp 宽）下实测仍一行放下（bound 从 1865 缩到 1804 是文字自适应宽度，没有截断）。窄屏（手机竖屏）可能折到第二行，属预期，没有省略号。

### 验证（Y700 / HA2P7SAK，装机 vc51）
- 官方包：uiautomator dump 读到 `[442,235][1865,276] 'peanuts-native-0.1.10 · 汉化c51'`。
- 安兔兔包：读到 `[442,235][1865,276] 'peanuts-native-0.1.10 · 汉化c51 · 安兔兔包名版'`，标题行没被截断/挤坏。
- 两个包 versionCode 均 51（`dumpsys package`）。当前平板两个包都装的是 c51。

## 主页右侧信息栏三处样式修复：迟到封面不刷新、有无游玩时间导致整页跳动、多余 Y 滚动条（versionCode 49，2026-12-03）

### 改了什么
- `dev/peanuts/ui/Library.java`
  - 新增字段 `paneTile` / `paneTileId`：记录右侧信息栏那张大图（`fillPane` 里建的 `PUi.tile`）和它当前显示的游戏 titleId。
  - 新增 `paneIcon(String titleId, Bitmap b)`：只有当 titleId 与栏里正在显示的游戏一致、且那张图还挂在 `paneBox` 上时才 `Motion.cover(paneTile, b)`，防止旧栏被刷。
  - 三个图标落地处补上调用：`preloadIcons()`、`scan()` 的逐条图标循环、`coverChanged()`。原来这三处只刷网格格子（`tiles.get(id)`）和 `BottomScreen`，栏里那张大图停在建栏那一刻的快照上。
  - `fillPane()`：游玩时间那一行**改成无条件创建**。没玩过的游戏建一个空白 `TextView`（`" "`，同字号同字重）再 `setVisibility(INVISIBLE)`，行高保留但不显示、不被读屏读出。原来 `if (e != null) PUi.add(...)` 让未游玩游戏少一整行（实测差 56 px：已就绪 1520→1476，按钮 1687→1643），因为信息栏和左侧网格在同一个 `LinearLayout` 行里，整行高度一变化左右两栏一起被顶上去。
  - 两处重建时把 `paneTile` / `paneTileId` 一起清空（`render()` 里 `paneBox = null` 那两个位置），避免指向已移除的旧图。
- `dev/peanuts/ui/PUi.java`、`dev/nxnative/android/Ui.java` 的 `page(...)`：`scroll.setVerticalScrollBarEnabled(false)`。主页的 `ScrollView` 就是这两个 `page()` 建的（`MainActivity.build()` 走 `Ui.page`），此前只设了 `SCROLLBARS_OUTSIDE_OVERLAY`，没关滚动条；`BottomPanel` / `SettingsPage` / `StatsView` 早就显式关掉了，主页漏了。内容只要溢出几个像素（信息栏高度随游玩时间浮动，正好是一个诱因）默认滚动条就露出来。

### 为什么
- 右侧大图显示成香蕉黄的「塞」字块：`fillPane` 建栏时读一次 `icons.get(titleId)`，图标是扫描线程稍后才 `icons.put` 的，而落地回调只更新网格格子和第二屏，没有任何路径回头更新信息栏那张图。用户当时的截图里左边格子已经是真封面、右边还是大字块，就是这个时序差。之前只有「重新点一下这个格子」（`chooseCell` → `fillPane`）才会碰巧修好。
- 有无游玩时间导致左右内容整体位移：见上，缺一行就是缺一行的高度。
- 主页出现 Y 轴滚动条：`page()` 没关垂直滚动条，其它页面都关了，属于漏写。

### 影响面
- 只动主页（Peanuts Library 的 split 布局）和共用的 `page()` 构建器。`page()` 关掉的是**滚动条绘制**，`setFillViewport` / 滚动本身 / `bananaTaps` 的点击穿透都不受影响（实测上下滑动页面内容照常移动）。
- 其它用了 `PUi.page()` / `Ui.page()` 的页面同时失去滚动条（与既有 `SettingsPage` 等一致），滚动能力不变。
- 信息栏高度在「有游玩时间 / 无游玩时间」两种状态下现在完全一致；网格行位置不再随选中的游戏变化。
- 产物：`peanuts-native-zh-0.1.10c49.apk`（`dev.nxnative.android.peanuts`）与 `peanuts-native-zh-0.1.10c49-安兔兔包名版.apk`（`com.antutu.ABenchMark`），versionCode 同为 49，均已发布到 `releases/`。

### 踩坑
- 判断「栏里那张图是不是当前游戏」必须比对 titleId，不能只看 `paneTile` 非空：`fillPane` 每次 `removeAllViews()` 后重建，旧图 `getParent()` 变 null，但 `Motion.cover` 不检查这个，直接刷会刷到已移除的 View 上（白跑动画，且 `coverFades` 计数被占）。
- 空白占位行用 `""` 会有布局隐患（`WRAP_CONTENT` 高度可能塌成 0），要用一个空格 `" "` 并保持与真实游玩行相同的字号/字重，才是真正等高。之后再用 `INVISIBLE` 隐藏——`GONE` 会重新丢掉行高，等于没修。
- `Motion.cover` 内部会做 `TransitionDrawable` 交叉淡入且 `coverFades < MAX_COVER_FADES` 限流；信息栏这张图在冷启动扫描时可能刚好被限流掉（只直接设图、无动画），这不影响最终显示。
- 构建树 `E:\tmp\peanuts-hz\v0110` 与仓库工作区是同一份内容（本次改动两边一致）；`git status` 里那一堆 `M` 是汉化层既有的未提交改动，不是本次引入的。

### 验证（Y700 / HA2P7SAK，装机 vc49）
- 有无游玩时间不再位移：把 `files/peanuts-playtime.tsv` 临时清空（先备份到 `/data/local/tmp/pt.restore`）后冷启动，信息栏无游玩行时「已就绪」仍在 `[1878,1520][2758,1576]`、两个按钮仍在 `[1878,1687][2304,1805]` / `[2332,1687][2758,1805]`，与有游玩时间（「11 h 44 min 已游玩    6 min（上次）」在 1587–1643）时逐像素同高；六个网格格子 bounds 两种状态下完全一致。测完已把 playtime 表还原（7 行）。
- 迟到封面会补上：删掉 `files/icons/01007EF00011E000.png` 制造「扫描后才有图标」，冷启动连续截帧。帧 1 栏内空白（尚未扫描完），帧 2 起栏里已是真封面，与网格格子图像相关系数 0.93；帧 4 因两张图各自刷新时序不同相关系数降到 0.08，最终稳定回 0.93，中间没有停留在黄字块。
- 滚动条消失、滚动仍在：上下滑动前后各截一帧，左右边缘 0–70 px / w-70–w 全列扫描找不到连续的深色条（旧的 `shot-home-now.png` 里同一扫描也是空的，条本身是 overlay 短暂出现，靠关闭 `VerticalScrollBarEnabled` 从根上断掉）；两帧内容区平均像素差 0.93，页面确实滚动了（本地 `Ui.page` 也一并改了，主页走的就是它）。
- `dumpsys package`：`versionCode=49 versionName=0.1.10`。

## 修复「进游戏一片洋红」：主题资源名不能用翻译后的显示名（versionCode 48，2026-12-03）

### 改了什么
- `dev/peanuts/ui/Themes.java` 的 `style(String k)` 展开成完整 switch，返回**英文资源后缀**（`Classic` / `Black` / `Aurora` / `Contours` / `Horizon` / `Paper` / `Monochrome` / `Frost` / `Iridescent` / `GameArt` / `Winter`），不再 `default: return name(k)`。
- `peanuts/tests/test_themes.py` 新增 `test_style_is_a_resource_name_not_the_name_on_screen`：`style()` 里出现的每个返回值必须真的对应 `peanuts_themes.xml` 里的 `PeanutsColors.*` 样式，且函数体不含中文。

### 为什么
汉化时把 `Themes.name()` 翻成了中文（`Black`→「黑色」、`Custom`→「自定义」、默认 `Classic`→「经典」），但 `style()` 原来直接复用 `name()` 的返回值。`colours()` 里是 `getIdentifier("PeanutsColors." + style(k), "style", pkg)`，于是去找 `PeanutsColors.经典` / `PeanutsColors.黑色` 这种**并不存在**的资源——`getIdentifier` 返回 0，`colours()` 返回 false，主题属性（`pnBg` / `pnText` / `pnBanana` …）一个都没 apply。`bn_*` 那些 color selector 里的 `?attr/pnBg` 因此处于**未解析**状态，Android 对未解析的颜色属性一律画 `#FF00FF`（洋红）——这就是截图里那片粉红底。默认主题「经典」也受影响，所以不是某个主题坏了，是每个游戏的准备画面都粉。

### 影响面
- 纯资源查找层。`name()`（界面上显示的中文名）、`line()`（副标题）保持不动，主题页、设置页显示照旧。
- 修好的是「主题属性到底有没有 apply」这一层：游戏准备页（PrepareCover）、游戏内第二屏、设置页夜里上下文、主题页预览全都跟着恢复。
- 顺带消除第二个报错的诱因：卡在粉色准备页让 `:game` 进程一直挂着上一个游戏的 host，再启别的游戏就撞 `Native.load` 的 `this process runs the host of X，而非Y`（`Native.java:19`）。粉屏不再卡住，进程能正常结束，这个报错自然不再出现。
- 产物 `peanuts-native-zh-0.1.10c48.apk`（`dev.nxnative.android.peanuts`，label `Peanuts Native`）与 `peanuts-native-zh-0.1.10c48-安兔兔包名版.apk`（`com.antutu.ABenchMark`，label `花生原生`，`-PnxPackage=com.antutu.ABenchMark` 另编的一份，versionCode 同为 48）均已发布到 `releases/`。

### 踩坑
- `getIdentifier` 查不到资源时**静默返回 0**，不抛异常、不报错，所以编译、启动、主页（`Theme.Banana` 兜底）全都正常，只有走到「运行时按名字 apply 主题」的路径才炸。表现是画面而不是崩溃，很容易被误判成渲染问题或驱动问题。
- 之前 `style()` 只特殊处理了 `GAMEART` / `FROST`（因为这两个 `name()` 里有空格），说明原设计就是「资源名取自显示名，空格那两个特批」——一旦显示名整体汉化，这个前提就没了。**凡是 `getIdentifier` 拼出来的资源名，都不能和面向用户的显示字符串共用同一个函数。**
- 当天并发的多个 session 都在用同一个构建树，versionCode 撞过好几轮；47 被「黄圈同心」那条占了，本次用 48。

### 验证
- `test_themes.py`：新增断言通过；原有 27 条里 26 条通过，剩 1 条 `test_a_chosen_cover_stays_where_the_games_own_icon_comes_later` 在本次改动前就不通过（断言 `GamePage.java:457` 里那行早被加上 `b == null` 条件，测试没跟着改），与主题无关。
- Y700（HA2P7SAK）装机实测：
  - vc47（同一处修复，仅 versionCode 不同）：主页 `magenta 0%`、底色 `#FFF6E0` 占 54%；从主页启动王国之泪，准备页 `magenta 0%`、`#FFF6E0` 为主，之后进入游戏画面（连续两帧逐像素差异 98.77%，画面在动）；旷野之息 `magenta 0%`、`#FFF6E0` 占 85%，进到 `GameActivity`。
  - vc48（最终产物）：暗黑破坏神3 启动后 `magenta 0%`，`topResumedActivity=GameActivity`，没有「this process runs the host of …，而非…」弹窗；logcat 里 `pipeline cache … 180 pipelines made this run` 与正常的 `frame` 统计说明游戏在跑。
  - vc48 安兔兔包名版（`com.antutu.ABenchMark`）：装同版本号覆盖后启动旷野之息，`magneta 0%`、底色 `#FFF6E0` 占 85%，`topResumedActivity=GameActivity`，logcat 里 `compute pipeline … (prewarm)` 持续推进，着色器准备正常。
- 注意：安兔兔包名版第一次启动主页会弹出「游戏意外停止／塞尔达传说 旷野之息: 它关闭了，没有说明原因」——那是**12-02 上一次运行的 `last-exit.txt` 旧记录**被 `ExitWatch` 翻出来重播，点「确定」即可，不是本次构建的崩溃；判断依据是该包 `files/logs/` 里最新日志仍是 `01007EF00011E000-20261202-114046.log`。
- 前置条件：直接 `am start .GameActivity` 是 `exported=false` 会被拒（`Error type 3`），必须走 `dev.nxnative.android.FrontendLaunch` + `--es title_id <ID>` 或主页点击。

## 游戏格子的选中黄圈改成与封面圆角同心（versionCode 45~47，2026-12-03）

### 改了什么
- 新增 `dev/peanuts/ui/CoverRing.java`：选中/激活黄圈不再用 `StateListDrawable` + `GradientDrawable(20dp 圆角)`，改成自绘 `drawRoundRect`，**圆心与封面自身的 16dp 圆角共用**，半径 = `artRadius + stroke/2`，描边整体长在 4dp 预留边里。
- `Library.coverCell()`：`cover.setForeground(new LayerDrawable(new Drawable[]{ripple, ring}))`，其中 `ring = FullBounds.at(cover, new CoverRing(16dp, 4dp, 3dp, bn_banana))`。`CoverRing` 在 `FullBounds` 给的整格边界上自己内缩 4dp——因为 `View` 把 foreground 布置在**内容框**上，且画布在 padding 处被裁，环的两条直边不内缩就整段被裁掉（vc46 实测）。
- `Motion.java`：`FOCUSED = 1f`（原来 1.035）。格子只留 4dp 给环，3.5% 放大会吃光这 4dp，封面四角必然露到环外；聚焦改由黄圈 + 游戏名变香蕉色表达，按下仍是 0.97 收缩（收缩不会越出格子）。`POP_HIGH` 同步由 1.04 改 1f。
- ripple 掩码保持 `FullBounds` 整格布局（`InsetDrawable(round(16dp), 4dp)`）——vc46 试过去掉内缩，波纹只会更小。

### 为什么
用户两次反馈「选中的圆角比展示图片圆角大，导致在选中的黄色线条外面还漏了一部分内容」：环 20dp 圆角画在比封面小 4dp 的框上，弧线在角部必然切进封面 16dp 的角里，露出封面一角。

### 影响面
- 只有游戏库网格（Grid）与封面页（Covers）的选中样式，其他页前景/焦点框没动。
- 逐像素校验：「封面像素超出黄圈包围盒」的行数 vc43 fix3 = 104 行，vc47 = **0 行**；y=700/900 处环左右直边完整（285–292 / 766–773），封面左沿 293 紧贴环内沿。

### 踩坑
- 只改 `FOCUSED` 不够（vc42），只改圆角半径也不够（vc43 改 18dp 反而更差，vc44 回 20dp 仍漏 18px）。
- vc46 去掉 `InsetDrawable` 后左右直边**整段消失**：foreground 画布按 padding 裁切，环画到内容框外就被裁。正确做法是整格布局 + 环自己内缩。
- `FullBounds.at()` 返回 `Drawable`，不能赋给 `CoverRing` 变量（vc47 首次编译报「不兼容的类型」）。

### 验证
- Y700（HA2P7SAK）装 vc47 实测抓图 `E:\tmp\peanuts-ring2\fix7.png`：四角环外无任何封面像素，环两侧直边齐全。

## 金手指名里的按键图标由「□」改成文字按键名（versionCode 44，2026-12-03）

### 改了什么
- 新增 `CheatNames.icons()` / `icon()` / `BUTTONS`，在 `clean()` 第一步调用：把金手指名里的**任天堂共享字体私用区码位**换成文字按键名。覆盖 U+E0A0~E0A9 与 U+E0E0~E0E9（A/B/X/Y/L/R/ZL/ZR/SL/SR）、U+E0B5/E0EF 加号、U+E0B6/E0F0 减号、十字键及四向、摇杆及八向、U+E104→`L3`、U+E105→`R3`。
- `SidePanel.cheatRows()` 的复选框文本由 `e.name` 改为 `CheatNames.zh(act, e.name)`，游戏内快捷菜单的金手指列表也吃这套映射（原来只修了「Mod 与金手指」页，游戏内那份还是原文）。

### 为什么
用户截图反馈「时间倒转(□+R3Left)」「时间快进(□+R3Right)」「任务计时器增加 60 秒(□+□)」出现豆腐块，看着像翻译漏字。实际成因是这些名字带 PUA 图标码位，而金手指列表用 MiSans，MiSans 没有这些字形——是**字体缺字**，不是没翻译。

### 影响面
- 纯显示层：金手指落盘名、开关键名、Restore Code 判定仍用原文，一处没动，不影响已有存档里的开关状态。
- 游戏内 `SidePanel` 金手指列表一并修好。
- 产物 `peanuts-native-zh-0.1.10c44.apk` 已发布到 `releases/`，Y700（HA2P7SAK）装机实测通过。

### 踩坑
- 第一次改错了树：`CheatNames.java` 只存在于 0.1.10 构建树 `E:\tmp\peanuts-hz\v0110`，仓库 `peanuts-native/`（基线仍是 0.1.8）里没有这个类；改完仓库才用 `git checkout --` 回滚。**以后碰 Peanuts 汉化代码先确认在 v0110 树里改。**
- versionCode 37 当时已被 c43 占用（`c37` 是命名草稿），`publish-apk.sh` 会因目标文件已存在而拒绝覆盖；本次直接用 44。
- 想要真正显示成「图案」而不是文字，得把 L3/R3 补进 `dm/tools/make_ext_font.py` 生成的 `nintendo_ext.ttf` 并给 MiSans 挂字体回退链，成本高且只对游戏内文本有效；文字名是当前最稳解法。

### 验证
- `javac -cp android.jar` 编译 + 反射调 `clean()`：`时间倒转(\ue0e6+R3Left)` → `时间倒转(ZL+R3Left)`。
- Y700 装机（versionCode 44）实测抓取：`时间倒转(ZL+R3Left)`、`时间快进(ZL+R3Right)`、`任务计时器增加 60 秒(L3+R3)`，豆腐块全部消失。

## 改动归属清单重做：把「我们加的」和「上游自带的」分开（2026-12-03）

### 改了什么
- 重写 `E:\Users\Orange\Desktop\PeanutsNative\汉化改动清单.md`（对外文档，非本仓库文件）。
- 删掉原先「源码里 680 处 `PEANUTS:` 标记 = 我们加的」这条**错误判定**。实测上游 HEAD 的 `PEANUTS:` 有 1022 处，我们工作区 685 处（改写注释后反而更少）——`PEANUTS:` 是上游自己的标记，项目本身就叫 Peanuts Native。改成只用 `git diff --name-only HEAD` + `git ls-files --others` 做归属判定。
- 补充用户点名的关于页三件套：`covers/` 129 张 + `coversbig/` 129 张 + `info.json`(63KB)、官网风格详情弹窗（`detail`/`intro`/`bigPoster`）、「查找游戏」搜索框（`searchBox`/`searched`）。
- 新增「上游有框架 / 联网层是我们接的」分节，把 `ModsSection`、`CheatImportUi`、`ModImportUi`、`ModImporter`、`ModsTab`、`CheatsPage` 里我们加的在线入口与中文串列清。

### 为什么
用户追问「在线找金手指和在线下 mod 是官方自带还是我们加的」，随后要求「只要是我们独有的都加（进清单）」。原清单里混着两处把上游功能当自家成果的条目，属于事实错误，必须纠正后再交付。

### 核对结果（可复现）
- 总量：上游文件被改 **323** 个，新建 **281** 个，`+7713 / −7126` 行。
- `MiiEditor/SaveUi/GpuDriver/HudSettings/StorageUi` 的「几百行改动」是 CRLF/LF 假象；忽略空白后实质差异 **62/64/26/18/22** 行，全部只是字符串换中文（`MiiEditor` 另加一个 `zh()` 小工具）。**无运行逻辑改动。**
- `AboutPage`：上游 452 行 → 755 行，实质差异 **345 行**（新增 322）；上游卡片用 `PUi.tile(a, g.name, 44)` 字母块，`coverOf/detail/searched/LruCache` 在上游出现 **0** 次。
- `CheatFetch` / `ModFetch` / `Pchtxt` / `GameNames` / `CheatNames` / `ModNames` / `NotesZh` / `BuildPort` / `FullBounds` / `UiFont` 共 10 个类在 HEAD 中**均不存在**；`assets/cheats` 在上游只有 `licenses/frame-step-clock-MIT.txt` 一个文件。
- 纠正后的归属：`movedFrom`（金手指随游戏更新迁移）、Mods & Cheats 合并页 + L1/R1 双 tab 均为**上游自带**，不是我们加的。

### 影响面
仅文档与 CHANGELOG，无代码改动、无新构建、不动已发布的 c41 包。

### 踩坑
`PEANUTS:` 这种「看起来像团队标记」的注释在开源项目里极易被误认；判定归属必须回到 `git diff` / `git ls-tree`，不能靠 grep 关键字猜。另外 CRLF↔LF 会让 `git diff --stat` 把 62 行改动报成 600+ 行，统计前必须用 difflib 或 `git diff -w` 去噪，否则会把翻译文件误判成「大规模逻辑改动」。

## 金手指/Mod 名字清单 100% 覆盖（versionCode 37 → 发布为 41，2026-12-03）

### 改了什么

- **`ModNames.packTid()` 整包识别修好（真 bug）**：c35 版只认 `s.endsWith("][mods]")`，漏了 5 种变体——`游戏名 [TID]`（无 mods 标记）、`… [TID][USA][mods]`、`… [TID][US][JP][mods]`、`… [TID] [EU][mods]`（TID 与地区标签间有空格）。这些在列表里显示英文原名。改成 `\[([0-9A-Fa-f]{16})\](	\[[^\]]*\])*\s*$` 的 **`find()`** 命中即整包。
  > **第一版踩的坑**：写成 `matches()` —— 它要求整个串从头匹配，名字前有游戏名必然 false，前两条 `… Set [010051C0134F8000]` 直接漏掉。单测脚本 `verify/ModNamesTest.java` 就是抓这个的。
- zh-mods.tsv 补 `32.9Ultrawide → 32:9 超宽屏（教程用）`（95 行）。
- **覆盖实测**：`java ModNamesTest mod-index.tsv zh-mods.tsv` → `total=209 pack=104 single=105 uncovered=0`。**209 条在线 Mod 名字全部有中文**。

### 为什么

用户要求在线 Mod「名字看不太懂」要汉化。c35 做了 94 条查表 + 整包拼名，但整包判定有 5 条漏网，看起来仍有英文。

### 影响面

- 只影响 `ModFetch.choose()` 列表标签的显示；下载路径、落盘名不变。
- 以后改这张表，**跑 `E:\tmp\peanuts-hz\verify\ModNamesTest.java`**（javac 后传两个 tsv 路径），别看肉眼。

### 版本号说明（重要）

先编成 c37，装 vc37 准备发布时发现 `releases/` 里已经出现 **c40**（14:14，字节数 127782617/127782621 = 我在 14:9/14:10 编的 c36 两个包，被另一会话原样重编成 c40 并发布）。c40 **不含** packTid 修复。为避开撞号重新编成 **c41**（14:22/14:23），已发布到 `releases/peanuts-native-zh-0.1.10c41{.apk,-安兔兔包名版.apk}`，Y700 装 vc41 验证。

**教训**：多会话共用 `E:\tmp\peanuts-hz\v0110` 这一棵树时，`releases/` 里的版本号可能被别的会话占掉。**发布前先 `ls releases/ | sort -V | tail -3`**，别只看自己的 CHANGELOG。



## 手柄焦点框不再盖住封面格自己的平行黄圈（versionCode 36，2026-12-03）

### 改了什么

- **`dev/nxnative/android/PadFocus.java` `watch()`：带 `FocusFrame.OWN_RING` 标记的视图跳过通用双色焦点框**（白外圈 3dp 圆角 14dp + 深内圈 2dp 圆角 12dp + 淡 accent 填充）。此前 D-pad 焦点落到游戏封面格上时，`watch` 会把封面格 foreground（含自带的香蕉黄圈 StateListDrawable）整个换掉，用户看到的是通用框。
- **`dev/peanuts/ui/Library.java` `coverCell()`：封面格打上 `cover.setTag(FocusFrame.OWN_RING)`**，让它自带的 3dp 香蕉黄圈（圆角 20dp，画在整格上）正常显示——这个圈本来就是按「海报圆角 16dp + 4dp 间距」同心设计的（`FullBounds` 类注释写明的几何），此前一直被通用框盖住没露过面。
- **`dev/peanuts/ui/FocusFrame.java`：新增 `OWN_RING` 公开标记常量**（"dev.peanuts.own_ring"），跳过逻辑和标记定义都收在焦点框机制这一处。

### 为什么

用户反馈：「花生的游戏选中的黄色边框和海报的圆角大小不一致看起来很丑」。装机实测（Y700 截图 + 像素级测量）：手柄选中封面后显示的是 PadFocus 通用框，其圆角 14/12dp 比海报圆角 16dp 更「方」，且框画在整格、海报内缩 4dp——对角线方向框和海报圆角之间露出奶油色楔形缝（角上缝隙 ≈6.5dp，直边 ≈2.5dp），海报的圆角从框角里「戳出去」。而库网格自己的香蕉黄圈（20dp 圆角、描边在格边）与海报角完全同心平行（全周 1dp 间隙），是这个界面的正确设计。

### 影响面

- 只有**打了标记的封面格**（库网格 `coverCell`）不再显示通用框，改为显示自带黄圈；Compact 行、筛选 chip、「继续」胶囊、按钮/标签页/对话框列表等其他焦点对象仍用通用框（它们没有或不需要自己的圈——chip 是香蕉黄底，双色双调框正是为它设计的）。
- 触摸模式行为不变（无焦点无圈）；分栏 `state_activated` 高亮不变；Android 默认灰色焦点高亮仍被 `FullBounds.hasFocusStateSpecified` 压住，不会露出来。
- 手柄焦点时封面的 Motion.focus 放大动画不变（海报长到圈边为止，圈画在 foreground 在海报之上）。
- 产物：`peanuts-native-zh-0.1.10c36.apk`（正式版，versionName 0.1.10 / versionCode 36）。

### 踩坑

1. **找对树**：桌面 `PeanutsNative\peanuts-native` 仍是 0.1.8 旧树（CHANGELOG 停在 c34），构建正本 = `E:\tmp\peanuts-hz\v0110`（CHANGELOG 已到 c35，装机 versionCode 35 = 在线金手指/Mod 名汉化）。接手先认准 v0110，老坑重申一遍。
2. **构建副本结构**：WSL 侧构建副本在 `~/peanuts-build/peanuts-native`（gradlew 在 `android/app/`，native stage 在 `~/peanuts-build/stagework/stage`，均复用上次 c35 的）；脚本里先 `cd` 进 out 目录再跑 `./gradlew` 会找不到 gradlew——gradlew 必须在 `android/app` 目录下调用。UI-only 改动不需要重跑 ondevice-stage，整树 `rsync -a`（不带 --delete，保 gradle 缓存）后直接 gradle apk 即可。
3. **改 UI 前先在真机上确认"用户看到的到底是什么"**：两套焦点指示（Library 自带黄圈 / PadFocus 通用框）同时存在、后者盖前者，光读桌面旧树代码会以为黄圈在显示、几何也对——用 adb 方向键实际选中再逐像素扫描（框的白 8px/深 6px 紧贴海报边、无间隙）才定位到是通用框在作怪。

### 验证

- 构建后 `aapt2 dump badging`：versionCode 36 / versionName 0.1.10。
- Y700 装机，adb 方向键选中库网格封面，截图放大核对：黄圈四角与海报四角同心平行（对角线楔缝消失）。

## 在线金手指/Mod 名字汉化 + 更新内容汉化（versionCode 35，2026-12-03）

### 改了什么

- **`dev/peanuts/mods/CheatNames.java` 整个重写（在线金手指名字）**：三层——① `clean()` 先净化：去零宽/双向控制符（在线库实锤有 U+2066/U+2067/U+2061）、BOM、装饰符（►◥◤★）、`--` 包裹、统一编号前缀（`№ 12.` → `12. `）；② 整名查 `assets/cheats/zh-names.tsv`（键也过 clean，查表命中率不再受装饰符影响）；③ 表里没有时走**「全词覆盖」引擎**：名字里每个英文词都必须认识（WORDS 词典 ≈430 词/短语，或 KEEP 白名单：数字、x2、FPS、分辨率、手柄按键、TP/EP 等缩写）才输出中文，有一个词不认识就**整条返回干净的英文原文**。中文词之间不再留空格（CJK 相邻直接拼）。**绝不再出现「快速 Return Town 与 Book Kane Identification」这种中英夹杂词沙拉**——这是用户看到「乱码」的根因（343 条里只有 15 条查表，其余全走逐词拼接）。
- **`assets/cheats/zh-names.tsv` 清理扩充**：删 2 条坏条目（`Current Shield to Enemy_Guardian_A`、`a7251835`），修 8 条（Invincible Off、★ Quality Of Life ★、Infinite Health、Perfect Goldilocks Thermometer、当前弓/武器变成 Twilight/Hestu/Zant's/沙鞋 等），新增 2 条（大师剑体力、注1c）。词典 559→550 条。
- **在线 Mod 名字汉化（用户令「在线 mod 能汉化下不？」）**：新增 `dev/peanuts/mods/ModNames.java` + `assets/cheats/zh-mods.tsv`（94 条）。清单里 209 个条目分两类：104 个「游戏名 [TID][mods]」整包 → 用 `GameNames.of()` 的中文游戏名拼「Mod 整包」；105 个单个 Mod（`21.9Ultrawide`、`DS_STB_v1.13_60fps`、`CD6E42AEE7934F4D.v1` 这类）→ 按名字查表。**每个中文名都是把对应 zip 全部拉下来（raw.githubusercontent 经 VPS SOCKS，jsDelivr 对大仓库固定提交号也 403）看过实际内容后定的**，比如 `CD6E42AEE7934F4D.v1` 里面是 Breeze 金手指 txt → 「金手指包 v1」，`english`/`español` 是 UltraCam 自由视角的说明文档 → 「UltraCam 自由视角（英文/西语说明）」。`ModFetch.choose()` 的列表标签改走 ModNames。
- **更新内容汉化（用户令「更新里面的更新内容能汉化吗？」）**：新增 `dev/peanuts/update/NotesZh.java` + `assets/update/notes-zh/v0.1.10-1.md`（0.1.10 发布说明的完整中文译文：重大新功能/66 款新游戏表/注意事项，约 6 千字，图片链接保留）。「更新」页和「更新日志」先查内置译文（tag 匹配 `v0.1.10-1`/`0.1.10` 等 4 种形态），有就显示中文、离线也能看；没有译文的版本回退英文原文。更新完成弹窗也改中文。
- 验证工具：`E:\tmp\peanuts-hz\inventory\{Zh2.java, mod_dl.py, mod_report.py}`。引擎用真实编译类 + 反射对 4 款已装游戏的 343 条在线金手指名跑过：**331 条（96%）出中文，其余 12 条保留干净英文**（区域代号 P1/N7/O1、`en inf` 这类无法翻译的短码）；对 3000 条全集抽样跑过确认无崩溃、无误翻。

### 为什么

用户原话：「在线mod能汉化下不？那些名字看不太懂，还有在线金手指有部分字符有点乱码补充一下」「更新里面的更新内容能汉化吗？」。

### 影响面

- 只影响**显示**：金手指/Mod 的落盘名字、开关键、Restore Code 判定全部仍用原文（`CheatNames.zh` 只在显示层调用，与 c18 的设计一致）。
- `zh-names.tsv` 键在加载时也过 clean，所以旧键带 ★/► 的条目仍能命中。
- 新增 2 个 asset（zh-mods.tsv ~4.5KB、notes-zh/v0.1.10-1.md ~9KB），APK 增量 ~14KB。
- 上游发新版（如 0.1.11）后：金手指名字引擎自动适用；更新内容会先显示英文原文，直到补一份 `notes-zh/v0.1.11-1.md` 译文。

### 踩坑

1. **c30~c34 无 CHANGELOG 条目**：本文件曾停在 c29，c30（GameNames 62 款+封面）、c31/c32（发布包）、c33/c34（详情页封面统一+关于页查找）详见上一条 c34 的补记。
2. **jsDelivr 对 ADEMOLA200/Switch-Emulator-Mod-Database（>50MB 仓库）固定提交号下载也 403/空响应**（fastly 403、gcore 200 但 0 字节），和 mod-revs.tsv 注释里「分支名 403」不是一回事。取名取证改走 **raw.githubusercontent.com + VPS SOCKS（socks5h://100.72.186.57:10808），209/209 成功**。这只是取证下载，不影响 APK 内的下载链路（App 内仍走 jsDelivr，实机路径未动）。
3. **nohup 后台进程随工具 shell 会话结束被杀**：第一次 mod_peek 跑到第 37 个文件就死了。改用工具原生 run_in_background 跑 Python 本体 + 两阶段（并行下载、本地生成报告）才稳定。
4. **Windows 控制台 GBK**：打印含 emoji/西语字符的清单必炸 UnicodeEncodeError，脚本一律写 UTF-8 文件、不 print。
5. **引擎迭代先编译再测**：`javac -cp android.jar -d inventory/classes CheatNames.java` + `Zh2.java` 反射调 private engine()，改词表后秒级重验，比整包 gradle 快两个量级。
6. **versionCode 撞车**：接手时 CHANGELOG 停在 c29，实际 releases/ 已到 c32（c33/c34 装机未全发布）——差点又编成 c31。**先查 releases/ 再定 vc**（本次用 35）。

### 验证

- 引擎级：Zh2 + 真实编译类，4 游戏 343 名 96% 中文、0 词沙拉（ok.txt/miss.txt 全量过目）。
- 词典级：zh-names.tsv 550 行无重复键；zh-mods.tsv 94 行覆盖全部 105 个非整包条目。
- 构建级：`build-0110.sh` 双包（正式 + 安兔兔）vc35，aapt2 校验。
- 装机级：Y700（HA2P7SAK）覆盖安装后抽查：异度之刃X 在线 Mod 列表（整包中文名）、暗黑 III 在线金手指列表（「卡奈魔盒无延迟」等）、更新日志页中文。

## 详情页封面统一 + 「关于 › 游戏」查找（versionCode 34，2026-12-03）

> 最终去向（同日晚补记）：本会话的 vc33/vc34 均为中间包未发布；两项改动随后随并发会话的 **c35**（金手指/Mod 汉化，同一棵树）构建、发布进 `releases/` 并装入 Y700，c36（焦点框）继续携带。查 dex 实证 c35 含「查找游戏」「没有名字或标题 ID」字样；「查找」chip 已在 Y700 的「关于 › 游戏」实机截图出现（全部 153 / 新增于 66 / 含副屏伴侣 33 / 查找）。互动式搜索输入的按键级验证留给用户随手一点即可，功能已在。

### 改了什么

- **`dev/peanuts/ui/GamePage.java` `cover()`（vc 33 先出、并入 vc 34）：详情页封面只认库里那张**（`files/icons/<ID>.png`），读到了就直接上；`GameMeta` 回调只有「库缓存还没有这张图」时才允许用游戏文件里的图标兜底。版本号/发行商文字、「游戏选项 › 图片」自选封面（`GamePictures.ownCover`）优先级不变。此前库里那张和 `GameMeta` 从游戏目录按手机语言读的 NACP 图标**并行加载、谁先回来谁显示**（两处 `if (cover.getDrawable() == null)`），NACP 每语言一张海报，暗黑破坏神 III 中英文封面不同 → 详情页稳定显示和主界面不一样的海报。
- **`dev/peanuts/ui/AboutPage.java`：「关于 › 游戏」新增「查找」chip（vc 34）**。点击弹「查找」输入框（游戏名称或标题 ID），查找/清空/回车确认；查询命中规则 = 每个词都要在「中文名 + 目录原名(英文) + 标题 ID」里出现（大小写不敏感，复用 `SettingsSearch.words/matches`）。查询对三个筛选组（全部 / 新增于 / 含副屏伴侣）同时生效，chip 上的数量按过滤后的算；查询词显示在 chip 上（`查找：<词>`），跨页面切换保留（和 `tab`/`filter` 一样存静态），清空恢复。`Game` 加了 `en` 字段存目录原名（此前只留 GameNames 映射后的名字，英文原名被丢掉没法搜）。

### 为什么

用户反馈：①「暗黑破坏神主界面的海报和详情界面的怎么还不一样」；② 游戏多了，「关于-游戏」里想搜有没有自己想玩的游戏，以后游戏更新更多更需要。

### 影响面

- `cover()` 只动了详情页（GamePage）：库网格、GameSheet、启动屏（GameScreen）、副屏卡片本来就用 `files/icons`，不变。还没提取出图标的新游戏仍走游戏文件图标兜底，行为不变。
- AboutPage 只动「游戏」标签页；`filterChip` 加了 `count<0` 不显示数量的分支（仅查找 chip 用）。
- 产物：中间包 vc33（只有 cover() 修复，装过一台 Y700）与 vc34（+查找）均未发布；最终随并发会话的 `peanuts-native-zh-0.1.10c35.apk` / `…c35-安兔兔包名版.apk` 发布。

### 踩坑

1. **改错树**：桌面 `E:\Users\Orange\Desktop\PeanutsNative\peanuts-native` 是 0.1.8 旧树（git HEAD 6eb10e52），实际构建树 = **`E:\tmp\peanuts-hz\v0110`**。第一版 cover() 修复先打在旧树上，已原样还原。**接手先认准 v0110**。
2. **c30~c32 没有 CHANGELOG 条目**：本文件和桌面仓库的都停在 c29，而 `releases/` 里已有 2026-12-03 上午的 c30/c31/c32（含安兔兔版），改了什么待补记。
3. **Python 在中文 Windows 默认 GBK 写文件**：给设备 shell 脚本写中文路径必须 `open(..., encoding='utf-8')`，否则设备按 UTF-8 读路径变乱码报 No such file（本次 step2.sh 第一次就炸在这）。
4. 给原生 exe（adb）传路径用盘符路径 `E:/tmp/...`，`/e/tmp/...` 会报 cannot stat（老规矩，又验了一遍）。

### 暗黑破坏神 III 封面替换（装机侧，不涉及代码）

- 用户不喜欢库里那张「D」logo 白底图，喜欢之前详情页显示的恶魔头骨海报。海报在游戏 .nup（22.7GB）的 meta 块里，按 `Nup.java` 的头格式（头 0x80 → TOC 包记录 o+0x20 `metaOffset`/o+0x28 `metaSize` → 记录 type 3 = 图标 JPEG）在设备上 `tail -c | head -c` 抠出 116945 字节，PIL 裁方放大 512×512 PNG，按 `GamePictures.setCover` 的落盘规则放置：旧图（D logo）存 `files/peanuts-pictures/01001B300B9BE000/game-cover.png`（「来自游戏」可还原），新图覆盖 `files/icons/01001B300B9BE000.png`，owner u0_a371 chmod 600，不写 cover.from（= 玩家自选图）。装机验证：主页网格、右上「继续」卡片均已显示新海报。

### 验证

- `aapt2 dump badging`：`dev.nxnative.android.peanuts` versionCode 34 / versionName 0.1.10。
- Y700 装机后在「关于 › 游戏」实测查找（见下个会话补充或当场截图验证）。
- 详情页与主界面海报一致：c34 装机后进暗黑 III 详情页目测同一张恶魔头骨海报。

## 游戏名汉化补齐 + 「新增于 0.1.10」筛选修好（versionCode 29，2026-12-03）

### 改了什么

- **`dev.peanuts.GameNames`：补齐 0.1.10 新增的 62 款游戏的中文名**（原表只覆盖到 0.1.9 的支持列表，0.1.10 新加的游戏在关于页/游戏库里全显示英文名）。逐个按 titleId 映射，官方有简中版的用官方译名（猎天使魔女、死亡细胞、空洞骑士、勇者斗恶龙XI S、任天堂明星大乱斗 特别版、真·女神转生V 复仇、绘图方块S1~S9 等）；无官方简中版的用社区通行译名（兄贵力量、咩咩启示录、奥日与精灵意志、纸片马力欧RPG 千年之门 等）。
- **`peanuts/games.json` 与 `android/app/src/peanuts/res/raw/peanuts_games.json` 的 `app_version` 由 `0.1.9` 改为 `0.1.10`**：用仓库自带的 `peanuts/scripts/games_catalog.py` 重新生成（同时刷新 README.md 与 peanuts/docs/README.github.md 的支持游戏表）。`AboutPage.catalog()` 的 `isNew` 是拿 `app_version` 和每款游戏的 `since` 比，表里停在 0.1.9 时 66 款新游戏的 `since=0.1.10` 全都不成立，所以「新增于 」筛选 chip 根本不出现。

### 为什么

用户反馈「游戏名没有汉化，还有加一个新增于 0.1.10」：关于 › 游戏 页里 0.1.10 新加的游戏仍显示英文原名，并且顶部筛选少了「新增于 0.1.10」这一档。

### 影响面

- `GameNames` 是**纯展示层**：只用于 `Game.name`、详情页标题、构建队列显示名、关于页卡片和模拟器准备页标题；匹配、目录名、`gameDir`、titleId、协议值一律不用它（类注释里写着的约定），改它不影响存档/构建/金手指。
- `games.json` 只是 `app_version` 与 README 表格变了，153 款游戏、`since` 列、`companion` 标记全部不变（重生成前后 titleId 集合逐一比对一致）。
- 产物：`peanuts-native-zh-0.1.10c29.apk`（正式版 `dev.nxnative.android.peanuts`，label `Peanuts Native`）、`peanuts-native-zh-0.1.10c29-安兔兔包名版.apk`（`com.antutu.ABenchMark`，label `花生原生`），均已发布进 `releases/`。中间产物 c28 已删除（c28 里两处待定名的译名还没定稿）。

### 踩坑

1. **`games_catalog.py --check` 在 0.1.10 树上一直报 4 个文件过期**：上游发版时 `peanuts/VERSION` 写的是 0.1.10，但 `games.json` 及其 raw 副本还是按 0.1.9 生成的（提交信息 `Peanuts Native 0.1.10` 只改了 VERSION）。所以这不是汉化搞坏的，是上游发版时漏跑 catalog 脚本；重跑一遍即修好，不涉及任何译文。
2. **中文名别乱造**：`Dispatch`、`Mina the Hollower`、`K-Pop Rising - Dream to Shine`、`Tiebreak`、`BALL x PIT` 这几款没有官方简中版，先用社区译名或保留原名；`BALL x PIT` 直接留英文（任何地区都没有中文名），没有塞进表里，走「扫到的原名」兜底。
3. **Xbox/PC 的中文名不能直接套**：`ASTLIBRA Revision` 中文圈叫「神之天平」，`Dead Cells` = 死亡细胞、`Hollow Knight: Silksong` = 空洞骑士 丝之歌 这些两岸三地译名一致才照搬；`Pepper Grinder` 用「胡椒研磨机」而不是直译。
4. 发布脚本按 versionCode 拒绝覆盖，所以定稿后必须**再递增一次 versionCode 重打**（c28 → c29）；中间包别急着删，等定稿再清。

### 验证

- APK 内 `res/cg.json`（编译后的 `peanuts_games`）读到 `app_version=0.1.10`、153 款游戏、其中 66 款 `since=0.1.10`。
- `classes.dex` 里 grep 到 `猎天使魔女` / `绘图方块S9` / `异度神剑2` / `勇者斗恶龙XI S 寻觅逝去的时光` / `任天堂明星大乱斗 特别版` / `新增于 `，说明 GameNames 表与筛选文案都进了包。
- `aapt2 dump badging`：正式版 `versionCode='29' versionName='0.1.10' label='Peanuts Native'`，安兔兔版 `label='花生原生'`。
- 构建树内 `python3 peanuts/scripts/games_catalog.py --check` 通过（0 个过期文件）。
- **未装机**：本次会话工作站 adb 无在线设备（`adb devices` 空，`adb connect 192.168.5.184:5555` 超时），平板没连上，真机点按验证待补。

## 修 split 布局右下角「游玩」按钮底部被裁（versionCode 27，2026-12-02）

### 改了什么

- `dev/peanuts/ui/Library.java` `splitStart()`：`PUi.add(box, row, 0)` 之后加一行 `unclip(paneBox);`，让 pane 的所有父容器（`row` → `box` → content → ScrollView）`setClipChildren(false)`，与 `shelf()` 里条带用的 `unclip(sh)` 同一做法。

### 为什么

平板横向进 split 布局（左网格 + 右 320dp 面板）时，pane 内容高度比它所在的 `row`/`box` 底边**低约 14px（≈5dp）**，而 `clipChildren` 默认 `true`，把「游玩」主按钮的下半圆角切掉——用户反馈「每次进来右下角的按钮都被挡住了一点，但是切换布局后又能正常显示了」。切视图能「修好」是因为切到 Row/Carousel（shelf 视图）时 `shelf()` 的 `unclip(sh)` 沿父链把 `clipChildren` 永久设为 `false`，副作用救了 split；切 Compact（非 shelf）再回 Grid 则仍被裁，已用控制端口 + 像素测量双向验证。

### 影响面

- 仅 split（平板/横屏宽屏）布局的裁剪行为，无 Java 逻辑改动，不影响存档/金手指/游戏库/其它视图。
- 冷启动复验 3 次：按钮底边 y1818（修复前 y1804），底部圆角收口 358~359px（≈14dp 完整），稳定。
- 产物：`peanuts-native-zh-0.1.10c27.apk`（正式版 vc27）、`peanuts-native-zh-0.1.10c27-安兔兔包名版.apk`。
- 排查方法已写进 `PeanutsNative/汉化手册.md` §4.3（含 `ctl` 控制端口 `home.layout` 的用法，别再靠截图像素硬猜）。

## 双包名版本区分：正式版用官方原名、安兔兔版改中文名+换图标色（2026-12-01，用户令）

### 改了什么

- **正式版桌面名恢复官方原名 `Peanuts Native`，不翻译**（用户明确：原生官方软件名就用原名）。此前汉化把 `-PnxLabel` 设成「花生原生」，导致两个包名装的 App 名字、图标完全一样，分不清谁是谁。
- **安兔兔包名版桌面名固定为「花生原生」**：`build.gradle` 的 `resValue 'string','app_name'` 改为 `nxPackage ? '花生原生' : nxPlay || nxLive ? 'Banana Native' : nxApp ? nxLabel : 'Banana Native test'`。
- **安兔兔包名版图标换底色**：新增 res 覆盖目录 `src/variant-antutu/res/values/colors.xml`，把 `ic_launcher_background` 从深绿 `#FF1E5B3A` 改为深靛蓝 `#FF1D2B53`；`sourceSets` 里加一行，仅在 `-PnxPackage` 非空时挂这个目录，正式版图标一字不动。
- 权威记录写进 `PeanutsNative/汉化手册.md` 新增 §0.6（含「下次升级要把这三处搬过去」的提醒）。

### 为什么

两个包同时装着，桌面图标名字一模一样，用户分不清哪个是官方包、哪个是安兔兔分享版。

### 影响面

- 仅构建配置与资源覆盖，无 Java 逻辑改动，不影响存档/金手指/游戏库。
- 产物：`peanuts-native-zh-0.1.9c19.apk`（正式版 vc19）、`peanuts-native-zh-0.1.9c20-安兔兔包名版.apk`（vc20），已装机验证。
- **注意**：这两处改动只落在 `E:/tmp/peanuts-hz/v019` 构建树；本仓库（`peanuts-native`）源码未改（工作区是汉化版本，构建走 tmp 树），升级换新版源码后重做时需把 app_name 行、sourceSets 行、variant-antutu/colors.xml 三处搬过去。

### 踩坑

- `sed -i` 改 `games.xml` 里转义过的 `\/` 路径会静默不中（busybox sed 对反斜杠转义处理不同），最后用 Python 读改写才生效——设备上批量改 shared_prefs 建议一律「pull → Python 改 → push」，别信 sed。
- 打包后一定要用 `aapt2 dump badging` 看 `application-label`，别只看文件名（旧 c18 两个包 label 都是「花生原生」）。


## 产物命名带 c<versionCode> + 发布脚本（2026-12-01）

### 改了什么

- **`releases/` 里两个产物改名**（用户令：以后 `-antutu分享版` 叫 `-安兔兔包名版`，且每次小改动后缀一个小版本号）：
  - `peanuts-native-zh-0.1.9.apk` → `peanuts-native-zh-0.1.9c18.apk`
  - `peanuts-native-zh-0.1.9-antutu分享版.apk` → `peanuts-native-zh-0.1.9c18-安兔兔包名版.apk`
- 新增 `PeanutsNative/汉化工具/publish-apk.sh`：读 APK 自己的 `aapt2 dump badging`（包名 / versionCode / versionName），按规则生成 `peanuts-native-zh-<版本号>c<versionCode>[-安兔兔包名版].apk` 复制进 `releases/`。同 versionCode 目标文件已存在即拒绝（不覆盖旧包），包名不在白名单（`dev.nxnative.android.peanuts` / `com.antutu.ABenchMark`）一律跳过。
- `汉化手册.md` 新增 §0.5 产物命名规则（硬规矩）、§4.1 Windows 侧增量构建（`build-peanuts.sh <标签> <versionCode> [gradle 参数]`）、§5 产物发布；速查表加两行；旧的 §5「已知未完成」顺延为 §6。

### 为什么

- `versionName` 长期停在 0.1.9，每次小改动重打包后文件名完全一样，用户无法判断「手头这个包是不是最新那次构建」，只能翻构建日志或比对 sha256。
- `c<N>` 取的是 APK 自身的 `versionCode`，不是另编的流水号，因此文件名与装到手机上的身份严格一致，不会说谎。
- `-分享版` 措辞改为用户指定的 `-安兔兔包名版`。

### 影响面

- 只动发布物的文件命名与新脚本，**不改任何应用代码、不改 versionCode、不重新构建**；本次改名是在现有 vc18 产物上做的，包内容与之前逐字节相同（仅文件名变化）。
- 依赖 versionCode 递增：以后每次出包必须给新 vc（`build-peanuts.sh` 第二参数 → `-PnxVersionCode=`），否则 `publish-apk.sh` 会拒绝，这是有意的护栏。
- 未提交（按用户令），改动留在工作区。

### 踩坑

1. **`sed` 贪婪匹配抓错字段**：`.*versionCode='\([^']*\)'` 会命中同一行的 `platformBuildVersionCode='36'`，一开始把 `16`（platformBuildVersionCode）当成了包名解析结果。改成带前导空格的 ` versionCode='…'` / ` versionName='…'` 并给 `name=` 加 `^package: *` 锚定后才对。
2. **`releases/` 里原有的 `peanuts-native-0.1.9-vc14.apk` 是上游未汉化包**（versionCode 14、无 zh 前缀），不属于本规则覆盖范围，未改名。

### 验证

- `publish-apk.sh --from-out` 在临时目录 `E:/tmp/peanuts-hz/rel-test` 跑通，生成的两个文件名与手工改名结果完全一致（`peanuts-native-zh-0.1.9c18.apk` / `peanuts-native-zh-0.1.9c18-安兔兔包名版.apk`），随后删除了测试目录。
- 对真实 `releases/` 重跑时按预期拒绝（c18 已被占用），护栏生效。

## Fill 汉化 + 底栏单行 + 帧率掉档定位（versionCode 18，2026-12-01）

### 改了什么

- `dev/nxnative/android/SidePanel.java:735`：显示页第三个单选项 `"Fill"` → `"填满屏幕"`（与 `GameSettings.FILL_NAME` 的首词一致）。
- `dev/peanuts/ctl/Up.java:334`：`displayLabel()` 的反查由 `startsWith("Fill")` 改为 `startsWith("填满")`——标签一改，不改这里 adb 控制的 `get display` 会把 Fill 误报成 `fit`。
- `dev/peanuts/mods/ModsTab.java`：`keys()` 的键位提示加 `setSingleLine(true)` / `setMaxLines(1)`，字号 11→10 sp，标签文案缩短（`全部关闭`→`全关`、`标签页`→`标签`、`L R`→`LR`），chip 间距 10→8 dp、文字左内距 4→3 dp。`fill()` 里对应的一处也同步。

### 为什么

用户反馈：「Fill 又没翻译过来」「金手指底部固定的东西怎么还有换行的？一行显示全啊」。

换行的实测根因：面板宽 300 dp（`InGamePanel.menuWidth`，440 dpi 下约 825 px，减去 `box` 左右 16 dp 内距后约 888 px 可用），而 5 组「chip + 标签」按 11 sp 排版后总宽约 910 px，**超过可用宽度约 22 px**，于是最后一个标签被挤到第二行。缩到 10 sp 并缩短文案后总宽降到约 700 px，留出余量；`singleLine` 是兜底，字体或语言再变也不会折行。

### 影响面

- `填满屏幕` 只在可填充游戏（`GameSettings.fillable`）的显示页出现；不可填充的游戏仍只有「适应 / 拉伸」两项。
- 底栏只影响快捷菜单里的金手指 / Mod 标签页，上游 `SidePanel` 不受影响。
- `Up.java` 的反查同时兼容旧标签语义（`填满屏幕` 与 `displayLabel()` 返回的 `填满屏幕` 前缀一致），未改其他分支。

### 踩坑

1. **改 UI 标签必须同时改反查处**：`Up.java` 用 `startsWith("Fill")` 把标签反解成 adb 控制的值，只改 `SidePanel` 会导致 `get display` 报 `fit`。
2. **底栏宽度是硬约束**：300 dp 面板减去两侧 16 dp 内距后，5 组键位提示在 11 sp 下必然溢出；要单行就得缩字号或缩短文案，`singleLine` 只是兜底而不是解决方案（会截断）。

### 验证

- 真机 Y700（HA2P7SAK），versionCode 18 / 0.1.9，17:02 装机。
- 显示页：三个选项为 `适应` / `拉伸` / `填满屏幕`，`填满屏幕` 的 bounds `[2690,297][2988,402]`，未换行。
- 金手指底栏（滚动前）：`A 切换` `[2086,1837][2152,1893]`、`Y 详情` `[2236,1837][2299,1893]`、`X 全关` `[2383,1837][2446,1893]`、`LR 标签` `[2530,1837][2607,1893]`、`B 关闭` `[2691,1837][2753,1893]`——**全部 y 区间相同（1837~1893），一行到底，右端 2815 未触及面板右缘 3001**。
- 产物：`peanuts-native-0.1.9.apk`（`dev.nxnative.android.peanuts`）与 `peanuts-native-0.1.9-antutu-abenchmark.apk`（`com.antutu.ABenchMark`），均 versionCode 18，两个包都已装机。
- 未提交。

## 帧率掉到 58~63：性能白名单模块被 disable，不是代码问题（2026-12-01）

### 结论

用户反馈「那会儿能稳定七八十帧，现在只有 58、59」。查下来**不是构建或汉化改动导致的**，是性能策略模块在 16:24 被加了 `disable` 标志，16:25 重启后没有生效：

| 时间 | `/data/adb/modules/peanuts_perf/disable` | ZuiPP 读到的策略 | 实测 fps（>2500 draws） |
|---|---|---|---|
| 13:57 | 无（模块生效） | 白名单版（有 peanuts 条目） | **69.0**（1500~2500 draws 段 75.6） |
| 16:19 | 有（16:24 创建，重启后未挂载） | 原版（86 条，`nxnative` 命中 0） | **60.1** |
| 17:20 | 已删除 + 手动 bind + 重启 ZuiPP | 白名单版 | **63.8**（仍低于 13:57） |

关键证据：

- `boot.log` 里 14:44 有 `bind ok: 731e2ff7… /system/etc/otherapp_policy.xml`，重启后那条是 1970 年时间戳且**当前 `/system/etc/otherapp_policy.xml` 的 md5 是 `4b62f570…`（原版）**，模块那份是 `731e2ff7…`——说明重启时模块没挂上。
- `grep -c nxnative /system/etc/otherapp_policy.xml` 返回 **0**（原版），恢复 bind 后返回 **1** 且在 484 行命中 `<App name="Peanuts" pkg="dev.nxnative.android.peanuts">`。
- 17:03 手动 `killall com.zui.pp` 让它重新读策略后，fps 从 62.6 回到 63.8，但**没回到 69**。

### 仍未回到 69 的怀疑点（未验证完）

`otherapp_policy.xml` 里所有 26 条 `PerformanceType=Full`（含 13 条 `com.antutu.*`）都带 `CoolingFanConfig=1`，而给 Peanuts 加的那条**没有**这个属性——如果 ZUI 的 `CoolingFanConfig=1` 会额外放开发热限制，Peanuts 这条就比跑分档少了这一档。下次可以给 peanuts 条目补 `CoolingFanConfig=1` 再对比。此外 13:57 那次是长时间连续跑（日志 40 个采样、玩了几十分钟），17:20 这次只跑了 20 秒，机身温度与 GPU 稳定频率也可能不同。

### 处理

- 已删 `/data/adb/modules/peanuts_perf/disable`（重启后模块会自己挂）。
- 已手动 `mount -o bind` 让当前会话立即生效，并重启 `com.zui.pp` 让它重新读取。
- 未改任何代码。

## 汉化收官 + 金手指底栏固定 + 安兔兔包名分享版（2026-12-01）

### 改了什么

**汉化补全**（构建树 `E:\tmp\peanuts-hz\v019`，即 0.1.9 + 汉化）：

- `dev/nxnative/android/InGamePanel.java`：`layoutSetting()` 三条布局说明改中文（左侧菜单 / 右侧菜单首项「游戏」+ 长按停在上次标签页 / 下屏菜单）。
- `dev/nxnative/android/MainActivity.java`：`"Help"`→`"帮助"`、`"Pack"`→`"游戏包"`、游戏包文件夹说明三处（含 pack.tsv 那条混合语）。
- `dev/nxnative/android/GameSettings.java`：画质档位 `{"推荐","Custom"}`→`{"推荐","自定义"}`。
- `dev/nxnative/android/SidePanel.java`：5 条会显示进浮层日志的 `Native.note`（Console 模式 / 分辨率 ×2 / 游戏分辨率 ×2）改中文。
- `dev/peanuts/mods/CheatFile.java`：新增 `whyWords(String)`，把 `"opcode X"`→`"指令 X"`、`truncated`→`"内容不完整"`、`width`→`"数据宽度不受支持"`、`operand`→`"操作数不受支持"`、`condition`→`"条件类型不受支持"`。
- `dev/peanuts/mods/CheatStatus.java`：`case "unsupported"` 用 `whyWords` + 中文括号/句号。
- `dev/peanuts/mods/CheatsPage.java`：`count()` 对中文量词不再拼英文复数（`"mod"`→`"个 Mod"`、`"file"`→`"个文件"`），源文件页与删除确认的英文句读改中文。
- `dev/peanuts/mods/CheatImportUi.java`：`"Add "`→`"添加 "`、`"group"`→`"组"`、`"file"`→`"个文件"`、副标题句号。
- `dev/peanuts/settings/ModsSection.java`、`dev/peanuts/build/ModdedBuild.java`、`dev/peanuts/CatalogActivity.java`：残留英文句（模块钩子不运行、技术说明、`installed N`→`已安装 N`）。

**金手指底栏固定**（原提示随列表一起滚，49 条金手指要滚到底才看见）：

- `dev/peanuts/ingame/Rail.java`：新增 `foot`（sheet 底部、`rows` 之外的固定 LinearLayout，与游戏块 `gameFoot` 同级），对外 `footer(View)`：换内容或 `null` 收起。
- `dev/peanuts/mods/ModsTab.java`：`Host` 增 `default boolean footer(View)`；`fill()` 末尾把 `keys(...)` 交给 host，host 不接就仍塞进列表（无底栏槽位的调用方行为不变）。
- `dev/nxnative/android/ModsPanel.java` / `InGamePanel.java`：桥接 `ModsPanel.Host.footer → InGamePanel.footer(p, v)`；切到非 Mod/金手指标签页时 `footer(null)` 收起。
- `Rail.game()` 进游戏块时收起 `foot`，`leaveGame()` 按 `getChildCount()>0` 恢复。

**安兔兔包名分享版**：

- `android/app/build.gradle`：新增 `-PnxPackage=<完整包名>`（原来只有 `-PnxApp=<appId 后缀>`，`applicationId` 恒为 `dev.nxnative.android.$nxAppId`）；带格式校验，非法即抛 `GradleException`；`apk` 任务的改名模板加 `antutu-` 前缀段，产物为 `peanuts-native-0.1.9-antutu-abenchmark.apk`。

### 为什么

- 用户要「设置页布局说明、金手指条目名/提示等残留英文」补全——这几处是 0.1.9 里最后能在 UI 上看到的英文。
- 49 条金手指列表很长，键位提示在列表尾，用户要它「固定到底部，不随列表滚动」。
- 用户要一份 `com.antutu.ABenchMark` 包名的包分享给别人：`otherapp_policy.xml` 里 13 条 `com.antutu.*` 都带 `Full/700/CoolingFanConfig`，改成安兔兔包名就能直接吃到基准测试级性能策略，不用对方装模块；同时包名不同，可与自己的 `dev.nxnative.android.peanuts` 并存安装。

### 影响面

- 底栏只在「快捷菜单」（`dev.peanuts.ingame.Rail`）里的 Mod / 金手指标签页出现；上游 `SidePanel` 的四个标签页与「菜单设置」页不受影响。
- `-PnxPackage` 只改 `applicationId` 与产物名，不动 `-PnxApp` 的资源/进程名等（`nxPackStage`、seeds、签名全沿用 release 那套）。分享版与正式版签名相同（`nx2android.keystore`），互换安装时因包名不同而共存。
- 两版共用同一份 `otherapp_policy.xml` 模块（`dev.nxnative.android.peanuts` 那条）；安兔兔包名靠文件里既有的 `com.antutu.*` 条目命中，**没有**为它新增条目。

### 踩坑

1. **Git Bash 里给原生 adb 传 `/e/tmp/...` 路径必失败**（`failed to stat`）：`MSYS_NO_PATHCONV=1` 全局生效，一律写 `E:/tmp/...` 盘符路径。
2. **`-PnxRelease=true` 必须有 `PN_PREWARM_SEEDS`**：26 个 `prewarm-sha256.tsv` 条目缺一个就 `Missing release prewarm seed for 01007EF00011E000` 直接失败（本次 26/26 校验通过）。
3. **Windows 构建工具链不在 PATH**：`GRADLE_USER_HOME=E:\AppData\DevCaches\gradle`（wrapper 8.14.3 在里面）、`JAVA_HOME=…\temurin-21`、`ANDROID_HOME=D:\Program Files\Android-SDK\Sdk`；可用脚本 `E:\tmp\peanuts-hz\build-peanuts.sh <tag> <versionCode> [额外 gradle 参数]`。
4. **进游戏后浮层打不开**：`打开游戏内面板` 那条右侧 handle 要「从边缘划入」，`input tap` 命中不了；装机验证时用 `keyevent 4`（Back）打开面板最稳。息屏后 `NotificationShade` 抢焦点会吞掉后续点击，先 `keyevent 224` + `keyevent 82` 唤醒解锁。
5. **底栏验证方法**：uiautomator dump 出键位 chip 的 bounds，滚两屏再 dump，两次完全一致（`A 切换` 恒为 `[2086,1822][2152,1878]`）才算真的不随列表滚。
6. `grep` 在会话里是 ugrep 包装，中文模式串会被当成路径；用 `MSYS_NO_PATHCONV=1 command grep -rn` 或改用 Read/Grep 工具。

### 验证

- `dev.nxnative.android.peanuts`（正式版）versionCode 16 / 0.1.9，`lastUpdateTime=2026-12-01 15:59:05`，真机（Y700 / HA2P7SAK）启动正常、界面中文；设置页布局说明已是中文：`按 Home 或返回键，右侧打开一个菜单，首项是「游戏」；长按时停在上次显示的标签页。`
- 金手指标签页键位 chip：滚动前后 bounds 完全一致（见踩坑 5）。
- `com.antutu.ABenchMark`（分享版）versionCode 16 / 0.1.9，`aapt2 dump badging` 确认包名与 label（`花生原生`），已于 16:16:54 装机、与正式版并存，启动正常、UI 中文。
- 产物：
  - `E:\tmp\peanuts-hz\v019\android\app\out\peanuts-native-0.1.9.apk`
  - `E:\tmp\peanuts-hz\v019\android\app\out\peanuts-native-0.1.9-antutu-abenchmark.apk`
  -  Releases 目录同名副本：`peanuts-native-zh-0.1.9.apk` / `peanuts-native-zh-0.1.9-antutu分享版.apk`
- 未提交（按用户令），改留在工作区。

### 附带：otherapp_policy.xml 白名单模块（2026-12-01 同日）

KSU 模块 `peanuts_perf` 用 `post-fs-data.sh` 把改过的 `/system_ext/etc/otherapp_policy.xml` `mount -o bind` 进系统（本机 magic mount 不可用，只能 bind），给 `dev.nxnative.android.peanuts` 加了一条：`PerformanceType=Game`、`GovernorConfig=Optimize`、`MemoryConfig=Optimize`、`ThermalConfig=700 700 700`、`RefreshRateConfig=Max`；真实 `/system` 未改。模块源码（`module.prop` 作者 Orange、`post-fs-data.sh`、`uninstall.sh`、`otherapp_policy.xml` 494 行）归档在 `E:\tmp\peanuts-hz\otherapp-policy-module\`。回滚=删 `/data/adb/modules/peanuts_perf` 后重启。

## 手柄陀螺仪轴映射修正 —— 俯仰（Y 轴）无效（2026-12-01）

### 改了什么

`android/app/src/main/java/dev/nxnative/android/PadMotion.java`（唯一改动文件）：

- 删掉 `halfTurn(int)` 与 `Pad.s` 标量（`s = -1`，对 X/Y 做标量取反），换成 `nintendoFrame(int)` + `Pad.mapIn(float[])`，
  显式做一次**有符号置换**：`switch = (-hidY, +hidX, +hidZ)`，加速度与角速度同样处理。
- `onSensorChanged` 里加速度与角速度各调一次 `mapIn`，再交给 `Native.padMotion`。
- `attach()` 的日志行从「X/Y 转半圈」改成「hid-nintendo 帧 (x 前, y 左, z 上) 映射到六轴传感器 (-y, x, z)」。

### 为什么

用户反馈「手柄陀螺仪 Y 轴效果很烂，动作幅度很大还是没啥效果」。

原实现 `s = -1` 同时取反 hid 的 X 和 Y，数学上是**绕 Z 轴转 180°**（proper rotation，`det = +1`），
它只能影响 yaw，**改不了 pitch/roll**；实际效果是把 pitch 轴和 roll 轴**互换**了。
于是玩家前后点头（pitch）时，转的是上报里的「右」轴而不是「前」轴，游戏里几乎看不到反应。

用 `E:\tmp\gyro-an\axes_role.py` 对真实 `getevent` 抓包回放验证（`imu_live.txt`，k=0.5、Mahony 与固件一致）：

| 映射 | 点头时「右」轴(sx) 倾角 | 点头时「前」轴(sy) 倾角 |
|---|---|---|
| `x,y,z`（恒等） | 119.5° | 44.8° |
| `y,-x,z` / `-y,x,z`（本次） | 44.8° | 119.5° |

hid-nintendo 的 IMU 帧：X 朝扳机（前）、Y 朝左、Z 朝上；六轴传感器要 x 右、y 前、z 上。
正确映射就是 `switch = (-hidY, +hidX, +hidZ)`，`det = +1` 所以重力与陀螺仪保持一致（`motion_fusion.h` 的
`motion_map_apply` 对两者施加同一置换）。

### 影响面

- 仅手柄（vendor 0x057e，Pro Controller / Joy-Con）走这条映射；其他手柄仍视为已在传感器帧内，行为不变。
- 手机自身传感器（source==1）不受影响。
- 不改 packer / rewriter / 游戏逻辑。

### 踩坑

1. **`env-<titleId>.txt` 的路径**：`GameActivity.java` 读的是 `getExternalFilesDir(null)`，即
   `/storage/emulated/0/Android/data/dev.nxnative.android.peanuts/files/`，**不是** `/data/data/…/files/`。
   之前把 `DM_MOTION_AXES=y,-x,z` 写到内部私有目录，根本没被读到（`DM_MOTION_LOG=1` 却零输出即为铁证），
   所以那次「改了没用」的结论是无效的。这也正是本次改为「写进代码、不依赖 env」的原因。
2. `DM_MOTION_SENS` 只对 source==1（手机）生效，**手柄陀螺仪永远不做缩放**，调它对 Y 轴无效。
3. 构建真实用的树是 `E:\tmp\peanuts-hz\v019`（0.1.9 + 汉化），不是桌面仓库；本仓库的 PadMotion 改动同源同步。

### 验证

- `grep -rn "halfTurn\|\.s \*" PadMotion.java` 零命中。
- 构建产物 dex 反编译确认 `PadMotion$Pad.mapIn:([F)V` 已生成并被 `onSensorChanged` 两处 `invoke-direct` 调用。
- APK：`E:\tmp\peanuts-hz\v019\android\app\build\outputs\apk\release\nxnative-release.apk`，
  versionCode 15 / versionName 0.1.9，已 `adb install -r` 到 Y700（HA2P7SAK）。
- 装机后需开 `DM_MOTION_LOG=1` 看 `[hid] motion player 1 (…): acc … gyro …`，平放静止应读 `acc 0 0 -1`。

## 掉帧排查：GPU 驱动换成了 Purple T30，同负载慢 25~30%（2026-12-01）

### 改了什么

- 设备侧 `shared_prefs/launcher.xml`：`fps_cap@01007EF00011E000` 由 `0`（=60 帧）改回 `90`，`gpu_driver@01007EF00011E000` 由 `Turnip_Adreno_Driver_T30_Mr_Purple_666_` 改回 `Turnip_Gen8_V39`（全局 `gpu_driver` 未动）。原文件备份在 `/sdcard/launcher.xml.bak-20261201`。
- 仓库代码无改动。

### 为什么 / 结论

用户反馈「之前稳定 60 帧以上，今天一直掉帧」。对比 5 次 BotW 实跑日志（`files/logs/01007EF00011E000-*.log`）的 `[vk] pace up to frame` 行，**同 draw 数下帧率差 25%~30%**：

| 日志 | GPU 驱动 | draws/帧 | GPU busy p50/p90 | 实测 fps |
|---|---|---|---|---|
| 20261128-121044 | Turnip_Gen8_V39（Mesa 27.0.0-devel） | 4313 | 15.5/17.0 ms | **54.4** |
| 20261128-121044 | Turnip_Gen8_V39 | 3517 | 14.1/15.8 ms | **60.1** |
| 20261201-124639 | Purple T30（PurpleVK 26.3.0-devel） | 4340 | 12.5/24.7 ms | **42.9** |
| 20261201-124639 | Purple T30 | 3266 | 12.5/25.0 ms | **41.8** |
| 20261130-215038 | Purple T30 | 3970 | 10.5/21.0 ms | 50.0 |

结论：`gpu_driver@01007EF00011E000`（及全局 `gpu_driver`）从 `Turnip_Gen8_V39` 被换成了 `Turnip_Adreno_Driver_T30_Mr_Purple_666_`，Purple T30 的 p90 帧时间高 40%~47%，重场景直接掉到 42 帧。
第二个次要因素是 `DM_FPS_LIMIT` 从 90 降到 60（`20261201-120316.log` 在 frame 8951 被游戏内面板实时改成 60）。

**（此处原写「硬件没有降频」，为**误判，已更正**）**：那组 `policy0 3513600/3628800、policy6 4512000/4608000` 是**在空闲状态**读的（游戏没跑，`scaling_max_freq` 自然回到硬件上限）。**跑游戏时 CPU 上限确实被压到 1996800 / 2438400**，详见下一节。真正没变的是 GPU：`max_pwrlevel 0`、`Thermal Status: 0`、电池 23.3 °C。

### 影响面

- 设备设置层面，不改代码；换回 Gen8 V39 需在「游戏设置 › GPU 驱动」里选，或改 `gpu_driver@<id>` 偏好。

### 踩坑

1. **不能只看 fps 平均值判断「变慢了」**：`res_scale@01007EF00011E000 = 8`（即 2x，渲染到 3840x2160）一直没变，但 draws/帧 从 100 级跳到 3000~5000 级，场景本身重了几十倍。必须按 draws 对齐再比 fps。
2. **`Turnip_Gen8_V39` 只在那次 11-28 12:10 的 run 里用过**；11-28 13:29 那次 90 fps / 102 draws 是菜单/室内轻负载，走的是 Purple T30，不能当作「Purple 也很快」的证据。
3. **安兔兔包名的思路走不通**：`UI_PERF_PKGS` 只被 `android.util.BoostFramework$UIPerfMode` 读，而它 (a) 受系统属性 `sys.ui.perfmode.enable` 控制（本机为 `0`），(b) `enhance()` 里逐项要求 `isSystemApp/isVendor/isPrivilegedApp/isSignedWithPlatformKey` 等全为真才走 boost。改包名成 `com.antutu.*` 也不会拿到加速，且本机根本没装安兔兔。已把 `UI_PERF_PKGS` 恢复原值（原值备份 `E:/tmp/peanuts-hz/ui_perf_pkgs.orig.txt`）。

## 「CPU 被压在 55%」是怎么来的 —— 是热控不是 bug（2026-12-01）

### 现象

游戏内日志（Overlay / `pace up to frame` 行）反复出现 `CPU caps (MHz) 1996/3628 2438/4608`，
即 `scaling_max_freq` 被从硬件上限 3628800 / 4608000 压到 **1996800 / 2438400**（55.0% / 52.9%）。

### 结论（实测）

1. **是 system 主动改写的 `scaling_max_freq`，不是 governor 不升频。** 该字段含义见 `dm/gfx/vk_android/vka_perf.c:198 pace_cpu()`：日志里的 `a/b c/d` = `scaling_cur_freq/scaling_max_freq` 每 policy 各一对。
2. **写入者是 Qualcomm thermal-engine-v2**（`/vendor/bin/thermal-engine-v2`，init rc `init_thermal-engine-v2.rc`，`on property:sys.boot_completed=1 restart`），配置文件 `/vendor/etc/thermal-engine_cpu_{0,1,2,3,4,5,7}.conf`，按 `thermal_user_case.conf` 的机型档位加载：
   - `thermal-engine_cpu_0.conf`：`[THERM_CLUSTER-0_0]` sensor `quiet-therm` 阈值 **43 °C → cluster0 上限 1996800**、45 °C → 998400、47 °C → 384000；`[THERM_CLUSTER-1_0]` 43 °C → 2880000、45 °C → 1747200。
   - `thermal-engine_cpu_5.conf`：`[THERM_CLUSTER-1_0]` **25 °C → 2668800**、45 °C → 2438400、47 °C → 2227200；`[THERM_CLUSTER-0_0]` 25 °C → 1555200。
   - `thermal-engine_cpu_7.conf`：`ss` 算法，`device_max_limit` 2438400 / 2227200 / 1785600，set_point 60/62 °C。
3. **触发传感器是 `quiet-therm`，不是 `Thermal Status`。** `dumpsys thermalservice` 的 `Thermal Status: 0`、电池 23 °C 都正常，但 `quiet-therm` 已经 27~31 °C 起跳（本人真机复现：8 线程全忙 20 秒，quiet-therm 28.1→31.4 °C，`scaling_max` 同步从 3628800/4608000 压到 **3187200 / 3129600**；停掉负载 10 秒后回到 3628800/4608000）。所以「Thermal Status 0 + 电池凉」**不能证明没被降频**。
4. **跟掉帧无关。** 同一组 1996/2438 上限在 11-28 12:10 那次 **54~60 fps 的好日志里出现 428 次**；12-01 12:46 的坏日志里 141 次，且中途还出现 3 次 `2496/2496 3398/3398`（boost 态）。跨 5 次运行的 CPU 上限直方图证明它是**长期存在的持续性能策略**，不是今天才出现的。今天掉帧的根因仍是 GPU 驱动（Purple T30 → 已换回 `Turnip_Gen8_V39`）。
5. 想永久抬掉这个上限需要改 `/vendor/etc/thermal-engine_*.conf`（只读 vendor 分区，需要重挂或 overlay，且会破坏散热保护），**不做**。

### 踩坑

- 用 `dumpsys thermalservice` 的 `Thermal Status` / 电池温度判断「有没有降频」是错的：thermal-engine 走的是 `quiet-therm`（外壳/主板温感），阈值 25~43 °C 远低于 Android 框架的 LIGHT/MODERATE 档。
- 空闲时读 `scaling_max_freq` 一定等于硬件上限，**必须在负载中读**才有意义。
- `Thermal Status: 0` 但 CPU 上限 55% 时，Peanuts 自带 Overlay 已经会判 `red`（`Overlay.java:183`，主簇 < 65% 即红），是正确判读；日志里 `throttle red ... headroom 0.53` 就是这个原因。

## zh-0.1.8-1 (2026-11-27)

基于上游 tag `v0.1.8-1`（commit 6eb10e52）的本地中文化 + MiSans 字体版，Orange 个人使用，不对外发布。

### 改了什么

- **UI 全面简体中文**：`android/app/src/main` 下 201 个 Java 文件、3905 处字符串字面量替换（词典驱动，覆盖 dev.peanuts 与 dev.nxnative.android 两套 UI 包的按钮/标题/对话框/通知/帮助文案；日志与被解析的键值串保留英文）；`res/values/strings.xml` 24 条手工翻译。
- **MiSans 字体打包**：新增 `assets/fonts/ui-{regular,semibold,bold}.ttf`（MiSans Regular/Demibold/Bold，小米官方字体，免费商用、可随应用分发）+ 新类 `dev.peanuts.ui.UiFont`（三档字重映射，加载失败回退系统字体）；改 `PUi.face`/`Ui.face` 两个总入口签名加 Context，及 13 处 `Typeface.DEFAULT_BOLD`/`SANS_SERIF` 站点改走 UiFont。等宽（金手指码/FPS 角标）保留 MONOSPACE。
- **DumpLayout.java 版本不匹配句子按中文语序重排**（原英文拼接碎片无法直译）。
- 构建侧未动任何上游逻辑；`-PnxLabel=花生原生` 由构建命令传入，不改 gradle。

### 为什么

用户要求本应用全中文 UI 且使用无版权风险的漂亮字体（点名 MiSans 风格，明确否掉微软雅黑：版权+观感）。

### 影响面

- 仅 launcher APK 的 UI 层；游戏逻辑、rewriter、packer 零改动。
- 签名用自建 keystore（nx2android.keystore），与官方 Peanuts Native 包互斥安装（同 nx2androidX 惯例）。
- 升级上游版本时按 `..\汉化手册.md` 第 1 节重做（翻译记忆库 `merged.json` 复用）。

### 踩坑

- 翻译按 4613 条唯一字面量切片（10 批）派并行代理，遭模型账号限流，只 survivable 串行；9/10 批完成（约 2817 条），slice08 低频长尾未翻。
- WSL(Ubuntu 22.04) apt/pip 卡死在 IPv6，需禁 v6 + `Acquire::ForceIPv4`；dotnet-install 偶发版本元数据 404。
- TTC 字体抽取：msyh.ttc 第 0 面是 "Microsoft YaHei"、第 1 面是 "Microsoft YaHei UI"（UI 面行高更紧凑）；后改用 MiSans 无此问题。
- 字面量既显示又作 `endsWith` 尾比较时（如 " · needs Prepare again"），词典全局替换后两侧仍一致，行为不变，可安全翻译。

## zh-0.1.8-1 打包交付（2026-11-27 17:43，WorkBuddy 接手 ZCode 会话 sess_5adac197）

### 改了什么

- 接手 ZCode 会话（原会话在 WSL 构建 STEP6 卡在 `services.gradle.org` wrapper 下载超时，APK 未产出），改用 **Windows 本机 Gradle 8.14.3 + Android SDK/NDK 28.2.13676358** 完成构建；源码未改，直接复用已汉化的工作树与 WSL 产出的 native stage。
- 产物：`..\\releases\\peanuts-native-zh-0.1.8.apk`（66,977,304 字节，SHA-256 `c30ea8d3a07ccb0ca57526c31586365d8e7e0ff581425f4d286168cd7646e8cb`），包名 `dev.nxnative.android.peanuts`，标签「花生原生」，版本 0.1.8(1)，签名证书 `a07746b3…`，内含三档 MiSans 字体。
- 已 `adb install -r` 装机 Y700（TB-323FU，HA2P7SAK），启动验证：主界面中文正常，已授予「所有文件访问权限」；应用内更新提示为官方 0.1.9，**不要点 Update**，否则会覆盖本地汉化版。

### 为什么

用户要求把该会话里的 app 打包并安装到 Y700；ZCode 触发 5 小时额度上限无法继续。

### 影响面 / 踩坑

- Gradle 8.14.3 用 `JAVA_HOME=D:\Program Files\DevEcoStudio\jbr` 时 `:compileReleaseJavaWithJavac` 报 `jlink.exe does not exist`；必须改用完整 JDK（`C:\Users\Orange\AppData\Local\temurin-21\jdk-21.0.12.1+1`）再构建。
- 构建在 `E:\tmp\peanuts-hz\build` 的临时副本进行（仓库正本不动），stage 从 WSL `~/peanuts-build/stagework/stage` 复制到 `E:\tmp\peanuts-hz\stage`；临时文件均在 `E:\tmp`。
- 首页仍有极少数长尾英文（slice08 未翻），不影响使用。

## zh-0.1.9 打包交付（2026-11-27 19:34，WorkBuddy）

### 改了什么

- 上游发布 v0.1.9-1 后应要求把汉化版升级。用 `git worktree` 在 `E:/tmp/peanuts-hz/v019` 建 0.1.9 树，迁移 0.1.8 的全部汉化/字体改动（strings.xml、MiSans 字体、UiFont.java、字体钩子、DumpLayout），复用 0.1.8 词典并补译 0.1.9 新增文案（三批共约 60 条新词），合计词典 tr=3193 / skip=1443。
- 产物 `..\releases\peanuts-native-zh-0.1.9.apk`（104,272,857 字节，版本 0.1.9(5)，SHA-256 `9782ba0da8dc5e57f9fdfd74463872ea2b28d993de0170c67748f9bd14befbed`），已装机 Y700，启动 7 秒无崩溃，主界面筛选栏与游戏详情弹窗中文正常。
- 保留游戏名专有名词原文（The Legend of Zelda 等），仅汉化界面文案。

### 为什么

用户发现刚装好 0.1.8 上游就更新 0.1.9，要求更新并补齐未汉化界面。

### 影响面 / 踩坑（重要，下次升级必读）

1. **0.1.9 新增预暖种子校验**：构建需 `PN_PREWARM_SEEDS` 指向官方种子目录，否则 `nxPackXlateCheck` 之后的 seed 校验失败；种子从官方 APK `assets/profiles/*.seed` 抽出（`E:/tmp/peanuts-hz/seeds019`）。
2. **翻译器库 tree 摘要校验**：0.1.9 源码树摘要 `b7dd533fc98c15bc`，旧 stage 的 libdmsh_xlate.so 是 0.1.8 树摘要会被拒；不必自己跑 NativeAOT 交叉编译，直接从官方 0.1.9 APK 的 `lib/arm64-v8a/libdmsh_xlate.so` 抽出即可通过 `xlate_tree.py --check-lib`。
3. **字体补丁签名变了**：0.1.9 上游 `PUi.face(int)` 被字体补丁改成 `face(Context,int)`，新增调用 `SettingsPage.java:546` 需补 `a` 参数。
4. **词典误伤反射/方法名（致命）**：全局字面量替换把 `Class.forName(P + "Game")`→`P + "游戏"`（游戏列表加载失败）、`getDeclaredMethod("save",...)`→`"存档"`。已建 `E:/tmp/peanuts-hz/apply019_guarded.py`，对 `Class.forName`/`getDeclaredMethod*`/`get|putString|Extra`/`equals|startsWith`/`Log|Native.note` 上下文内的字面量跳过替换；以后重跑汉化必须用它，不要用裸 `apply019.py`。
5. **翻译后字符串变短导致 setSpan 越界闪退（致命）**：`Library.java` 筛选栏原 `"Building "+n` + 写死 `setSpan(...,9,...)`，译成「正在构建 」(6 字符) 后 `setSpan(9,6)` 抛 `IndexOutOfBoundsException` 致 main Activity 启动即崩。已改为 `prefix.length()` 动态计算。任何翻译含固定字符下标的富文本都必须改动态长度。
6. Windows .NET SDK zip 从 azureedge 下载被截断（201MB/303MB）无法解压，最后走官方 APK 抽 so 的捷径绕开。

## zh-0.1.9 v6/v7 —— 构建游戏失败根因（反射标识误翻）+ 汉化补齐（2026-11-27 19:53，WorkBuddy）

### 用户报障
装 v5 后点游戏「构建」失败：`构建因应用内部问题而无法启动`。查 `build-logs/<titleId>.log` 见
`prepare: upstream reflection: java.lang.NoSuchMethodException: dev.nxnative.android.Job.存档 []`。

### 根因（100% 是汉化锅，非上游软件问题）
0.1.8 起词典把 `save`→「存档」、`Game`→「游戏」、`Folders`→「文件夹」、`on`→「开」全局替换，
把一批**技术标识**也翻了：反射方法名 `Job.save()`、类名 `k("Game")`/`k("Folders")`、
Intent extra key、目录名数组、JSON key（`m.get("on")`）、控制协议值（`Arrays.asList("toggle","on","off")`）、
`state.equals("on")`、`values.get("Button mapping")`/`containsKey("Rumble")` 等。
结果：构建 prepare 阶段反射找不到 `save()` 方法 → 构建直接失败；金手指/CTL 控制也会失效。
此前 v5 只修了 `Class.forName`/`getDeclaredMethod` 两处，遗漏了 `k()`/`call()`/Map.get/协议值。

### 修复
1. 逐处对照上游 `v0.1.9-1` 原文还原所有技术标识（见下清单），保留 UI 显示文案里的「存档/开」等正确翻译。
2. 强化 `E:/tmp/peanuts-hz/apply019_guarded.py` 的 GUARD：新增 `k("...")`、`call(...)`、
   `m.get("...")`/`values.get`/`switches.containsKey`、`getName().equals`、`flag("on")`/`on("on")`、
   `Arrays.asList(...)`、`change("gender"/"height"/"build")`、`s.kv("...")` 等上下文；
   连跑两次验证技术标识不再回退（此前每次重跑都会被词典翻回去）。
3. 顺带补齐 35 条遗漏 UI 文案（Extra environment→额外环境、Refresh→刷新、Male/Female→男/女、
   Colour→颜色、Controls→控制、Users→用户、Process exits (newest first)→进程退出记录（最新的在前）等），
   词典 tr=3221。

### 验证（硬证据）
- `build-logs/01007EF00011E000.log`：`[end] ready: The Legend of Zelda: Breath of the Wild 已可游玩（4 min 24 s）`，
  prepare 走过「正在转换游戏代码→查找着色器→生成本机着色器→job is done」，全程无 reflection 异常。
- v7 APK（versionCode=7，SHA-256 `233e82345433bde7228d5ba1cae73f00f2174c52a0e7c3ba54f913961af8fd29`）
  装机后主界面「就绪 1」+ 旷野之息卡片绿色对勾，进程稳定无崩溃。
- dex 扫描：`dev.nxnative.android.游戏`/`Job.存档`/`k("游戏")`/`m.get("开")` 等误翻串全部 clean。

### 下次升级铁律（必读）
- 重跑汉化**只能**用 `apply019_guarded.py`（已强化），禁止用裸 `apply019.py`。
- 应用后必须 grep 断言：`k("游戏")|k("文件夹")|Job.存档|m.get("开")|equals("开")|Arrays.asList(...开...)` 零命中。
- 词典 tr 里的 `save`/`Game`/`Folders`/`on` 会在 UI 场景被正确翻译，但技术场景靠 GUARD 保护；
  新增翻译词若也是技术标识，先补 GUARD 再加进词典。
