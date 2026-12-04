# 花生汉化工程 · 版本号全局单调机制

> 2026-12-04 建立。根治"本机打包 c81、VM106 发 c61"这类双机版本号重叠问题。

## 问题根源

双机都能打包（本机 `E:\tmp\peanuts-hz\` 有完整 JDK/AndroidSDK/Gradle/keystore；VM106 `~/WorkBuddy/nec8/peanuts-build/`），但各有各的号源：

- 本机老脚本 `scripts-backup/build-peanuts.sh <tag> <VC>`：**手填版本号**，完全绕过任何计数器。
- VM106 旧 `next-vc.sh`：本地 `.version-counter` + flock 锁 + 扫本地产物目录——只防 VM106 单机多进程并发，防不了另一台机器。

两边各自发号 → 必然重叠。编号一乱，产物文件名与内容错位、安装时"版本比已装的低"被拒。

## 根治：仓库内计数器 = 唯一真源

- **真源文件**：仓库根 `.version-counter`（纯数字，表示"已发到的最大号"）。
- **分配脚本**：仓库内 `scripts/next-vc.sh`，双机通用（Windows Git Bash / Linux 均可，不依赖 flock）。
- **原理**：取号永远读远端 `origin/main:.version-counter`（不是本地文件），`+1` 后立即 commit + push 占位。Git 的 non-fast-forward 拒绝就是跨机锁：谁先 push 谁拿到号，后者 push 被拒 → 自动重新 pull、重算号、重试。这是乐观锁（CAS），跨平台可靠。

## 用法（打包前必做）

```bash
# 在任一工作目录，打包前先取号（取号即全局占位，失败也不回退）
cd <peanuts-native 工作目录>
VC=$(bash scripts/next-vc.sh)      # 例如输出 83，此号已 push 占位、双机可见

# 查看/预览（不占号）
bash scripts/next-vc.sh --peek     # 下一个号
bash scripts/next-vc.sh --state    # 计数器/下一个/远端 sha

# 编译（把取的号传进去）
VM106: build-peanuts.sh official "$VC" 0.1.11
本机:  build-peanuts.sh official "$VC" ...   # 见下
```

**关键**：号在 `next-vc.sh` 返回那一刻就已全局占位。即使随后编译失败/审计拦下，号也不回退（保持单调，避免旧包覆盖）——所以版本号可能跳号（如 c80 失败、c81 审计拦下、c82 成功），这是正常的，不是 bug。

## 锁与并发

- 不需要 flock：Windows Git Bash 没有 flock，机制完全靠 Git push 的原子性。
- 同一台机器多个终端同时取号也没问题：两个都基于 `origin/main` 算同一个 next，一个 push 成功、另一个被拒后自动重试拿到下一个号。
- 最多重试 8 次（`-u` 参数语义不变）；极端高并发下仍拿不到号会报错退出，不会静默发重号。

## 手动抬高水位

```bash
bash scripts/next-vc.sh --set 100   # 只能调高，调低被拒
```

## 兼容/迁移

- **VM106**：`~/.workbuddy/skills/peanuts-apk-build/scripts/build-peanuts.sh` 的 `VCTOOL` 已改为 `$B/peanuts-native/scripts/next-vc.sh`（仓库内共享真源），旧的 skill 目录内 next-vc.sh（本地计数器+flock 版）弃用；旧 `$B/.version-counter` 与产物扫描不再作号源，仅留档。
- **本机**：新增仓库内 `scripts/build-windows.sh`（Windows 打包统一入口），内部第一步就调 `next-vc.sh` 取号再编译，杜绝手填 VC。`E:/tmp/peanuts-hz/` 下的旧脚本（手填 VC、v0.1.9 工程）为历史遗留，不要用。
- `.version-counter` 随 Git 双机同步，不得手工编辑（要改走 `--set`）。

## 并发验证（2026-12-04）

本机与 VM106 同时调用 `next-vc.sh`：一个拿 85、一个拿 86，均 EXIT=0，counter 正确到 86，无撞号、无 rebase 失败。首版「本地 commit + push，冲突 reset/rebase」方案在 VM106 落后+staged 状态下 rebase 失败（exit 34），已改用 plumbing 临时 index 方案根治。

## 收工自检

打包前后各跑一次 `bash scripts/next-vc.sh --state`，确认 source 是 `origin/main:.version-counter`、双机读到的 counter 一致。
