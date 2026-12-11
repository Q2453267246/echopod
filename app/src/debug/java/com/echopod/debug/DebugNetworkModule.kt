package com.echopod.debug

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import okhttp3.Interceptor

/** 只在 debug 构建里：把 [SeedFeedInterceptor] 加进 main 里 `NetworkInterceptorsModule` 声明的拦截器集合。 */
@Module
@InstallIn(SingletonComponent::class)
interface DebugNetworkModule {
    @Binds
    @IntoSet
    fun seedFeedInterceptor(interceptor: SeedFeedInterceptor): Interceptor
}
