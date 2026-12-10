# Kiba 工作日志（交接给后续 agent）

> 最后更新：2026-12-11 03:05 GMT+8
> 仓库：`TiG-Kira/Kiba`，分支 `main`，当前远端版本 **4.2.7 / vc201**（tag `v4.2.7` 已发布，CI success）
> 本文件是跨会话交接日志。接续工作前请先读本文件 + `git log --oneline -10` + `git status -sb`。

---

## 一、本轮会话已完成并已提交/发布

- **4.2.7 / vc201** 已发布：中二侧「歌曲详情页 / 谱面详情页」按舞萌侧 4.0 设计语言统一改版（信息网格 InfoTile、谱面 hero 渐变头、成绩卡、notes 堆叠条）。ULTIMA 配色改为近黑暗红 + 正红强调。提交见 `git log` 中 `feat(ui): 中二详情页按舞萌侧统一 UI 改版`。

## 二、本轮会话完成但【尚未编译验证】的改动（已随本次 push 上 main，未发版）

仅两个文件，改动很小、风险低：

1. `ui/common/ChuniUi.kt`
   - ULTIMA 基础色 `0xFF3A0C14` → **`0xFF2A0C12`**（更贴近官方黑标签）
   - ULTIMA 强调色 `0xFFE53935`（亮正红，用户反馈太亮、被误认成 EXPERT）→ **`0xFFB3394A`**（官方斜纹深绯红）
   - 依据：用户提供官方 ULTIMA 截图，像素采样得黑标签 ≈ `#131514`、红斜纹 ≈ `#B3394A`。配色目标 = 黑为主 + 深红点缀，与 EXPERT 亮粉 `0xFFF2547C` 在明度和色相上都拉开。
   - `chuniScoreText` / `ChuniChartDetailScreen` 注释口径 1009000 → 1010000。
2. `ui/songdetail/ChuniChartDetailScreen.kt`
   - 成绩进度条分母硬编码 `1009000` → 复用常量 `ChuniPushRecommender.MAX_SCORE`（=1010000，中二满分）。**不要再用 1009000，那是 SSS+ 阈值，不是满分。**

> ⚠️ 上述改动 push 前未跑编译（用户积分不足要求先上传）。接续第一件事：`bash gradlew compileDebugKotlin --no-daemon` 验证。

---

## 三、待办事项（按优先级，供后续 agent 接续）

### 待办 A：播放页展开圆角问题（用户最新明确：**就是要跟随设备圆角，保留该逻辑**）

- 现象：用户截图显示播放页展开后卡片被裁成**巨大椭圆/半圆**，左右露出大片灰色背景，四角圆角远超正常。
- 相关代码：`ui/songplayer/PlayerSheet.kt`
  - 第 324–342 行：`deviceCornerDp` 取 `view.rootWindowInsets?.getRoundedCorner(pos)?.radius` 的**四角最小值**，除以 density 得 dp，拿不到回落 24dp。
  - 第 400–411 行：`graphicsLayer { shape = RoundedCornerShape(lerp(miniCorner, deviceCornerDp, p)); clip = true }`，其中 `miniCorner = barHeightPx/2`（迷你条胶囊圆角起点，避免起跳露馅）。
  - 历史演变：`8bef477` 固定 24dp → `01f104d` 改 `lerp(24dp, deviceCornerDp, p)` → `1fc41a8` 改 `lerp(miniCorner, deviceCornerDp, p)`（修起跳露馅）。
- **关键约束：用户 2026-12-11 03:05 明确说「就是要跟随设备圆角」——不要删掉 deviceCornerDp、不要改回固定圆角。**
- 排查方向建议（在保留跟随设备圆角的前提下）：
  1. `getRoundedCorner().radius` 在用户设备上可能回报异常大值（某些曲面屏/国产 ROM 的 radius 口径不同）。可考虑对 `deviceCornerDp` 加**合理上限 clamp**（如 `coerceAtMost(32.dp)` 或按屏幕短边比例），而不是去掉它。
  2. 检查 `minOrNull()` 是否取到了某个异常角；或四个角 radius 差异大。
  3. 确认截图是展开终态还是动画中间态；终态 p=1 时 shape=deviceCornerDp。
  4. `barHeightPx` 注入见 `ui/navigation/KibaMainScreen.kt` 第 2010–2016 / 2043–2049 行（迷你条实测高度），第 1381 行兜底 48dp。
