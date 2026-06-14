package com.github.airshhlay.app.service.quotes.repository

import org.springframework.data.annotation.Id
import org.springframework.data.relational.core.mapping.Column
import org.springframework.data.relational.core.mapping.Table

@Table("quotes")
data class Quote(
    @Id
    val id: Long? = null,
    @Column("chat_id")
    val chatId: Long,
    @Column("message_id")
    val messageId: Long,
    @Column("author_id")
    val authorId: Long? = null,
    @Column("author_name")
    val authorName: String? = null,
    @Column("text_content")
    val textContent: String? = null,
    @Column("added_by_id")
    val addedById: Long,
    @Column("created_at")
    val createdAt: String,
)
