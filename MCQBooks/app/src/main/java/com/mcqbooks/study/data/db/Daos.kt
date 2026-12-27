package com.mcqbooks.study.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** One row of the library screen. Removed questions are not counted. */
data class BookSummary(
    val id: Long,
    val name: String,
    val total: Int,
    val starred: Int,
    val seen: Int,
)
