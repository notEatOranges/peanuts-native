# 花生汉化工程 · 双机 Git 同步说明

> 建立于 2026-12-04。目标：本机（Windows）与 VM106（Debian，192.168.5.12）用同一个 GitHub 仓库做汉化源码的双机同步开发。

## 权威仓库与工作目录

| 角色 | 值 |
|---|---|
| 唯一权威仓库（origin） | `git@github.com:notEatOranges/PeanutsNative-zh.git`（分支 `main`）|
| 本机工作目录 | `E:\Users\Orange\Desktop\PeanutsNative\peanuts-native` |
| VM106 工作目录 | `/home/dev/WorkBuddy/nec8/peanuts-build/peanuts-native` |
| 同步基线 | `47b89bd3`（已含 VM106 全部工作 + 布局编辑器四件套 + 封面图）|

两台机器 SSH 都以 `notEatOranges` 身份认证直连 GitHub（走 `ssh.github.com:443` + VPS 跳板），HTTPS 在 VM106 上无凭据不可用——**统一用 SSH remote**。

### remote 布局（两台一致）

- `origin` → `notEatOranges/PeanutsNative-zh.git`：日常同步用的权威仓库，**push/pull 只走它**。
- `upstream`（本机）/ `igawa6-upstream`（VM106）→ `git@github.com:igawa6/peanuts-native.git`：上游只读来源，**只 fetch 不 push**（无写权限）。
- 本机额外 `fork-gh` → `git@github.com:notEatOranges/peanuts-native.git`：旧 fork，保留备查。
- 本机 `vm106` → `nec8-ubuntu:/home/dev/WorkBuddy/nec8/peanuts-build/peanuts-native`：VM106 直连通道（GitHub 不可达时的应急通路）。

## 日常同步流程

**铁律：改完先 commit，再 push；另一台开工前先 pull。绝不 force push main。**

```bash
# 开工前（两台都要）
git -C <工作目录> pull origin main

# 改完代码后（在哪台改就在哪台提交）
git add <改动文件>          # 不要 git add -A，按路径加，避免误提交构建产物
git commit -m "汉化：<简述本次改动>"
git push origin main

# 另一台同步
git pull origin main
```

如果两边都改了同一文件导致 push 被拒（non-fast-forward），先 `git pull --no-rebase origin main` 合并冲突、解决后再 push。

## 方向一：本机改 → 同步到 VM106（最常用）

本机是日常改汉化的地方，VM106 主要负责打包。所以这条方向是主路径。

```bash
# ── 本机 ──
cd "E:/Users/Orange/Desktop/PeanutsNative/peanuts-native"
git pull origin main                    # 先确认没有落后
# ...改源码 / 补译文...
git add android/app/src/main/java/...   # 按路径加，别用 -A
git commit -m "汉化：<简述>"
git push origin main

# ── VM106 ──
ssh nec8-ubuntu
cd ~/WorkBuddy/nec8/peanuts-build/peanuts-native
git pull origin main                    # 拿到最新源码
# 然后跑打包技能（见下节）
```

关键点：**VM106 只 pull 不 commit**。它那边的改动（如果有）必须先在自己那儿 commit + push，否则每次 pull 都会撞本地修改。VM106 工作区应当是干净的，`git status --porcelain` 无输出。

## 方向二：VM106 改 → 反向同步到本机

有时在 VM106 上直接调构建脚本、改 gradle 参数或调 dm 侧 C 代码更顺手，这时反向走同一条 Git 路。

```bash
# ── VM106 ──
cd ~/WorkBuddy/nec8/peanuts-build/peanuts-native
git pull origin main                    # 先拉，避免基于旧基线改
# ...改东西...
git add <改动路径>
git commit -m "构建：<简述>"
git push origin main

# ── 本机 ──
cd "E:/Users/Orange/Desktop/PeanutsNative/peanuts-native"
git pull origin main
```

**没有专门的「反向同步工具」**——两条方向就是同一个 `origin main`，谁先 push 算谁的，另一台 pull。所以顺序必须是「pull → 改 → commit → push → 另一台 pull」，反过来就会进冲突。

### 真正会咬人的地方：这些资产不在 Git 里

`dict/`（翻译记忆库 merged.json + slice*.json）、`fonts/`、`releases/`、`汉化工具/`、`汉化手册.md`、`汉化改动清单.md` 都不进仓库。后果：

- **VM106 上根本没有 `dict/`**。在 VM106 上跑「提取切片 → apply 记忆库」这套流程会直接失败，因为找不到 `merged.json`。
- 想改译文，**要么在本机改**（记忆库在这儿），要么先把 `dict/` 手工传过去再改，改完还得想办法传回来——传回来这一步没有 Git 兜底，只能 `scp`。这就是一笔隐形的技术债。
- 结论：**译文/记忆库相关的活只在本机做；VM106 只负责编译打包和构建参数调整。** 别在 VM106 上碰 `dict/`。

