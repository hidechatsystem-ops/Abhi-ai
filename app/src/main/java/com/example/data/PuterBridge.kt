package com.example.data

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.util.Log
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.lang.ref.WeakReference
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class PuterException(message: String) : Exception(message)

/**
 * Free backup AI using Puter.js (https://developer.puter.com), run inside a hidden WebView.
 * Chat answers and ElevenLabs voice come from Puter. The first use opens Puter's sign-in.
 */
object PuterBridge {
    private const val TAG = "PuterBridge"
    private const val BASE_URL = "https://abhi-ai.app/"
    private const val READY_TIMEOUT_MS = 20_000L
    private const val MAX_SPEECH_CHARS = 2_400

    private val main = Handler(Looper.getMainLooper())
    private var activityRef: WeakReference<Activity>? = null
    private var webView: WebView? = null
    private var ready = CompletableDeferred<Unit>()
    private var popupDialog: Dialog? = null

    private sealed class ChatEvent {
        data class Chunk(val text: String) : ChatEvent()
        data class Done(val text: String) : ChatEvent()
        data class Failed(val message: String) : ChatEvent()
    }

    private class SpeechCallbacks(
        val onStart: () -> Unit,
        val onDone: () -> Unit,
        val onError: (String) -> Unit
    )

    private val chats = ConcurrentHashMap<String, (ChatEvent) -> Unit>()
    private val speeches = ConcurrentHashMap<String, SpeechCallbacks>()

    val isAttached: Boolean get() = webView != null

    @SuppressLint("SetJavaScriptEnabled")
    private fun configure(view: WebView) {
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            cacheMode = WebSettings.LOAD_DEFAULT
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, true)
    }

    /** Call once from the Activity after setContent. */
    @SuppressLint("JavascriptInterface")
    fun attach(activity: Activity) {
        activityRef = WeakReference(activity)
        if (webView != null) return
        try {
            val view = WebView(activity)
            configure(view)
            view.addJavascriptInterface(JsBridge, "AndroidBridge")
            view.webViewClient = WebViewClient()
            view.webChromeClient = object : WebChromeClient() {
                override fun onCreateWindow(
                    parent: WebView?, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message?
                ): Boolean = openPopup(resultMsg)
            }
            activity.addContentView(view, ViewGroup.LayoutParams(1, 1))
            webView = view
            ready = CompletableDeferred()
            val html = activity.assets.open("puter_bridge.html").bufferedReader().use { it.readText() }
            view.loadDataWithBaseURL(BASE_URL, html, "text/html", "UTF-8", null)
        } catch (e: Exception) {
            Log.e(TAG, "Could not start Puter WebView", e)
            webView = null
        }
    }

    fun detach(activity: Activity) {
        if (activityRef?.get() !== activity) return
        popupDialog?.dismiss()
        popupDialog = null
        webView?.let { (it.parent as? ViewGroup)?.removeView(it); it.destroy() }
        webView = null
        activityRef = null
        failAll("App closed")
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun openPopup(resultMsg: Message?): Boolean {
        val activity = activityRef?.get() ?: return false
        val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
        val popup = WebView(activity)
        configure(popup)
        popup.settings.setSupportMultipleWindows(false)
        popup.webViewClient = WebViewClient()
        val dialog = Dialog(activity, android.R.style.Theme_Material_Light_NoActionBar_Fullscreen)
        popup.webChromeClient = object : WebChromeClient() {
            override fun onCloseWindow(window: WebView?) {
                dialog.dismiss()
            }
        }
        dialog.setContentView(popup)
        dialog.setOnDismissListener {
            popup.destroy()
            if (popupDialog === dialog) popupDialog = null
        }
        dialog.setOnCancelListener { failAll("Puter sign-in was cancelled") }
        popupDialog = dialog
        dialog.show()
        transport.webView = popup
        resultMsg.sendToTarget()
        return true
    }

    private fun failAll(reason: String) {
        chats.values.toList().forEach { it(ChatEvent.Failed(reason)) }
        speeches.values.toList().forEach { it.onError(reason) }
        speeches.clear()
    }

    private suspend fun awaitReady() {
        if (webView == null) throw PuterException("Puter backup is not available on this screen")
        try {
            withTimeout(READY_TIMEOUT_MS) { ready.await() }
        } catch (e: Exception) {
            throw PuterException("Puter could not load. Check your internet connection.")
        }
    }

    private fun runJs(script: String) {
        main.post { webView?.evaluateJavascript(script, null) }
    }

    /** Emits the full text so far after each chunk. */
    fun streamChat(systemInstruction: String, history: List<GrokClient.Turn>, userText: String): Flow<String> =
        callbackFlow {
            awaitReady()
            val messages = JSONArray()
            messages.put(JSONObject().put("role", "system").put("content", systemInstruction))
            history.forEach { turn ->
                messages.put(
                    JSONObject()
                        .put("role", if (turn.role == "model") "assistant" else "user")
                        .put("content", turn.text)
                )
            }
            messages.put(JSONObject().put("role", "user").put("content", userText))
            val payload = JSONObject().put("messages", messages).toString()
            val id = UUID.randomUUID().toString()
            val text = StringBuilder()
            chats[id] = { event ->
                when (event) {
                    is ChatEvent.Chunk -> {
                        synchronized(text) { text.append(event.text) }
                        trySend(synchronized(text) { text.toString() })
                    }
                    is ChatEvent.Done -> {
                        if (synchronized(text) { text.isEmpty() } && event.text.isNotEmpty()) trySend(event.text)
                        chats.remove(id)
                        close()
                    }
                    is ChatEvent.Failed -> {
                        chats.remove(id)
                        close(PuterException(event.message))
                    }
                }
            }
            runJs("window.abhiChat(${JSONObject.quote(id)}, ${JSONObject.quote(payload)});")
            awaitClose { chats.remove(id) }
        }

    /** Speaks with Puter's ElevenLabs voice. Callbacks may arrive on a background thread. */
    fun speak(text: String, onStart: () -> Unit, onDone: () -> Unit, onError: (String) -> Unit) {
        if (webView == null) {
            onError("Puter not available")
            return
        }
        stopSpeaking()
        val id = UUID.randomUUID().toString()
        speeches[id] = SpeechCallbacks(onStart, onDone, onError)
        val clipped = text.replace(Regex("[*#`_>]"), "").take(MAX_SPEECH_CHARS)
        runJs("window.abhiSpeak(${JSONObject.quote(id)}, ${JSONObject.quote(clipped)});")
    }

    fun stopSpeaking() {
        speeches.clear()
        if (webView != null) runJs("window.abhiStopSpeak && window.abhiStopSpeak();")
    }

    private object JsBridge {
        @JavascriptInterface fun onReady() { ready.complete(Unit) }
        @JavascriptInterface fun onNeedSignIn() { Log.i(TAG, "Puter sign-in requested") }
        @JavascriptInterface fun onChunk(id: String, text: String) { chats[id]?.invoke(ChatEvent.Chunk(text)) }
        @JavascriptInterface fun onDone(id: String, text: String) { chats[id]?.invoke(ChatEvent.Done(text)) }
        @JavascriptInterface fun onError(id: String, message: String) { chats[id]?.invoke(ChatEvent.Failed(message)) }
        @JavascriptInterface fun onSpeechStart(id: String) { speeches[id]?.onStart?.invoke() }
        @JavascriptInterface fun onSpeechDone(id: String) { speeches.remove(id)?.onDone?.invoke() }
        @JavascriptInterface fun onSpeechError(id: String, message: String) { speeches.remove(id)?.onError?.invoke(message) }
    }
}
