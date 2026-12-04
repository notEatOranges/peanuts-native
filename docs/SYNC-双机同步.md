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

## 纳入 / 不纳入 Git

- **纳入**：源码 `peanuts-native/` 内的全部内容（android、dm、docs、peanuts、wiki 等）。
- **不纳入**（留在各机本地，不进仓库）：工程根目录的 `dict/`、`dict-backup/`、`fonts/`、`releases/`（APK 产物）、`汉化工具/`、`汉化手册.md`、`汉化改动清单.md`、`酷安帖子草稿.md`、`scripts-backup/`、`.quark/`。
- `.stfolder` / `.stignore` 是旧 Syncthing 遗留标记，已停止用 Syncthing 同步源码，可忽略。

## 构建 / 打包

打包在 VM106 上进行（`~/.workbuddy/skills/peanuts-apk-build`，脚本 `scripts/build-peanuts.sh`），产物 APK 放工程根目录 `releases/`，不走 Git。同步源码后如需重新打包，在 VM106 工作目录执行构建技能即可。

## 历史说明

- 2026-12-04 之前：本机两份副本 + VM106 两份副本靠 Syncthing / ssh 直拉同步，状态不一致，GitHub push 因 igawa6 写权限受阻。
- 2026-12-04：改用 `notEatOranges/PeanutsNative-zh.git` 作权威仓库。本机正本 `47b89bd3` fast-forward 推上 main；VM106 构建仓切 origin 到 zh 并对齐；过时重复副本 `peanuts-native-vm106` 删除。详见 CHANGELOG.md 顶部条目。
