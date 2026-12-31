package io.onlyhavenviewer.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "favorite_creators")
data class FavoriteCreatorEntity(
    @PrimaryKey val key: String,
    val service: String,
    val creatorId: String,
    val name: String,
    val handle: String? = null,
    val avatarPath: String,
    val favedAtMs: Long,
)

@Entity(tableName = "favorite_posts")
data class FavoritePostEntity(
    @PrimaryKey val key: String,
    val service: String,
    val creatorId: String,
    val postId: String,
    val title: String,
    val creatorName: String? = null,
    val thumbnailPath: String,
    val publishedMs: Long,
    val favedAtMs: Long,
    val imageCount: Int = 0,
    val videoCount: Int = 0,
    val linkCount: Int = 0,
)

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey val key: String,
    val type: String, // "creator" or "post"
    val service: String,
    val creatorId: String,
    val postId: String? = null,
    val title: String,
    val subtitle: String,
    val thumbnailPath: String,
    val visitedAtMs: Long,
)
