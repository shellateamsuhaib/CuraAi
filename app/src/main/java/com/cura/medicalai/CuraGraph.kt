package com.cura.medicalai

import android.content.Context
import com.cura.medicalai.ai.CuraAiRouter
import com.cura.medicalai.ai.SystemPromptFactory
import com.cura.medicalai.core.CuraPreferences
import com.cura.medicalai.core.SecureKeyStore
import com.cura.medicalai.data.db.CuraDatabase
import com.cura.medicalai.data.repo.BackupRepository
import com.cura.medicalai.data.repo.ChatRepository
import com.cura.medicalai.data.repo.LibraryRepository
import com.cura.medicalai.live.AlternateVoiceMode
import com.cura.medicalai.live.CuraLiveCallEngine
import com.cura.medicalai.live.LiveAudioIO
import com.cura.medicalai.media.AttachmentProcessor
import com.cura.medicalai.media.MedicalDictionary
import com.cura.medicalai.media.PdfExporter
import com.cura.medicalai.media.PdfVisionOcr
import com.cura.medicalai.media.Transcriber
import com.cura.medicalai.rag.CuraRagEngine
import com.cura.medicalai.rag.OpenFdaClient
import com.cura.medicalai.rag.PubmedClient

/**
 * Manual dependency container.
 *
 * Every long-lived service is created lazily on first access and lives for the
 * whole process. Screen-scoped objects (ViewModels) resolve their needs from
 * this graph — no reflection-based DI, no KAPT, small APK.
 */
class CuraGraph(
    context: Context,
    val prefs: CuraPreferences,
    val keyStore: SecureKeyStore,
) {
    val appContext: Context = context.applicationContext

    // ---------- Local storage ----------
    val database: CuraDatabase by lazy { CuraDatabase.get(appContext) }
    val chatRepository: ChatRepository by lazy { ChatRepository(database.chatDao()) }
    val libraryRepository: LibraryRepository by lazy {
        LibraryRepository(database.flashcardDao(), database.mcqDao(), database.labDao())
    }
    val backupRepository: BackupRepository by lazy {
        BackupRepository(appContext, database.chatDao(), database.flashcardDao(), database.mcqDao(), database.labDao())
    }

    // ---------- Cloud brains ----------
    val systemPromptFactory: SystemPromptFactory by lazy { SystemPromptFactory(appContext) }
    val router: CuraAiRouter by lazy { CuraAiRouter(keyStore, prefs) }
    val ragEngine: CuraRagEngine by lazy { CuraRagEngine(keyStore) }
    val pubmedClient: PubmedClient by lazy { PubmedClient() }
    val openFdaClient: OpenFdaClient by lazy { OpenFdaClient() }

    // ---------- Media ----------
    val attachmentProcessor: AttachmentProcessor by lazy { AttachmentProcessor(appContext) }
    val pdfVisionOcr: PdfVisionOcr by lazy { PdfVisionOcr(router, attachmentProcessor) }
    val transcriber: Transcriber by lazy { Transcriber(keyStore, router) }
    val pdfExporter: PdfExporter by lazy { PdfExporter(appContext) }
    val dictionary: MedicalDictionary get() = MedicalDictionary

    // ---------- Live call ----------
    val liveAudio: LiveAudioIO by lazy { LiveAudioIO() }
    val liveEngine: CuraLiveCallEngine by lazy {
        CuraLiveCallEngine(keyStore, systemPromptFactory, liveAudio)
    }

    /** Alternate voice mode is created per call session (holds TTS). */
    fun createAlternateVoiceMode(): AlternateVoiceMode =
        AlternateVoiceMode(appContext, router, transcriber)
}
