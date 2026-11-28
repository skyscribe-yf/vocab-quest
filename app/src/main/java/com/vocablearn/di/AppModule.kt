package com.vocablearn.di

import android.content.Context
import androidx.room.Room
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.SessionManager
import com.vocablearn.data.local.AchievementDao
import com.vocablearn.data.local.BackupDao
import com.vocablearn.data.local.DeckDao
import com.vocablearn.data.local.DeviceMetaDao
import com.vocablearn.data.local.FamilyMemberDao
import com.vocablearn.data.local.LearnerEventDao
import com.vocablearn.data.local.LearnerSettingsDao
import com.vocablearn.data.local.ProgressDao
import com.vocablearn.data.local.RaceSummaryDao
import com.vocablearn.data.local.RewardDao
import com.vocablearn.data.local.ReviewLogDao
import com.vocablearn.data.local.SessionCompletionReceiptDao
import com.vocablearn.data.local.SyncTombstoneDao
import com.vocablearn.data.local.ThemeDao
import com.vocablearn.data.local.TrailDao
import com.vocablearn.data.local.UserDao
import com.vocablearn.data.local.VocabDatabase
import com.vocablearn.data.local.WordDao
import com.vocablearn.data.ocr.MimoOcrClient
import com.vocablearn.data.ocr.OcrService
import com.vocablearn.data.p2p.DeviceIdentityStore
import com.vocablearn.data.repository.RoomTrailTransactionRunner
import com.vocablearn.data.repository.TrailTransactionRunner
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides @Singleton
    fun provideDatabase(@ApplicationContext context: Context): VocabDatabase =
        Room.databaseBuilder(context, VocabDatabase::class.java, VocabDatabase.NAME)
            .addMigrations(VocabDatabase.MIGRATION_1_2)
            .addMigrations(VocabDatabase.MIGRATION_2_3)
            .addMigrations(VocabDatabase.MIGRATION_3_4)
            .addMigrations(VocabDatabase.MIGRATION_4_5)
            .addMigrations(VocabDatabase.MIGRATION_5_6)
            .addMigrations(VocabDatabase.MIGRATION_6_7)
            .addMigrations(VocabDatabase.MIGRATION_7_8)
            .build()

    @Provides fun provideUserDao(db: VocabDatabase): UserDao = db.userDao()
    @Provides fun provideDeckDao(db: VocabDatabase): DeckDao = db.deckDao()
    @Provides fun provideWordDao(db: VocabDatabase): WordDao = db.wordDao()
    @Provides fun provideProgressDao(db: VocabDatabase): ProgressDao = db.progressDao()
    @Provides fun provideReviewLogDao(db: VocabDatabase): ReviewLogDao = db.reviewLogDao()
    @Provides fun provideRewardDao(db: VocabDatabase): RewardDao = db.rewardDao()
    @Provides fun provideThemeDao(db: VocabDatabase): ThemeDao = db.themeDao()
    @Provides fun provideAchievementDao(db: VocabDatabase): AchievementDao = db.achievementDao()
    @Provides fun provideTrailDao(db: VocabDatabase): TrailDao = db.trailDao()
    @Provides fun provideBackupDao(db: VocabDatabase): BackupDao = db.backupDao()
    @Provides fun provideSessionCompletionReceiptDao(db: VocabDatabase): SessionCompletionReceiptDao =
        db.sessionCompletionReceiptDao()
    @Provides fun provideLearnerEventDao(db: VocabDatabase): LearnerEventDao = db.learnerEventDao()
    @Provides fun provideLearnerSettingsDao(db: VocabDatabase): LearnerSettingsDao = db.learnerSettingsDao()
    @Provides fun provideSyncTombstoneDao(db: VocabDatabase): SyncTombstoneDao = db.syncTombstoneDao()
    @Provides fun provideRaceSummaryDao(db: VocabDatabase): RaceSummaryDao = db.raceSummaryDao()
    @Provides fun provideFamilyMemberDao(db: VocabDatabase): FamilyMemberDao = db.familyMemberDao()
    @Provides fun provideDeviceMetaDao(db: VocabDatabase): DeviceMetaDao = db.deviceMetaDao()

    @Provides @Singleton
    fun provideTrailTransactionRunner(db: VocabDatabase): TrailTransactionRunner =
        RoomTrailTransactionRunner(db)

    @Provides @Singleton
    fun provideOcrService(): OcrService =
        MimoOcrClient(com.vocablearn.BuildConfig.MIMO_API_KEY)

    @Provides @Singleton
    fun provideSessionManager(@ApplicationContext context: Context): SessionManager = SessionManager(context)

    @Provides @Singleton
    fun provideSettingsManager(
        @ApplicationContext context: Context,
        learnerSettingsDao: LearnerSettingsDao,
        userDao: UserDao,
        identityStore: DeviceIdentityStore,
    ): SettingsManager = SettingsManager.from(context, learnerSettingsDao, userDao, identityStore)

    @Provides @Singleton
    fun provideClock(): Clock = Clock.systemUTC()
}