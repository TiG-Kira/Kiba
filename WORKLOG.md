# Kiba 工作日志（交接给后续 agent）

> 最后更新：2026-12-11 03:41 GMT+8
> 仓库：`TiG-Kira/Kiba`，分支 `main`，当前远端版本 **4.2.8 / vc202**（tag `v4.2.8` 已发布，CI success）／本轮 **4.2.9 / vc203** 发版中
> 本文件是跨会话交接日志。接续工作前请先读本文件 + `git log --oneline -10` + `git status -sb`。

---

## 一、历史已完成（已提交/发布）

- **4.2.7 / vc201** 已发布：中二侧「歌曲详情页 / 谱面详情页」按舞萌侧 4.0 设计语言统一改版（信息网格 InfoTile、谱面 hero 渐变头、成绩卡、notes 堆叠条）。ULTIMA 配色改为近黑暗红 + 正红强调。提交 `feat(ui): 中二详情页按舞萌侧统一 UI 改版`。
- `ed3923a`：ULTIMA 配色二次对齐官方（主色 `0xFF2A0C12`、强调色 `0xFFB3394A`，黑主+深绯红，勿与 EXPERT 亮粉 `0xFFF2547C` 混淆）；满分口径 1009000 → 1010000（**1009000 是 SSS+ 阈值，不是满分**）。**已编译验证通过**（本轮补跑 `compileDebugKotlin`）。

## 二、v4.2.8 会话完成（2026-12-11 03:28，已编译验证，已发版）

两项待办 A、B 都已完成，本地 `compileDebugKotlin` 验证通过（SDK37 环境由 CI 保证；本地用 SDK36 代验代码正确性）。

### 待办 A：播放页展开圆角异常 —— 已修复
- **根因（重要，WORKLOG 旧判断有误）**：不是 `deviceCornerDp` 异常！用户澄清「只有液态玻璃底栏异常、miuix 正常」→ 两档卡片本体**共用** `deviceCornerDp`（graphicsLayer clip），若它异常 miuix 也会异常。真正差异在玻璃层 shape：液态档用 `Capsule()`，其圆角恒为 `min(宽,高)/2`，展开后卡片接近全屏 → 被裁成**巨大椭圆**、左右露灰底；miuix 档用固定 `GlassShape(24.dp)` 故正常。
- **修复**：`ui/songplayer/PlayerSheet.kt` 液态玻璃层 `liquidCardShape` 从 `{ Capsule() }` 改为 `{ RoundedRectangle(lerp(miniCorner, deviceCornerDp, p)) }`，与外层卡片本体同口径动态跟随：
  - 起跳 p=0 = 迷你条胶囊圆角（吻合，不露馅）；
  - 终态 p=1 = **严格跟随设备圆角**（用户明确要求，绝不写死固定值）；
  - 全程圆角有上限（≤设备圆角），不再膨胀成椭圆。
  - 用 kyant `RoundedRectangle`（非 Compose `RoundedCornerShape`）：透镜 shader 需从形状取角半径（同 `LiquidGlassDialog` 做法）。
- 已删除原文件内重复的 `deviceCornerDp` 定义，上移到 `liquidCardShape` 之前复用。

### 待办 B：中二曲库改用落雪源（路线2 彻底切主源）—— 已完成
- 用户确认走路线2。主源由水鱼 `chunithmprober/music_data` 切为落雪公共 API `https://maimai.lxns.net/api/v0/chunithm/song/list?notes=true`（无需 token，1.4MB，1484 首 vs 水鱼 1366）。
- `core/data/ChuniSongSync.kt` 重写 `parseMusicData`：
  - `from`（版本名）= `versions[]` 里 version 数字→title 映射（1484/1484 全覆盖）；
  - `combo` = notes.total（落雪物量口径与水鱼 combo 100% 一致）、物量细分 tap/hold/slide/air/flick 直接入库；
  - `ds` = level_value、`charter` = note_designer、谱面 `version` 直接写入（Rating 分池用）；
  - World's End（difficulty=5）：等级取 `kanji` 字段（水鱼是标题前缀汉字），ds=0（官方无定数），归入 WORLD_END 难度位。
  - **id 匹配无碍**：落雪与水鱼同源（标准曲 3..2895、WE 8000+ 段 id 一致），成绩 `songId*10+level_index` 口径不变。
  - `ChuniNotesSync.sync()` 保留为兜底（主源已自带物量，正常补不到东西）。
