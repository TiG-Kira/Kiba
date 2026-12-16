package com.kira.kiba.core.model

import com.google.gson.annotations.SerializedName

/**
 * @author BBS
 * @since  2021/9/6
 */
data class AppUpdateModel(
    /**
     * apk version string
     */
    @SerializedName("apk_version")
    var version: String? = null,

    /**
     * newest apk url
     */
    @SerializedName("apk_url")
    var url: String? = null,

    /**
     * update info
     */
    @SerializedName("apk_info")
    var info: String? = null,

    /**
     * dx2024 json data version string
     */
    @SerializedName("data_version_2")
    var dataVersion2: String? = null,

    /**
     * dx2024 json url
     */
    @SerializedName("data_url_2")
    var dataUrl2: String? = null,

    /**
     * dx2025 json data version string
     */
    @SerializedName("data_version_3")
    var dataVersion3: String? = null,

    /**
     * dx2025 json url
     */
    @SerializedName("data_url_3")
    var dataUrl3: String? = null,

    /**
     * dx2026 json data version string
     */
    @SerializedName("data_version_4")
    var dataVersion4: String? = null,

    /**
     * dx2026 json url
     */
    @SerializedName("data_url_4")
    var dataUrl4: String? = null,

    /**
     * dx2027 json data version string（舞萌DX 2027，含 2027 新曲）。
     * 上游 update.json 持续往后追加版本档位，应用必须跟进读取最高档，
     * 否则曲库永远停在旧版本（历史 4.3.0 只到 dataVersion4，漏掉了 1216 这一档）。
     */
    @SerializedName("data_version_5")
    var dataVersion5: String? = null,

    /**
     * dx2027 json url
     */
    @SerializedName("data_url_5")
    var dataUrl5: String? = null


)