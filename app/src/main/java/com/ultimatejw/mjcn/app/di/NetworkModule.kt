package com.ultimatejw.mjcn.app.di

import com.ultimatejw.mjcn.BuildConfig
import java.util.concurrent.TimeUnit
import com.ultimatejw.mjcn.data.remote.AuthApiService
import com.ultimatejw.mjcn.data.remote.CourseHistoryApiService
import com.ultimatejw.mjcn.data.remote.CoursesApiService
import com.ultimatejw.mjcn.data.remote.CurrentCourseApiService
import com.ultimatejw.mjcn.data.remote.InterestApiService
import com.ultimatejw.mjcn.data.remote.MjcnApiService
import com.ultimatejw.mjcn.data.remote.ProfileApiService
import com.ultimatejw.mjcn.data.remote.interceptor.AuthInterceptor
import com.ultimatejw.mjcn.data.remote.interceptor.TokenRefreshAuthenticator
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    fun provideLoggingInterceptor(): HttpLoggingInterceptor =
        HttpLoggingInterceptor().apply {
            // 릴리스 빌드에서는 비밀번호·토큰이 logcat에 남지 않도록 로깅 끔
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BODY
                    else HttpLoggingInterceptor.Level.NONE
        }

    @Singleton
    @Provides
    fun provideOkHttpClient(
        loggingInterceptor: HttpLoggingInterceptor,
        authInterceptor: AuthInterceptor,
        tokenRefreshAuthenticator: TokenRefreshAuthenticator
    ): OkHttpClient =
        OkHttpClient.Builder()
            // AuthInterceptor가 먼저 토큰을 붙인 뒤 logging이 그 결과를 로깅하도록 순서 유지.
            .addInterceptor(authInterceptor)
            .addInterceptor(loggingInterceptor)
            .authenticator(tokenRefreshAuthenticator)
            // AI 채팅 응답은 10초(기본값)를 넘길 수 있음
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

    @Singleton
    @Provides
    fun provideRetrofit(okHttpClient: OkHttpClient): Retrofit =
        Retrofit.Builder()
            .baseUrl(BuildConfig.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

    @Singleton
    @Provides
    fun provideMjcnApiService(retrofit: Retrofit): MjcnApiService =
        retrofit.create(MjcnApiService::class.java)

    @Singleton
    @Provides
    fun provideAuthApiService(retrofit: Retrofit): AuthApiService =
        retrofit.create(AuthApiService::class.java)

    @Singleton
    @Provides
    fun provideProfileApiService(retrofit: Retrofit): ProfileApiService =
        retrofit.create(ProfileApiService::class.java)

    @Singleton
    @Provides
    fun provideInterestApiService(retrofit: Retrofit): InterestApiService =
        retrofit.create(InterestApiService::class.java)

    @Singleton
    @Provides
    fun provideCourseHistoryApiService(retrofit: Retrofit): CourseHistoryApiService =
        retrofit.create(CourseHistoryApiService::class.java)

    @Singleton
    @Provides
    fun provideCurrentCourseApiService(retrofit: Retrofit): CurrentCourseApiService =
        retrofit.create(CurrentCourseApiService::class.java)

    @Singleton
    @Provides
    fun provideCoursesApiService(retrofit: Retrofit): CoursesApiService =
        retrofit.create(CoursesApiService::class.java)

    @Singleton
    @Provides
    fun provideNotificationApiService(retrofit: Retrofit): com.ultimatejw.mjcn.data.remote.NotificationApiService =
        retrofit.create(com.ultimatejw.mjcn.data.remote.NotificationApiService::class.java)
}
