package com.vocablearn.di

import android.content.Context
import androidx.room.Room
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.SessionManager
import com.vocablearn.data.local.AchievementDao
import com.vocablearn.data.local.DeckDao
import com.vocablearn.data.local.ProgressDao
import com.vocablearn.data.local.ReviewLogDao
import com.vocablearn.data.local.UserDao
import com.vocablearn.data.local.VocabDatabase
import com.vocablearn.data.local.WordDao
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
            .fallbackToDestructiveMigration() // ponytail: init project ships v1; add real migrations before release.
            .build()

    @Provides fun provideUserDao(db: VocabDatabase): UserDao = db.userDao()
    @Provides fun provideDeckDao(db: VocabDatabase): DeckDao = db.deckDao()
    @Provides fun provideWordDao(db: VocabDatabase): WordDao = db.wordDao()
    @Provides fun provideProgressDao(db: VocabDatabase): ProgressDao = db.progressDao()
    @Provides fun provideReviewLogDao(db: VocabDatabase): ReviewLogDao = db.reviewLogDao()
    @Provides fun provideAchievementDao(db: VocabDatabase): AchievementDao = db.achievementDao()

    @Provides @Singleton
    fun provideSessionManager(@ApplicationContext context: Context): SessionManager = SessionManager(context)

    @Provides @Singleton
    fun provideSettingsManager(@ApplicationContext context: Context): SettingsManager = SettingsManager(context)

    @Provides @Singleton
    fun provideClock(): Clock = Clock.systemUTC()
}