package com.meshlink.emergency.core.models

import kotlinx.serialization.Serializable

/** 地理位置（文档 4.4 / 4.10 节） */
@Serializable
data class LocationPayload(
    val lat: Double,
    val lng: Double,
    /** 精度，单位米 */
    val accuracy: Int? = null,
    val source: String? = null, // gps|cell|wifi|manual|last_known
)

/** 位置共享模式（文档 4.10 节） */
@Serializable
enum class LocationSharingMode { none, approximate, precise, manual, last_known }
