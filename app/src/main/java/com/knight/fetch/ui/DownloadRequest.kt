package com.knight.fetch.ui

data class DownloadRequest(
    val url: String,
    val title: String = "",
    val headers: String = "",
    val direct: Boolean = false,
)
