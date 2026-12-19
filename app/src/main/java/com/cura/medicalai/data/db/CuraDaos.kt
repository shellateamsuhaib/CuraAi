package com.cura.medicalai.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChat(chat: ChatEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: MessageEntity)

    @Query("SELECT * FROM chats ORDER BY updatedAt DESC")
    fun observeChats(): Flow<List<ChatEntity>>

    @Query("SELECT * FROM chats ORDER BY updatedAt DESC")
    suspend fun getAllChats(): List<ChatEntity>

    @Query("SELECT * FROM chats WHERE id = :id LIMIT 1")
    suspend fun getChat(id: String): ChatEntity?

    @Query("SELECT * FROM messages WHERE chatId = :chatId ORDER BY createdAt ASC")
    fun observeMessages(chatId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE chatId = :chatId ORDER BY createdAt ASC")
    suspend fun getMessages(chatId: String): List<MessageEntity>

    @Query("SELECT COUNT(*) FROM messages")
    suspend fun countMessages(): Int

    @Query("SELECT * FROM messages ORDER BY createdAt ASC")
    suspend fun getAllMessages(): List<MessageEntity>

    @Query("DELETE FROM messages WHERE chatId = :chatId")
    suspend fun deleteMessages(chatId: String)

    @Query("DELETE FROM chats WHERE id = :chatId")
    suspend fun deleteChat(chatId: String)

    @Query("DELETE FROM messages")
    suspend fun clearAllMessages()

    @Query("DELETE FROM chats")
    suspend fun clearAllChats()
}

@Dao
interface FlashcardDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(cards: List<FlashcardEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(card: FlashcardEntity)

    @Query("SELECT * FROM flashcards ORDER BY dueAt ASC")
    fun observeAll(): Flow<List<FlashcardEntity>>

    @Query("SELECT * FROM flashcards ORDER BY dueAt ASC")
    suspend fun getAll(): List<FlashcardEntity>

    @Query("UPDATE flashcards SET box = :box, dueAt = :dueAt WHERE id = :id")
    suspend fun schedule(id: String, box: Int, dueAt: Long)

    @Query("UPDATE flashcards SET lastGrade = :grade WHERE id = :id")
    suspend fun recordGrade(id: String, grade: Int)

    @Query("DELETE FROM flashcards WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM flashcards")
    suspend fun clear()
}

@Dao
interface McqDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<McqEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: McqEntity)

    @Query("SELECT * FROM mcq_cards ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<McqEntity>>

    @Query("SELECT * FROM mcq_cards ORDER BY createdAt DESC")
    suspend fun getAll(): List<McqEntity>

    @Query("UPDATE mcq_cards SET selectedIndex = :selectedIndex WHERE id = :id")
    suspend fun recordAnswer(id: String, selectedIndex: Int)

    @Query("DELETE FROM mcq_cards WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM mcq_cards")
    suspend fun clear()
}

@Dao
interface LabDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertResult(result: LabResultEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInteraction(check: InteractionCheckEntity)

    @Query("SELECT * FROM lab_results ORDER BY createdAt DESC")
    fun observeResults(): Flow<List<LabResultEntity>>

    @Query("SELECT * FROM lab_results ORDER BY createdAt DESC")
    suspend fun getResults(): List<LabResultEntity>

    @Query("SELECT * FROM interaction_checks ORDER BY createdAt DESC")
    fun observeInteractions(): Flow<List<InteractionCheckEntity>>

    @Query("SELECT * FROM interaction_checks ORDER BY createdAt DESC")
    suspend fun getInteractions(): List<InteractionCheckEntity>

    @Query("DELETE FROM lab_results")
    suspend fun clearResults()

    @Query("DELETE FROM interaction_checks")
    suspend fun clearInteractions()
}
