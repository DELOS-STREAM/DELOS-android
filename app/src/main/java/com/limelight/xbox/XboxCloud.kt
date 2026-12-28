package com.limelight.xbox

import com.google.gson.JsonObject
import com.limelight.online.HttpsAnswer

/** How one login of the cloud ended: with a [grant], or with the reason it was refused. */
internal class XboxCloudLogin(val offering: XboxOffering, val grant: XboxGrant?, val refusal: XboxException?) {
    /** What the refusal means as far as it is known (2.4). */
    val meaning: String get() = when {
        grant != null -> "Allowed."
        refusal?.code == "OfferingAccessDenied" -> "The account has no access to this offer."
        refusal?.status == 404 -> "The offer is not available in this country."
        else -> refusal?.failure?.sentence.orEmpty()
    }
}

/** A title of a cloud offering with this account's rights (4.3). [id] and [productId] are what the player plays: never logged. */
internal class XboxTitle(
    val offering: XboxOffering, val id: String, val productId: String, val entitled: Boolean, val freeInStore: Boolean,
    val programs: Set<String>, val subscriptions: Set<String>, val userPrograms: Set<String>, val inputs: Set<String>, val maxSessionSeconds: Long?,
) {
    /** The title is in a program that a subscription of this account holds. */
    val inPlan: Boolean get() = programs.any(subscriptions::contains)

    /** The rule of 4.3. */
    val playable: Boolean get() = entitled || inPlan || offering == XboxOffering.CLOUD_FREE

    /** The account's rights, without a name: for the screen and the log. */
    fun rights(): String = "hasEntitlement ${yes(entitled)}, in the plan ${yes(inPlan)}, free in the store ${yes(freeInStore)}, " +
        "programs ${codes(programs)}, subscriptions ${codes(subscriptions)}, own programs ${codes(userPrograms)}, inputs ${codes(inputs)}, " +
        "longest session ${maxSessionSeconds?.let { "${it / 60} min" } ?: "not stated"}"

    companion object {
        fun yes(value: Boolean) = if (value) "yes" else "no"
        fun codes(values: Set<String>) = values.sorted().joinToString("+").ifEmpty { "none" }

        /** Null for an entry without a title id: it cannot be started. */
        fun read(offering: XboxOffering, o: JsonObject): XboxTitle? {
            val details = o.child("details") ?: JsonObject()
            fun set(key: String): Set<String> = (details.get(key) as? com.google.gson.JsonArray)?.mapNotNull { e -> e.takeIf { it.isJsonPrimitive }?.asString?.let(XboxLog::code) }.orEmpty().toSet()
            return XboxTitle(offering, o.text("titleId")?.ifBlank { null } ?: return null, details.text("productId").orEmpty().uppercase(), details.flag("hasEntitlement"),
                details.flag("isFreeInStore"), set("programs"), set("userSubscriptions"), set("userPrograms"), set("supportedInputTypes"), details.long("maxSessionLengthInSeconds"))
        }
    }
}

/** What a list of titles says of the account, in numbers and codes: it may be shown and logged. */
internal class XboxTitleCounts(private val titles: List<XboxTitle>) {
    private fun many(match: (XboxTitle) -> Boolean) = titles.count(match)

    fun lines(): List<String> = buildList {
        add("${titles.size} titles, ${many { it.playable }} playable by the rule of the specification")
        if (titles.isEmpty()) return@buildList
        add("hasEntitlement: ${many { it.entitled }}; in the plan: ${many { it.inPlan }}; free in the store: ${many { it.freeInStore }}")
        add("hasEntitlement and in the plan: ${many { it.entitled && it.inPlan }}; only hasEntitlement: ${many { it.entitled && !it.inPlan }}; only in the plan: ${many { !it.entitled && it.inPlan }}; neither: ${many { !it.entitled && !it.inPlan }}")
        add("Only hasEntitlement, by program: ${byCode(titles.filter { it.entitled && !it.inPlan }) { it.programs }}")
        add("Programs: ${byCode(titles) { it.programs }}")
        add("Subscriptions of the account: ${byCode(titles) { it.subscriptions }}")
        add("Own programs: ${byCode(titles) { it.userPrograms }}")
        add("Inputs: ${byCode(titles) { it.inputs }}")
        add("With a longest session: ${many { it.maxSessionSeconds != null }}")
    }