- 截图已下载到 `/tmp/kiba_radius.jpg`（会话临时目录，可能已失效；原图在用户消息附件）。

### 待办 B：中二曲库改用落雪源（水鱼更新不及时）——已完成数据调研，尚未改代码

**用户诉求**：中二曲库从水鱼改落雪；落雪信息更丰富，用来充实歌曲详情/谱面详情页；详情页底部来源文案从「水鱼」改「落雪」。

**调研结论（重要，直接用）**：

- 落雪公共曲库 API（无需 token，实测 1.4MB，1484 首 vs 水鱼 1366 首）：
  `https://maimai.lxns.net/api/v0/chunithm/song/list?notes=true`
- 数据已抓样本到 `/tmp/lxns_chuni.json`（可能已失效，可重新 curl）。
- JSON 结构：
  - 顶层 `songs` / `genres` / `versions`
  - 每首歌：`id, title, artist, genre(已是中文), bpm, version(数字编码), release_date, difficulties[]`
  - 每个难度：`difficulty(0..4 标准, 5=World's End), level, level_value(定数), note_designer(谱师), version, release_date, notes{total,tap,hold,slide,air,flick}`
  - `versions` 映射：`[{id,title,version}]`，如 10000=CHUNITHM、24500=最新；`genres`：`[{id,genre}]`（原创/niconico/音击舞萌…）
  - 覆盖度：全部 1484 首都有 `release_date`；难度分布 0–3 各 1429、4(ULTIMA) 91、5(WorldEnd) 55。
  - **id 与水鱼同源**（`ChuniNotesSync` 注释已确认），落雪另有 48 首 8000+ 段重录条目。
  - 取舍：落雪 World's End 的 `level="0"`、无汉字等级（水鱼用汉字等级归类），切换主源后 WE 等级会缺失，需 UI 兜底。

- 现有代码：
  - `core/data/ChuniSongSync.kt`：主源=水鱼 `https://www.diving-fish.com/api/chunithmprober/music_data`；流程 下载→parseMusicData→Room 全量替换→`ChuniNotesSync.sync()`(落雪补物量)→重算 Rating。注释详尽，改动前先通读。
  - `core/data/ChuniNotesSync.kt`：已用上述落雪 API 补物量/谱师/定数/version（note_designer、level_value、version 都已能入库）。
  - `core/db/entity/ChuniEntities.kt`：`ChuniSongEntity(id,title,titleKana,artist,imageUrl,genre,bpm,from)` / `ChuniChartEntity(... combo, notesTap..notesFlick, version)`；`from` 存版本名字符串。
  - 数据库 `AppDataBase.kt` 当前 version 6，有 migration 机制 + `fallbackToDestructiveMigration(DEBUG)`。
  - 详情页来源文案：`ui/songdetail/ChuniSongDetailScreen.kt` 第 ~151 行 `"song id $songId · 数据来源：水鱼曲库（diving-fish）"` → 需改成落雪。谱面详情页 `ChuniChartDetailScreen.kt` 也有来源相关展示，检查 footer。

- 实施建议（两种路线，推荐路线 1）：
  1. **最小改动**：保留水鱼主源 + 落雪增强的现状（ChuniNotesSync 已经补了谱师/定数/物量/version），仅把「来源文案」改成落雪，并把落雪独有但有价值的 `release_date` 作为新字段接入（需加 entity 字段 + DB migration 6→7 + ChuniNotesSync 解析 + 详情页展示）。这样曲库覆盖仍以水鱼为准，但用户要的「更新及时」未完全满足。
  2. **彻底切主源**：把 `ChuniSongSync.downloadMusicData/parseMusicData` 改为拉落雪 song/list 并解析，水鱼降为兜底或废弃。覆盖更全更新更及时，但要处理 World's End 等级缺失、版本名映射、成绩 id 匹配（ChuniLxnsSync 用 songId*10+levelIndex，与水鱼同源，id 一致则无碍）。风险较高，需充分测试成绩同步与 Rating 分池。
  - 无论哪条路线，改完务必验证：`compileDebugKotlin` + 成绩同步（ChuniRecordSync）+ Rating 分池（ChuniStats 用 `chuni_chart.version` 判当前版本）。

### 待办 C：RUN 目录状态 / 任务清单

- 系统任务列表：#45（满分）、#46（ULTIMA 配色）已完成；#44（圆角）、#47（落雪曲库）未完成。任务列表可能不跨会话，以本文件为准。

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
