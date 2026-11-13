package com.finora.app.data.api

import com.finora.app.data.session.SessionStore
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

/** Adds the user token to signed-in calls and signs the user out when the backend rejects it. */
@Singleton
class AuthInterceptor @Inject constructor(private val session: SessionStore) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val token = session.token.value
        val signedIn = request.url.encodedPath.startsWith("/api/v1/me")
        val outgoing = if (signedIn && token != null) {
            request.newBuilder().header("Authorization", "Bearer $token").build()
        } else {
            request
        }
        val response = chain.proceed(outgoing)
        if (signedIn && response.code == 401) {
            runBlocking { session.signOut() }
        }
        return response
    }
}