    private fun byCode(from: List<XboxTitle>, codes: (XboxTitle) -> Set<String>): String =
        from.flatMap(codes).groupingBy { it }.eachCount().entries.sortedWith(compareBy({ -it.value }, { it.key })).joinToString(", ") { "${it.key} ${it.value}" }.ifEmpty { "none" }
}

/**
 * The account's cloud gaming: its two logins, the titles with their rights, their names and the wait (2.4, 4.3). Blocking. Names and ids of titles
 * are shown and never logged; the log gets numbers and codes.
 */
internal class XboxCloud(private val http: XboxHttp, private val tokens: XboxTokens, store: XboxStore, private val clock: XboxClock, private val log: XboxLog,
                         /** Milliseconds until a server of this name answers a connection; null when it does not. */
                         private val reach: (host: String) -> Int?) {
    private val apis = CLOUD.associateWith { XboxApi(http, tokens, XboxIdentity.WINDOWS, log, it) }
    private val left = XboxLeftSessions(store, log) { apis[it] ?: XboxApi(http, tokens, XboxIdentity.WINDOWS, log, it) }

    /** Tries both logins; a refusal of one never fails the other. No network and a sign-in that is over are failures of all. */
    fun logins(): List<XboxCloudLogin> = CLOUD.map { offering ->
        try {
            val grant = tokens.streaming(offering, anyway = true)
            log.line("${offering.loginStep}: ${grant.regions.size} regions, choice ${XboxTitle.yes(grant.mayChooseRegion)}, good for ${(grant.expiresAt - clock.now()) / 60_000} min")
            XboxCloudLogin(offering, grant, null)
        } catch (e: XboxException) {
            if (e.failure in FOR_ALL) throw e
            log.line("${offering.loginStep}: refused, ${e.message}")
            XboxCloudLogin(offering, null, e)
        }
    }

    fun endLeft() = left.endAll()

    /** The titles of [offering] with this account's rights. */
    fun titles(offering: XboxOffering): List<XboxTitle> = list(offering, "titles", "v2/titles")

    /** What was played last, the newest first as the service sends it. */
    fun recent(offering: XboxOffering): List<XboxTitle> = list(offering, "recent titles", "v2/titles/mru?mr=25")

    private fun list(offering: XboxOffering, step: String, path: String): List<XboxTitle> {
        val api = apis.getValue(offering)
        val o = api.send(step, "GET", "${api.defaultBase()}/$path", limitMs = LIST_LIMIT_MS).objectOrFail(step, log)
        val entries = o.children("results")
        val found = entries.mapNotNull { XboxTitle.read(offering, it) }
        log.line("$step (${offering.id}): ${o.long("totalItems") ?: "no"} stated, ${entries.size} sent, more to come ${XboxTitle.yes(o.text("continuationToken") != null)}")
        XboxTitleCounts(found).lines().forEach { log.line("$step (${offering.id}): $it") }
        return found
    }

    /**
     * The names of [titles] by product id, from the public catalogue, which needs no account. One that has no name there is left out, and so is a part
     * the catalogue did not answer in two tries; only when it answers none of them this fails.
     */
    fun names(titles: List<XboxTitle>, market: String, locale: String, progress: (Int, Int) -> Unit = { _, _ -> }): Map<String, String> {
        val ids = titles.map { it.productId }.filter { it.isNotEmpty() }.distinct()
        val names = HashMap<String, String>()
        var answered = false
        var failure: XboxException? = null
        ids.chunked(NAMES_AT_ONCE).forEachIndexed { i, some ->
            progress(i * NAMES_AT_ONCE, ids.size)
            val o = try {
                products(some, market, locale)
            } catch (e: XboxException) {
                if (e.failure == XboxFailure.CANCELLED) throw e
                failure = e
                return@forEachIndexed
            }
            answered = true
            // A map by product id, or a list (4.3)
            val products = o.child("Products")?.entrySet()?.mapNotNull { (id, value) -> (value as? JsonObject)?.let { id to it } }
                ?: o.children("Products").mapNotNull { p -> p.text("StoreId")?.let { it to p } }
            for ((id, product) in products) product.text("ProductTitle")?.let { names[id.uppercase()] = it }
        }
        log.line("$NAMES: ${names.size} of ${ids.size} found")
        failure?.let { if (!answered) throw it }
        return names
    }

    /** The catalogue's answer for [ids]; asked once more when it did not come or the catalogue was overloaded, as it often is the first time. */
    private fun products(ids: List<String>, market: String, locale: String): JsonObject {
        fun ask() = http.call(XboxRequest(NAMES, "POST", XboxConstants.catalogUrl(market, locale), XboxConstants.CATALOG_HEADERS, json("Products" to ids).toString(), limitMs = NAMES_LIMIT_MS), log)
            .objectOrFail(NAMES, log)
        return try { ask() } catch (e: XboxException) {
            if (e.failure != XboxFailure.NO_NETWORK && e.failure != XboxFailure.SERVICE_DOWN) throw e
            ask()
        }
    }

    /** The regions of [grant] with their round trip in milliseconds, the nearest first; null where the test server did not answer. */
    fun latencies(grant: XboxGrant): List<Pair<XboxRegion, Int?>> = grant.regions.map { it to it.testHost?.let(reach) }
        .sortedBy { it.second ?: Int.MAX_VALUE }
        .onEach { (region, ms) -> log.line("region ${XboxLog.code(region.name) ?: "?"}${if (region.default) " (default)" else ""}: ${ms?.let { "$it ms" } ?: if (region.testHost == null) "no test server" else "no answer"}") }

    /** The whole wait the service expects for [title] now, in seconds. */
    fun wait(title: XboxTitle): Long? = wait(apis.getValue(title.offering).also { it.defaultBase() }, title.id, log)

    /** The cloud sessions of this account that DELOS did not end, on whichever device they play. */
    fun active(offering: XboxOffering): List<String> = left.active(offering)

    /** Ends [sessions], which the player agreed to; false when one could not be ended. */
    fun end(offering: XboxOffering, sessions: List<String>): Boolean = sessions.map { left.end(XboxLeftSessions.Left(offering, it)) }.all { it }

    companion object {
        val CLOUD = listOf(XboxOffering.CLOUD, XboxOffering.CLOUD_FREE)
        private const val NAMES = "title names"
        /** The catalogue takes 100 at most. */
        const val NAMES_AT_ONCE = 50
        private const val NAMES_LIMIT_MS = 25_000L
        /** The whole catalogue is an answer of some megabytes. */
        private const val LIST_LIMIT_MS = 40_000L
        private val FOR_ALL = setOf(XboxFailure.NO_NETWORK, XboxFailure.SIGNED_OUT, XboxFailure.CANCELLED)

        /** What the last cloud stream of this run of the app found out, for the test screen. Numbers and codes only. */
        @Volatile var lastRun: List<String> = emptyList()

        fun wait(api: XboxApi, titleId: String, log: XboxLog): Long? {
            val step = "waiting time"
            val id = java.net.URLEncoder.encode(titleId, "UTF-8").replace("+", "%20")
            val answer: HttpsAnswer = api.send(step, "GET", "${api.base ?: api.defaultBase()}/v1/waittime/$id")
            val o = if (answer.ok) parseObject(answer.body) else null
            log.line("$step: HTTP ${answer.code} ${o?.let { XboxLog.fields(it, codes = false) } ?: errorCode(answer.body).orEmpty()}")
            return o?.long("estimatedTotalWaitTimeInSeconds")
        }

        /** The time of a connection to port 443 of a server, the best of three, without sending anything. */
        fun reach(host: String): Int? {
            val address = runCatching { java.net.InetAddress.getByName(host) }.getOrNull() ?: return null
            return (1..3).mapNotNull {
                if (Thread.currentThread().isInterrupted) throw XboxException(XboxFailure.CANCELLED, "region")
                runCatching {
                    java.net.Socket().use { socket ->
                        val from = System.nanoTime()
                        socket.connect(java.net.InetSocketAddress(address, 443), 2_000)
                        ((System.nanoTime() - from) / 1_000_000).toInt()
                    }
                }.getOrNull()
            }.minOrNull()
        }
    }
}
