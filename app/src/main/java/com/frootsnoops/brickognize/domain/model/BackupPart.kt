package com.frootsnoops.brickognize.domain.model

data class BackupPart(
    val id: String,
    val name: String,
    val type: String,
    val category: String?,
    val imgUrl: String?,
    val binLabels: List<String>,
    val createdAt: Long,
    val updatedAt: Long
)
