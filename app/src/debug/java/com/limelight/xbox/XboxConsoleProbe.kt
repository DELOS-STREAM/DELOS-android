package com.limelight.xbox

import com.google.gson.JsonObject

/**
 * What decides whether DELOS can offer "Play from the console" (decisions 55 to 57), asked of the account's own console over Xbox's web API: what is
 * installed, a game's start, and how a command went. Debug builds only; every call is one press on the test screen, and none is repeated by itself
 * but for a token that had to be renewed. The calls are those of the MIT-licensed xbox-webapi-python (`smartglass`, read 2026-12-29). Blocking.
 */
internal class XboxConsoleProbe(private val http: XboxHttp, private val tokens: XboxTokens, private val log: XboxLog, private val uuid: () -> String) {
    /** Something on the console. [product]: its id in the Store. [name] and [product] are shown, never logged. */
    class Installed(val product: String?, val name: String, val game: Boolean, val bytes: Long)

    /** Everything installed on the console [id], or the refusal as [XboxException]. */
    fun installed(id: String): List<Installed> {
        log.hide(id)
        val o = ask(LIST) { XboxRequest(LIST, "GET", "$HOST/lists/installedApps?deviceId=${java.net.URLEncoder.encode(id, "UTF-8")}", HEADERS + it) }
        val found = o.children("result").map { Installed(it.text("oneStoreProductId")?.uppercase()?.ifEmpty { null }, it.text("name").orEmpty(), it.flag("isGame"), it.long("sizeInBytes") ?: 0) }
        log.line("$LIST: ${found.size} entries, ${found.count { it.game }} games, ${found.count { it.game && it.product != null }} with a product id")
        return found
    }

    /** Asks the console [id] to open the game [product], installed or not; the operation's id for [status], null when the answer names none. */
    fun open(id: String, product: String): String? {
        log.hide(id, product)
        val body = json("destination" to "Xbox", "type" to "Shell", "command" to "ActivateApplicationWithOneStoreProductId", "sessionId" to uuid(), "sourceId" to "com.microsoft.smartglass",
            "parameters" to listOf(json("oneStoreProductId" to product)), "linkedXboxId" to id)
        val o = ask(OPEN) { XboxRequest.json(OPEN, XboxConstants.COMMANDS_URL, HEADERS + it, body) }
        return o.text("opId")
    }

    /** How the operation [operation] on the console [id] went so far, in the service's own words. */
    fun status(id: String, operation: String): List<String> {
        log.hide(id, operation)
        val o = ask(STATUS) { XboxRequest(STATUS, "GET", "$HOST/opStatus", mapOf("x-xbl-contract-version" to "3", "x-xbl-opId" to operation, "x-xbl-deviceId" to id) + it) }
        return o.children("opStatusList").map { node ->
            listOf("operationStatus", "succeeded", "consoleStatusCode", "xccsErrorCode", "hResult").mapNotNull { name ->
                node.get(name)?.takeIf { it.isJsonPrimitive }?.asString?.let(XboxLog::code)?.let { "$name $it" }
            }.joinToString(", ")
        }.onEach { log.line("$STATUS: $it") }
    }

    /** Sends the request of [step] and returns its answer; the log gets its codes and numbers, never what it says of the console or a game. */
    private fun ask(step: String, request: (Map<String, String>) -> XboxRequest): JsonObject {
        fun send(anyway: Boolean) = http.call(request(mapOf("Authorization" to tokens.web(anyway).authorization, "Accept" to XboxRequest.JSON)), log)
        var answer = send(anyway = false)
        if (answer.code == 401) {
            log.line("$step: HTTP 401, renewing the token once")
            answer = send(anyway = true)
        }
        val o = answer.objectOrFail(step, log)
        val status = o.child("status")?.text("errorCode")
        log.line("$step: status ${XboxLog.code(status) ?: "none"}, answer ${XboxLog.fields(o, codes = false)}")
        if (status != null && !status.equals("OK", ignoreCase = true)) throw XboxException(XboxFailure.REFUSED, step, answer.code, XboxLog.code(status))
        return o
    }

    companion object {
        const val LIST = "installed list"
        const val OPEN = "open on console"
        const val STATUS = "operation"
        private const val HOST = "https://xccs.xboxlive.com"
        private val HEADERS = XboxConstants.COMMAND_HEADERS

        /** The sentence and the lines of step 1; [catalogue]: the ids of the library's games, empty when it was never opened. */
        fun summary(found: List<Installed>, catalogue: Set<String>): List<String> {
            val games = found.filter { it.game }
            val matches = games.count { it.product in catalogue }
            return listOf("${games.size} games, ${found.size - games.size} other apps", "${games.sumOf { it.bytes } / 1_000_000_000} GB of games",
                if (catalogue.isEmpty()) "The library is not loaded: open it once in DELOS, then look again." else "$matches of ${games.size} games have the id of a game in our library of ${catalogue.size}.")
        }
    }
}
