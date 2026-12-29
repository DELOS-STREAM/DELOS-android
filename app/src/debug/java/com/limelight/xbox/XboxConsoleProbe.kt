package com.limelight.xbox

import com.google.gson.JsonObject

/**
 * What decides whether DELOS can offer "Play from the console" (decisions 55 to 57), asked of the account's own console over Xbox's web API: what is
 * installed, a game's start, and how a command went. Debug builds only; every call is one press on the test screen, and none is repeated by itself
 * but for a token that had to be renewed. The calls are those of the MIT-licensed xbox-webapi-python (`smartglass`, read 2026-12-29). Blocking.
 */
internal class XboxConsoleProbe(private val http: XboxHttp, private val tokens: XboxTokens, private val log: XboxLog, private val uuid: () -> String) {
    /**
     * Something on the console. [product]: its id in the Store. [name] and [product] are shown, never logged. [flag]: isGame as the service sent it,
     * [ABSENT] without one; [type]: its contentType; [has]: which other ids it carries.
     */
    class Installed(val product: String?, val name: String, val flag: String, val type: String, val bytes: Long, val has: List<String>) {
        val facts get() = "$type, isGame $flag, ${bytes / 100_000_000 / 10.0} GB, ${has.ifEmpty { listOf("no id") }.joinToString(" + ")}"
    }

    /**
     * Everything installed on the console [id], or the refusal as [XboxException]; null: the same question without a console, which the list allows.
     * [catalogue]: the ids of the library's games. The log gets counts and the names of the fields.
     */
    fun installed(id: String?, catalogue: Set<String>): List<Installed> {
        id?.let { log.hide(it) }
        val o = ask(LIST) { XboxRequest(LIST, "GET", "$HOST/lists/installedApps" + id?.let { "?deviceId=${java.net.URLEncoder.encode(it, "UTF-8")}" }.orEmpty(), HEADERS + it) }
        val entries = o.children("result")
        val found = entries.map { e ->
            val flag = e.get("isGame")
            Installed(e.text("oneStoreProductId")?.uppercase()?.ifEmpty { null }, e.text("name").orEmpty(),
                if (flag == null) ABSENT else if (flag.isJsonNull) "null" else XboxLog.code(flag.toString().trim('"')) ?: "unreadable",
                XboxLog.code(e.text("contentType")) ?: ABSENT, e.long("sizeInBytes") ?: 0,
                listOf("oneStoreProductId", "titleId", "aumid").filter { name -> !e.text(name).isNullOrEmpty() })
        }
        val asked = if (id == null) "without a console" else "of the console"
        counts(found, catalogue).forEach { log.line("$LIST $asked: $it") }
        log.line("$LIST $asked: fields ${entries.flatMapTo(sortedSetOf()) { it.keySet() }.mapNotNull(XboxLog::code).joinToString(" ").ifEmpty { "none" }}")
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

        const val ABSENT = "absent"

        /** What tells games from the rest, in numbers alone; [catalogue]: the ids of the library's games, empty when it was never opened. */
        fun counts(found: List<Installed>, catalogue: Set<String>): List<String> {
            fun by(what: (Installed) -> String) = found.groupingBy(what).eachCount().toSortedMap().entries.joinToString(", ") { "${it.value} ${it.key}" }.ifEmpty { "none" }
            return listOf("${found.size} entries", "contentType: ${by { it.type }}", "isGame: ${by { it.flag }}",
                "${found.count { it.product != null }} with a product id, ${found.count { it.bytes > 1_000_000_000 }} over 1 GB",
                if (catalogue.isEmpty()) "library not loaded: open it once in DELOS, then look again" else "${found.count { it.product in catalogue }} in our library of ${catalogue.size} by product id")
        }
    }
}
