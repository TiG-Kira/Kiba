package com.kira.kiba.core.model

/**
 * 曲目列表归类方式。
 *
 * - [NONE] 不归类（默认）：按现有排序方式平铺展示；
 * - [VERSION] 按版本：显示版本大类（如「舞萌DX 2024」「CHUNITHM SUN」），
 *   **两个游戏都支持**，分组按版本时间轴从新到旧排列（见 [SongVersionOrder]）；
 * - [LEVEL] 按等级：以每首歌的**每个难度等级**为分组键，**两个游戏都支持**。
 *   一首歌只要有任意难度的等级命中该分类，就出现在该分组里（如某曲
 *   REMAS=15 / MAS=14+ / EXP=13+，则 15、14+、13+ 三组都能看到它）；
 *   分组按等级从高到低排列。
 * - [CHARTER] 按 MASTER 谱师：显示该曲 MASTER 难度谱面的谱师名（仅舞萌）；
 * - [ARTIST] 按曲师：显示歌曲艺术家（仅舞萌）。
 */
enum class SongGroupMode(val key: String, val label: String) {
    NONE("none", "不归类"),
    VERSION("version", "按版本"),
    LEVEL("level", "按等级"),
    CHARTER("charter", "按 MASTER 谱师"),
    ARTIST("artist", "按曲师"),
    ;

    companion object {
        fun fromKey(key: String?): SongGroupMode =
            entries.firstOrNull { it.key == key } ?: NONE
    }
}