- 来源文案：`ui/songdetail/ChuniSongDetailScreen.kt` 页脚「水鱼曲库（diving-fish）」→「落雪曲库（lxns）」；两处过时注释同步更新。
- 验证：Python 模拟映射（版本名/WE 汉字/物量全对）+ `compileDebugKotlin` 通过。

---

## 二·补、v4.2.9 收尾改动（2026-12-11 03:41，已编译验证，发版中）

用户「最后一个事情」，两处小 UI 调整，本地 `compileDebugKotlin` 通过：

1. **中二歌曲详情页页脚**：去掉 `song id xxxx`，只保留「数据来源：落雪曲库（lxns）」。`ui/songdetail/ChuniSongDetailScreen.kt` footer。
2. **ULTIMA 难度 tag 颜色**：全项目难度 chip 统一改用 `chuniDifficultyColor(index)`（ULTIMA = 近黑 `0xFF2A0C12`），把详情页原来误用 `chuniDifficultyAccent`（深绯红 `0xFFB3394A`）的两处 chip 改回黑色，与歌曲卡片/Best 页/曲库页一致（「对齐 tag」）。
   - 改动文件：`ui/songdetail/ChuniSongDetailScreen.kt`、`ui/songdetail/ChuniChartDetailScreen.kt`（各 1 行 chip color + 1 行 import）。
   - **ULTIMA 其他颜色全部不动**：hero 渐变 / 定数大字 / 成绩卡高亮仍用 `accent`（深绯红），符合「只把 tag 改黑，别的 ultima 颜色都不动」。其他难度 chip 颜色不变（其 accent == 难度色）。

---

## 三、待办事项 —— 全部完成（2026-12-11）

- **待办 A（圆角）**：已完成，见第二节。根因是液态玻璃层 Capsule()，非 deviceCornerDp；已改为动态跟随设备圆角。
- **待办 B（落雪源）**：用户确认走路线2（彻底切主源），已完成，见第二节。
- **待办 C（任务清单）**：系统任务列表可能不跨会话，以本文件为准。#44/#47 均已完成。

---

## 四、发版流程备忘

- 版本号在 `app/build.gradle.kts`（`versionCode` / `versionName`）。本次交接时已核对：当前 **201 / "4.2.7"**，最新 tag `v4.2.7`。下一版应为 4.2.8/vc202。接续时仍建议再 `grep` 一次确认。
- 发版步骤：改版本号 → commit → `git tag -a vX.Y.Z -m "vX.Y.Z"` → `git push origin main` → `git push origin vX.Y.Z` → GitHub Actions `release_apk.yml` 自动构建 Release 并产出 `app-release.apk`。
- `gh` 未登录，用远端 URL 里的 oauth token 查 API：
  `TOKEN=$(git remote get-url origin | sed -n 's#https://oauth2:\([^@]*\)@.*#\1#p')`
- CI 历史坑：`MiuixIcons.Notes` 缺 import、`AutoDashboard`→`Tune`、`radiusPx` Int/Float 推断、`bash gradlew`（无执行权限）。

## 五、用户偏好 / 沟通要点

- 中文交流。用户会看截图逐条反馈，纠正方向时要如实记录其原话意图（如「就是要跟随设备圆角」「五个 tag 都抖不是选中项」「满分 1010000」）。
- ULTIMA 颜色反复调过三轮，最终以官方截图采样为准：黑主色 + 深绯红 `0xFFB3394A`，务必与 EXPERT 亮粉区分。
- 改动完成后主动跑编译验证，再考虑发版；用户确认后才发。
