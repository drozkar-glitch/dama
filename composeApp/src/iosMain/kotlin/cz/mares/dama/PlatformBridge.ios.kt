@file:OptIn(
    kotlinx.cinterop.ExperimentalForeignApi::class,
    kotlinx.cinterop.BetaInteropApi::class
)

package cz.mares.dama

import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.*
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import kotlin.coroutines.resume

actual object PlatformBridge {
    actual val platformName: String = "iOS"

    actual fun currentTimeMillis(): Long =
        (NSDate().timeIntervalSince1970 * 1000.0).toLong()

    actual fun loadString(key: String): String? =
        NSUserDefaults.standardUserDefaults.stringForKey(key)

    actual fun saveString(key: String, value: String) {
        NSUserDefaults.standardUserDefaults.setObject(value, forKey = key)
    }

    actual fun removeKey(key: String) {
        NSUserDefaults.standardUserDefaults.removeObjectForKey(key)
    }

    actual fun performHaptic() {
        try {
            val generator = UIImpactFeedbackGenerator(
                style = UIImpactFeedbackStyle.UIImpactFeedbackStyleLight
            )
            generator.prepare()
            generator.impactOccurred()
        } catch (_: Throwable) {
        }
    }

    actual suspend fun httpRequest(
        method: String,
        url: String,
        jsonBody: String?
    ): HttpResult = suspendCancellableCoroutine { continuation ->
        val nsUrl = NSURL.URLWithString(url)
        if (nsUrl == null) {
            continuation.resume(
                HttpResult(statusCode = 0, body = "", errorMessage = "Neplatná URL adresa")
            )
            return@suspendCancellableCoroutine
        }

        val request = NSMutableURLRequest.requestWithURL(nsUrl)
        request.setHTTPMethod(method.uppercase())
        request.setTimeoutInterval(10.0)
        request.setValue("application/json", forHTTPHeaderField = "Accept")

        if (jsonBody != null) {
            request.setValue(
                "application/json; charset=utf-8",
                forHTTPHeaderField = "Content-Type"
            )
            val bodyData: NSData? =
                NSString.create(string = jsonBody).dataUsingEncoding(NSUTF8StringEncoding)
            request.setHTTPBody(bodyData)
        }

        val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, error ->
            if (!continuation.isActive) return@dataTaskWithRequest
            if (error != null) {
                continuation.resume(
                    HttpResult(
                        statusCode = 0,
                        body = "",
                        errorMessage = error.localizedDescription
                    )
                )
            } else {
                val code = (response as? NSHTTPURLResponse)?.statusCode?.toInt() ?: 200
                val text = if (data != null && data.length > 0uL) {
                    NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString() ?: ""
                } else {
                    ""
                }
                continuation.resume(HttpResult(statusCode = code, body = text))
            }
        }
        continuation.invokeOnCancellation { task.cancel() }
        task.resume()
    }
}
