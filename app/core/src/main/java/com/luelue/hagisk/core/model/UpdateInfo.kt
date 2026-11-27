package com.luelue.hagisk.core.model

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class ModuleJson(
    val version: String,
    val versionCode: Int,
    val zipUrl: String,
    val changelog: String,
)
