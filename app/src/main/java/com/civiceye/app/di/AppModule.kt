package com.civiceye.app.di

import android.content.Context
import androidx.room.Room
import com.civiceye.app.data.local.AdminCacheDao
import com.civiceye.app.data.local.CivicEyeDatabase
import com.civiceye.app.data.local.DashboardCacheDao
import com.civiceye.app.data.local.DuplicateCacheDao
import com.civiceye.app.data.local.EncryptedDataStoreTokenStorage
import com.civiceye.app.data.local.NotificationDao
import com.civiceye.app.data.local.OfficerComplaintDao
import com.civiceye.app.data.local.PendingSyncDao
import com.civiceye.app.data.local.PriorityCacheDao
import com.civiceye.app.data.local.RepairPhotoDao
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.local.TrackedComplaintDao
import com.civiceye.app.data.local.VerificationCacheDao
import com.civiceye.app.data.local.WorkTaskDao
import com.civiceye.app.data.repository.AdminRepository
import com.civiceye.app.data.repository.AiRepository
import com.civiceye.app.data.repository.AuthRepository
import com.civiceye.app.data.repository.ComplaintRepository
import com.civiceye.app.data.repository.DashboardRepository
import com.civiceye.app.data.repository.DuplicateRepository
import com.civiceye.app.data.repository.FakeAdminRepository
import com.civiceye.app.data.repository.FakeAiRepository
import com.civiceye.app.data.repository.FakeAuthRepository
import com.civiceye.app.data.repository.FakeComplaintRepository
import com.civiceye.app.data.repository.FakeDashboardRepository
import com.civiceye.app.data.repository.FakeDuplicateRepository
import com.civiceye.app.data.repository.FakeMapRepository
import com.civiceye.app.data.repository.FakeOfficerRepository
import com.civiceye.app.data.repository.FakePriorityRepository
import com.civiceye.app.data.repository.FakeTrackingRepository
import com.civiceye.app.data.repository.FakeVerificationRepository
import com.civiceye.app.data.repository.FakeWorkerRepository
import com.civiceye.app.data.repository.MapRepository
import com.civiceye.app.data.repository.OfficerRepository
import com.civiceye.app.data.repository.PriorityRepository
import com.civiceye.app.data.repository.RemoteAdminRepository
import com.civiceye.app.data.repository.RemoteAiRepository
import com.civiceye.app.data.repository.RemoteAuthRepository
import com.civiceye.app.data.repository.RemoteComplaintRepository
import com.civiceye.app.data.repository.RemoteDashboardRepository
import com.civiceye.app.data.repository.RemoteDuplicateRepository
import com.civiceye.app.data.repository.RemoteMapRepository
import com.civiceye.app.data.repository.RemoteOfficerRepository
import com.civiceye.app.data.repository.RemotePriorityRepository
import com.civiceye.app.data.repository.RemoteTrackingRepository
import com.civiceye.app.data.repository.RemoteVerificationRepository
import com.civiceye.app.data.repository.RemoteWorkerRepository
import com.civiceye.app.data.repository.TrackingRepository
import com.civiceye.app.data.repository.VerificationRepository
import com.civiceye.app.data.repository.WorkerRepository
import com.example.BuildConfig
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Binds storage and switches repositories cleanly using `BuildConfig.USE_MOCK_API`.
 * To connect to your real FastAPI server, flip `USE_MOCK_API` to `false` in `app/build.gradle.kts`.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class StorageModule {

    @Binds
    @Singleton
    abstract fun bindSecureTokenStorage(
        impl: EncryptedDataStoreTokenStorage,
    ): SecureTokenStorage
}

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {

    @Provides
    @Singleton
    fun provideAuthRepository(
        fakeRepository: FakeAuthRepository,
        remoteRepository: RemoteAuthRepository,
    ): AuthRepository {
        return if (BuildConfig.USE_MOCK_API) fakeRepository else remoteRepository
    }
}

@Module
@InstallIn(SingletonComponent::class)
object ComplaintRepositoryModule {

    @Provides
    @Singleton
    fun provideComplaintRepository(
        fakeRepository: FakeComplaintRepository,
        remoteRepository: RemoteComplaintRepository,
    ): ComplaintRepository {
        return if (BuildConfig.USE_MOCK_API) fakeRepository else remoteRepository
    }
}

@Module
@InstallIn(SingletonComponent::class)
object MapRepositoryModule {

