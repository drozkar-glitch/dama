package cz.mares.dama

data class HttpResult(
    val statusCode: Int,
    val body: String,
    val errorMessage: String? = null
) {
    val isSuccess: Boolean
        get() = statusCode in 200..299 && errorMessage == null
}

expect object PlatformBridge {
    val platformName: String
    fun currentTimeMillis(): Long
    fun loadString(key: String): String?
    fun saveString(key: String, value: String)
    fun removeKey(key: String)
    fun performHaptic()
    suspend fun httpRequest(
        method: String,
        url: String,
        jsonBody: String? = null
    ): HttpResult
}
