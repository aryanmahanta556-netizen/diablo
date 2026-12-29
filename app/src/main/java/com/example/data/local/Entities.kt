package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * All sensitive string columns store AES-256-GCM ciphertext produced by CryptoManager
 * (prefixed with ENCv1:).
 */
@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val encryptedTitle: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("conversationId")]
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val conversationId: Long,
    val role: String,
    val encryptedContent: String,
    val providerTag: String,
    val timestamp: Long
)

@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val encryptedTitle: String,
    val encryptedContent: String,
    val category: String,
    val syncAllowed: Boolean,
    val approvedForAi: Boolean = false,
    val tag: String = "NOTE",
    val updatedAt: Long
)

@Entity(tableName = "document_drafts")
data class DocumentDraftEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val type: String,
    val encryptedTitle: String,
    val encryptedContent: String,
    val updatedAt: Long
)

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: Int = 1,
    val encryptedJson: String,
    val updatedAt: Long
)

@Entity(tableName = "action_logs")
data class ActionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val actionName: String,
    val encryptedSummary: String,
    val status: String,
    val requiresApproval: Boolean,
    val requiresBiometric: Boolean,
    val timestamp: Long
)