真要临时传一次：

```bash
# 本机 → VM106
scp -r "E:/Users/Orange/Desktop/PeanutsNative/dict" nec8-ubuntu:~/WorkBuddy/nec8/peanuts-build/
```

## 方向三：上游（igawa6）更新怎么合进来

上游是 `git@github.com:igawa6/peanuts-native.git`，**只有读权限，永远不 push**。它出新版时按下面走：

```bash
# 1) 只抓，不改工作区
git fetch upstream

# 2) 先看上游到底改了什么，判断值不值得跟
git log --oneline HEAD..upstream/main      # 上游多出来的提交
git diff --stat HEAD...upstream/main       # 改了哪些文件

# 3) 开一个临时分支合，别直接在主线上做
git switch -c merge-upstream-$(date +%Y%m%d)
git merge upstream/main

# 4) 冲突处理原则：
#    - 上游改了英文原文、我们改成了中文 → 保留中文，把新增的英文串记下来补译
#    - 上游新增文件 → 直接收
#    - 上游改了被我们汉化过的同一行 → 手工合并，别整块 -X theirs 吞掉（会丢方法体，历史上踩过）

# 5) 在 VM106 上先构建一遍验证能编译、装机不崩
#    通过后回主线合入，再推 origin
git switch main
git merge merge-upstream-$(date +%Y%m%d)
git push origin main
```

合完记得在本机跑一遍「补译新增英文串」：上游新加的 string 是英文的，不补就是汉化漏项。

**上游更新的频率不高**，不用天天 `fetch`。典型触发是：上游发新版（用户说「升级了 peanuts」）、或者某次构建发现依赖版本对不上。

## 纳入 / 不纳入 Git

- **纳入**：源码 `peanuts-native/` 内的全部内容（android、dm、docs、peanuts、wiki 等）。字体 `android/app/src/main/assets/fonts/ui-*.ttf` 已在仓库内，两端一致。
- **不纳入**（留在各机本地，不进仓库）：工程根目录的 `dict/`、`dict-backup/`、`fonts/`、`releases/`（APK 产物）、`汉化工具/`、`汉化手册.md`、`汉化改动清单.md`、`酷安帖子草稿.md`、`scripts-backup/`、`.quark/`。
- 其中 `dict/` 和 `fonts/` **只存在于本机**；VM106 没有，跑译文相关流程会失败（见「方向二」的警告）。
- `.stfolder` / `.stignore` 是旧 Syncthing 遗留标记，已停止用 Syncthing 同步源码，可忽略。

## 构建 / 打包

打包在 VM106 上进行（`~/.workbuddy/skills/peanuts-apk-build`，脚本 `scripts/build-peanuts.sh`），产物 APK 放 `~/WorkBuddy/nec8/peanuts-apks/`（脚本内 `$OUT`），不走 Git。

```bash
# VM106 上，源码 pull 完之后
~/.workbuddy/skills/peanuts-apk-build/scripts/build-peanuts.sh official auto 0.1.11
# 参数：模式(official|antutu) 版本号(auto=自动单调分配) 版本名
```

构建依赖 `$B/stage`（libdmsh_xlate.so 等）、`$B/seeds`、`$B/keystore/nx2android.keystore`、`$B/android-sdk`、`$B/gradle-home`、`$B/pybin`（python3+fontTools shim）——这些都在 VM106 本地，不在 Git 里，也不要试图同步。字体从源码 `assets/fonts/` 取，所以字体改动会自动跟着 Git 走。

## 历史说明

- 2026-12-04 之前：本机两份副本 + VM106 两份副本靠 Syncthing / ssh 直拉同步，状态不一致，GitHub push 因 igawa6 写权限受阻。
- 2026-12-04：改用 `notEatOranges/PeanutsNative-zh.git` 作权威仓库。本机正本 `47b89bd3` fast-forward 推上 main；VM106 构建仓切 origin 到 zh 并对齐；过时重复副本 `peanuts-native-vm106` 删除。详见 CHANGELOG.md 顶部条目。

## 工具支持

- **skill `peanuts-sync`**（本机 `C:/Users/Orange/.workbuddy/skills/peanuts-sync/`、VM106 `~/.workbuddy/skills/peanuts-sync/`）：三条方向的命令、非 Git 资产警告、上游合并原则、禁止旧 tar 覆盖的红线。说「同步花生」即可触发。
- 打包仍走 `peanuts-apk-build` skill；其「第 0 节 更新源」已于 2026-12-04 从「SD 卡 tar 覆盖」改为 `git pull`（旧 tar 是 0.1.10 快照，覆盖会静默回退汉化）。
