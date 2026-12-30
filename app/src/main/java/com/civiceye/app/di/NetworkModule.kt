package com.civiceye.app.di

import com.civiceye.app.data.api.AdminApiService
import com.civiceye.app.data.api.AiApiService
import com.civiceye.app.data.api.AuthApiService
import com.civiceye.app.data.api.AuthInterceptor
import com.civiceye.app.data.api.ComplaintApiService
import com.civiceye.app.data.api.DashboardApiService
import com.civiceye.app.data.api.DuplicateApiService
import com.civiceye.app.data.api.MapApiService
import com.civiceye.app.data.api.OfficerApiService
import com.civiceye.app.data.api.PriorityApiService
import com.civiceye.app.data.api.TrackingApiService
import com.civiceye.app.data.api.VerificationApiService
import com.civiceye.app.data.api.WorkerApiService
import com.example.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/**
 * Provides networking dependencies (Moshi, OkHttpClient, Retrofit, and AuthApiService).
 * HTTP body logging is enabled ONLY in debug builds and redacts the Authorization header.
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideMoshi(): Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    @Provides
    @Singleton
    fun provideOkHttpClient(authInterceptor: AuthInterceptor): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .addInterceptor(authInterceptor)

        if (BuildConfig.DEBUG) {
            val logging = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BODY
                redactHeader("Authorization")
            }
            builder.addInterceptor(logging)
        }

        return builder.build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient, moshi: Moshi): Retrofit {
        return Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
    }

    @Provides
    @Singleton
    fun provideAuthApiService(retrofit: Retrofit): AuthApiService {
        return retrofit.create(AuthApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideComplaintApiService(retrofit: Retrofit): ComplaintApiService {
        return retrofit.create(ComplaintApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideMapApiService(retrofit: Retrofit): MapApiService {
        return retrofit.create(MapApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideTrackingApiService(retrofit: Retrofit): TrackingApiService {
        return retrofit.create(TrackingApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideAiApiService(retrofit: Retrofit): AiApiService {
        return retrofit.create(AiApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideWorkerApiService(retrofit: Retrofit): WorkerApiService {
        return retrofit.create(WorkerApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideOfficerApiService(retrofit: Retrofit): OfficerApiService {
        return retrofit.create(OfficerApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideDashboardApiService(retrofit: Retrofit): DashboardApiService {
        return retrofit.create(DashboardApiService::class.java)
    }

    @Provides
    @Singleton
    fun providePriorityApiService(retrofit: Retrofit): PriorityApiService {
        return retrofit.create(PriorityApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideDuplicateApiService(retrofit: Retrofit): DuplicateApiService {
        return retrofit.create(DuplicateApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideVerificationApiService(retrofit: Retrofit): VerificationApiService {
        return retrofit.create(VerificationApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideAdminApiService(retrofit: Retrofit): AdminApiService {
        return retrofit.create(AdminApiService::class.java)
    }
}
