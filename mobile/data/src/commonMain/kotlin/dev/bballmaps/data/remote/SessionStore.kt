package dev.bballmaps.data.remote

import com.apollographql.apollo.api.http.HttpRequest
import com.apollographql.apollo.api.http.HttpResponse
import com.apollographql.apollo.network.http.HttpInterceptor
import com.apollographql.apollo.network.http.HttpInterceptorChain
import com.russhwolf.settings.Settings

/** The session token, kept between launches. */
internal class SessionStore(private val settings: Settings = Settings()) {
    var token: String?
        get() = settings.getStringOrNull(KEY)
        set(value) = if (value == null) settings.remove(KEY) else settings.putString(KEY, value)

    private companion object {
        const val KEY = "session_token"
    }
}

/** Sends the stored token as `Authorization: Bearer …` on every request. */
internal class AuthInterceptor(private val session: SessionStore) : HttpInterceptor {
    override suspend fun intercept(request: HttpRequest, chain: HttpInterceptorChain): HttpResponse {
        val token = session.token ?: return chain.proceed(request)
        return chain.proceed(request.newBuilder().addHeader("Authorization", "Bearer $token").build())
    }
}
