package com.mailmirza.newsfeeds.server

import android.content.Context
import com.mailmirza.newsfeeds.ui.NewsViewModel
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URL
import java.security.SecureRandom

/**
 * A small web server on the TV for the "Add a feed from your phone" page.
 * It runs only while that screen is open, answers only on the home network,
 * and every request must carry the one-time key from the QR code.
 */
class PhoneServer private constructor(
    port: Int,
    private val context: Context,
    private val vm: NewsViewModel,
    val key: String,
) : NanoHTTPD(port) {

    private val page: String by lazy {
        context.assets.open("phone.html").bufferedReader().use { it.readText() }
    }

    override fun serve(session: IHTTPSession): Response = try {
        route(session)
    } catch (e: Exception) {
        json(Response.Status.INTERNAL_ERROR, JSONObject().put("ok", false).put("error", e.message ?: "Error"))
    }

    private fun route(session: IHTTPSession): Response {
        val uri = session.uri
        if (uri == "/" || uri == "/index.html") {
            if (session.parameters["k"]?.firstOrNull() != key) {
                return newFixedLengthResponse(
                    Response.Status.FORBIDDEN, "text/plain; charset=utf-8",
                    "This link has expired. On the TV open Sources → Add a feed from your phone, and scan the new code.",
                )
            }
            onMain { vm.phoneSays("● Phone connected") }
            return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", page)
        }
        if (!uri.startsWith("/api/")) return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "Not found")
        if (session.headers["x-key"] != key) {
            return json(Response.Status.FORBIDDEN, JSONObject().put("ok", false).put("error", "Expired link"))
        }

        val body: JSONObject = if (session.method == Method.POST) {
            val files = HashMap<String, String>()
            session.parseBody(files)
            runCatching { JSONObject(files["postData"].orEmpty()) }.getOrDefault(JSONObject())
        } else JSONObject()

        return when (uri) {
            "/api/state" -> json(Response.Status.OK, stateJson())

            "/api/check" -> {
                val input = body.optString("url").trim()
                if (input.isEmpty()) return fail("Paste a feed link or a website")
                val host = runCatching { URL(if (input.startsWith("http")) input else "https://$input").host }.getOrNull() ?: input
                onMain { vm.phoneSays("Checking ${host.removePrefix("www.")}…") }
                val found = runCatching { vm.repository.findFeed(input) }
                found.fold(
                    onSuccess = { c ->
                        onMain { vm.phoneSays("Found “${c.title}”, ${c.count} stories. Waiting for you to tap Add.") }
                        json(
                            Response.Status.OK,
                            JSONObject()
                                .put("ok", true)
                                .put("url", c.url)
                                .put("title", c.title)
                                .put("count", c.count)
                                .put("withPhotos", c.withPhotos)
                                .put("headlines", JSONArray(c.headlines)),
                        )
                    },
                    onFailure = { e ->
                        onMain { vm.phoneSays("No feed found at ${host.removePrefix("www.")}") }
                        fail(e.message ?: "No news feed found at that address")
                    },
                )
            }

            "/api/add" -> {
                val url = body.optString("url").trim()
                val name = body.optString("name").trim()
                // No region chosen: use the first one rather than refusing.
                val regionKey = body.optString("newRegion").trim()
                    .ifEmpty { body.optString("region").trim() }
                    .ifEmpty { vm.state.value.regions.firstOrNull()?.id ?: "world" }
                if (url.isEmpty()) return fail("Missing feed address")
                val msg = onMain {
                    val region = vm.ensureRegion(regionKey)
                    val entry = vm.addFeed(name.ifEmpty { url }, url, region.id)
                    val m = "${entry.name} added to ${region.label} from your phone"
                    vm.showToast(m)
                    vm.phoneSays("✓ $m")
                    m
                }
                json(Response.Status.OK, JSONObject().put("ok", true).put("message", msg).put("state", stateJson()))
            }

            "/api/update" -> {
                val id = body.optString("id")
                onMain {
                    vm.updateFeed(
                        id = id,
                        name = body.optString("name").takeIf { body.has("name") },
                        regionId = body.optString("region").takeIf { body.has("region") }?.let { vm.ensureRegion(it).id },
                        enabled = if (body.has("enabled")) body.optBoolean("enabled") else null,
                    )
                }
                json(Response.Status.OK, JSONObject().put("ok", true).put("state", stateJson()))
            }

            "/api/remove" -> {
                val id = body.optString("id")
                onMain { vm.removeFeed(id) }
                json(Response.Status.OK, JSONObject().put("ok", true).put("state", stateJson()))
            }

            else -> newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "Not found")
        }
    }

    private fun stateJson(): JSONObject {
        val s = vm.state.value
        val regions = JSONArray()
        s.regions.forEach { regions.put(JSONObject().put("id", it.id).put("label", it.label)) }
        val feeds = JSONArray()
        s.feeds.forEach {
            feeds.put(
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.name)
                    .put("url", it.url)
                    .put("region", it.regionId)
                    .put("enabled", it.enabled)
                    .put("builtIn", it.builtIn)
            )
        }
        return JSONObject().put("ok", true).put("regions", regions).put("feeds", feeds)
    }

    private fun fail(message: String) =
        json(Response.Status.OK, JSONObject().put("ok", false).put("error", message))

    private fun json(status: Response.Status, o: JSONObject): Response =
        newFixedLengthResponse(status, "application/json; charset=utf-8", o.toString()).apply {
            addHeader("Cache-Control", "no-store")
        }

    private fun <T> onMain(block: () -> T): T = runBlocking(Dispatchers.Main) { block() }

    companion object {
        private val PORTS = listOf(8080, 8081, 8090, 8888)

        /** Starts a server on the first free port, or returns null. */
        fun start(context: Context, vm: NewsViewModel): PhoneServer? {
            val key = newKey()
            for (port in PORTS) {
                val s = PhoneServer(port, context.applicationContext, vm, key)
                try {
                    s.start(NanoHTTPD.SOCKET_READ_TIMEOUT, true)
                    return s
                } catch (_: Exception) {
                    runCatching { s.stop() }
                }
            }
            return null
        }

        private fun newKey(): String {
            val chars = "abcdefghjkmnpqrstuvwxyz23456789"
            val r = SecureRandom()
            return (1..6).map { chars[r.nextInt(chars.length)] }.joinToString("")
        }

        /** The TV's address on the home network (Wi-Fi or Ethernet). */
        fun localIp(): String? = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && !it.isVirtual }
                .sortedBy { if (it.name.startsWith("wlan") || it.name.startsWith("eth")) 0 else 1 }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .firstOrNull { it.isSiteLocalAddress }
                ?.hostAddress
        }.getOrNull()
    }
}
