package com.example.mediscanai.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.example.mediscanai.core.DefaultDispatcher
import com.example.mediscanai.core.IoDispatcher
import com.example.mediscanai.data.backup.BackupRepositoryImpl
import com.example.mediscanai.data.local.MediScanDatabase
import com.example.mediscanai.data.local.Migrations
import com.example.mediscanai.data.ocr.MlKitTextRecognition
import com.example.mediscanai.data.repository.DraftRepositoryImpl
import com.example.mediscanai.data.repository.PeopleRepositoryImpl
import com.example.mediscanai.data.repository.ReportRepositoryImpl
import com.example.mediscanai.data.security.KeyVault
import com.example.mediscanai.data.settings.SettingsRepositoryImpl
import com.example.mediscanai.domain.analysis.OnDeviceSummaryGenerator
import com.example.mediscanai.domain.analysis.SummaryGenerator
import com.example.mediscanai.domain.repository.BackupRepository
import com.example.mediscanai.domain.repository.DraftRepository
import com.example.mediscanai.domain.repository.PeopleRepository
import com.example.mediscanai.domain.repository.ReportClassifier
import com.example.mediscanai.domain.repository.ReportRepository
import com.example.mediscanai.domain.repository.SettingsRepository
import com.example.mediscanai.domain.repository.TextRecognitionRepository
import com.example.mediscanai.ml.LiteRtReportClassifier
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides @IoDispatcher
    fun ioDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides @DefaultDispatcher
    fun defaultDispatcher(): CoroutineDispatcher = Dispatchers.Default

    @Provides
    fun clock(): Clock = Clock.systemDefaultZone()

    @Provides @Singleton
    fun database(@ApplicationContext context: Context, vault: KeyVault): MediScanDatabase {
        System.loadLibrary("sqlcipher")
        return Room.databaseBuilder(context, MediScanDatabase::class.java, MediScanDatabase.NAME)
            .openHelperFactory(SupportOpenHelperFactory(vault.databaseKey()))
            .addMigrations(*Migrations.ALL)
            .addCallback(MediScanDatabase.ON_CREATE)
            .build()
    }

    @Provides @Singleton
    fun settingsStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }
}

@Module
@InstallIn(SingletonComponent::class)
interface BindingsModule {
    @Binds fun reports(impl: ReportRepositoryImpl): ReportRepository
    @Binds fun people(impl: PeopleRepositoryImpl): PeopleRepository
    @Binds fun backups(impl: BackupRepositoryImpl): BackupRepository
    @Binds fun drafts(impl: DraftRepositoryImpl): DraftRepository
    @Binds fun ocr(impl: MlKitTextRecognition): TextRecognitionRepository
    @Binds fun classifier(impl: LiteRtReportClassifier): ReportClassifier
    @Binds fun settings(impl: SettingsRepositoryImpl): SettingsRepository
    @Binds fun summaries(impl: OnDeviceSummaryGenerator): SummaryGenerator
}