    @Provides
    @Singleton
    fun provideMapRepository(
        fakeRepository: FakeMapRepository,
        remoteRepository: RemoteMapRepository,
    ): MapRepository {
        return if (BuildConfig.USE_MOCK_API) fakeRepository else remoteRepository
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideCivicEyeDatabase(
        @ApplicationContext context: Context,
    ): CivicEyeDatabase {
        return Room.databaseBuilder(
            context,
            CivicEyeDatabase::class.java,
            "civiceye_cache.db",
        ).fallbackToDestructiveMigration(dropAllTables = true).build()
    }

    @Provides
    fun provideNotificationDao(db: CivicEyeDatabase): NotificationDao = db.notificationDao()

    @Provides
    fun provideTrackedComplaintDao(db: CivicEyeDatabase): TrackedComplaintDao = db.trackedComplaintDao()

    @Provides
    fun provideWorkTaskDao(db: CivicEyeDatabase): WorkTaskDao = db.workTaskDao()

    @Provides
    fun provideRepairPhotoDao(db: CivicEyeDatabase): RepairPhotoDao = db.repairPhotoDao()

    @Provides
    fun providePendingSyncDao(db: CivicEyeDatabase): PendingSyncDao = db.pendingSyncDao()

    @Provides
    fun provideOfficerComplaintDao(db: CivicEyeDatabase): OfficerComplaintDao = db.officerComplaintDao()

    @Provides
    fun provideDashboardCacheDao(db: CivicEyeDatabase): DashboardCacheDao = db.dashboardCacheDao()

    @Provides
    fun providePriorityCacheDao(db: CivicEyeDatabase): PriorityCacheDao = db.priorityCacheDao()

    @Provides
    fun provideDuplicateCacheDao(db: CivicEyeDatabase): DuplicateCacheDao = db.duplicateCacheDao()

    @Provides
    fun provideVerificationCacheDao(db: CivicEyeDatabase): VerificationCacheDao = db.verificationCacheDao()

    @Provides
    fun provideAdminCacheDao(db: CivicEyeDatabase): AdminCacheDao = db.adminCacheDao()
}

@Module
@InstallIn(SingletonComponent::class)
object TrackingRepositoryModule {

    @Provides
    @Singleton
    fun provideTrackingRepository(
        fakeRepository: FakeTrackingRepository,
        remoteRepository: RemoteTrackingRepository,
    ): TrackingRepository {
        return if (BuildConfig.USE_MOCK_API) fakeRepository else remoteRepository
    }
}

@Module
@InstallIn(SingletonComponent::class)
object AiRepositoryModule {

    @Provides
    @Singleton
    fun provideAiRepository(
        fakeRepository: FakeAiRepository,
        remoteRepository: RemoteAiRepository,
    ): AiRepository {
        return if (BuildConfig.USE_MOCK_API) fakeRepository else remoteRepository
    }
}

@Module
@InstallIn(SingletonComponent::class)
object WorkerRepositoryModule {

    @Provides
    @Singleton
    fun provideWorkerRepository(
        fakeRepository: FakeWorkerRepository,
        remoteRepository: RemoteWorkerRepository,
    ): WorkerRepository {
        return if (BuildConfig.USE_MOCK_API) fakeRepository else remoteRepository
    }
}

@Module
@InstallIn(SingletonComponent::class)
object OfficerRepositoryModule {

    @Provides
    @Singleton
    fun provideOfficerRepository(
        fakeRepository: FakeOfficerRepository,
        remoteRepository: RemoteOfficerRepository,
    ): OfficerRepository {
        return if (BuildConfig.USE_MOCK_API) fakeRepository else remoteRepository
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DashboardRepositoryModule {

    @Provides
    @Singleton
    fun provideDashboardRepository(
        fakeRepository: FakeDashboardRepository,
        remoteRepository: RemoteDashboardRepository,
    ): DashboardRepository {
        return if (BuildConfig.USE_MOCK_API) fakeRepository else remoteRepository
    }
}

@Module
@InstallIn(SingletonComponent::class)
object PriorityRepositoryModule {

    @Provides
    @Singleton
    fun providePriorityRepository(
        fakeRepository: FakePriorityRepository,
        remoteRepository: RemotePriorityRepository,
    ): PriorityRepository {
        return if (BuildConfig.USE_MOCK_API) fakeRepository else remoteRepository
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DuplicateRepositoryModule {

    @Provides
    @Singleton
    fun provideDuplicateRepository(
        fakeRepository: FakeDuplicateRepository,
        remoteRepository: RemoteDuplicateRepository,
    ): DuplicateRepository {
        return if (BuildConfig.USE_MOCK_API) fakeRepository else remoteRepository
    }
}

@Module
@InstallIn(SingletonComponent::class)
object VerificationRepositoryModule {

    @Provides
    @Singleton
    fun provideVerificationRepository(
        fakeRepository: FakeVerificationRepository,
        remoteRepository: RemoteVerificationRepository,
    ): VerificationRepository {
        return if (BuildConfig.USE_MOCK_API) fakeRepository else remoteRepository
    }
}

@Module
@InstallIn(SingletonComponent::class)
object AdminRepositoryModule {

    @Provides
    @Singleton
    fun provideAdminRepository(
        fakeRepository: FakeAdminRepository,
        remoteRepository: RemoteAdminRepository,
    ): AdminRepository {
        return if (BuildConfig.USE_MOCK_API) fakeRepository else remoteRepository
    }
}
