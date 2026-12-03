package ru.mospolytech.barakholka.data

import com.google.gson.FieldNamingPolicy
import com.google.gson.GsonBuilder
import okhttp3.OkHttpClient
import org.json.JSONObject
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

fun createApi(baseUrl: String, sessions: SessionStore): MarketplaceApi {
    val gson = GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create()
    val client = OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).addInterceptor { chain ->
        val request = chain.request()
        val authentication = request.url.encodedPath.endsWith("/auth/login") ||
            request.url.encodedPath.endsWith("/auth/register")
        val token = sessions.session.value?.token?.takeUnless { authentication }
        val authenticated = if (token == null) request else request.newBuilder()
            .header("Authorization", "Bearer $token").build()
        val response = chain.proceed(authenticated)
        if (response.code == 401 && token != null) sessions.invalidate(token)
        response
    }.build()
    return Retrofit.Builder().baseUrl(baseUrl).client(client)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build().create(MarketplaceApi::class.java)
}

internal class InputError(message: String) : IllegalArgumentException(message)

internal fun Exception.displayMessage(): String = when (this) {
    is HttpException -> {
        val payload = runCatching { response()?.errorBody()?.use { it.string() } }.getOrNull()
        val message = payload?.let {
            runCatching { JSONObject(it).getJSONObject("error").getString("message") }.getOrNull()
        }
        message?.takeIf { code() < 500 } ?: "Сервер временно недоступен. Попробуйте ещё раз."
    }
    is IOException -> "Не удалось связаться с сервером. Проверьте подключение."
    is InputError -> message.orEmpty()
    else -> "Не удалось завершить действие. Попробуйте ещё раз."
}
