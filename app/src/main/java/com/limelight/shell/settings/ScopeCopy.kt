package com.limelight.shell.settings

import com.limelight.ps.PsPrefs
import com.limelight.shell.data.ProfileStore
import com.limelight.shell.platform.Context
import com.limelight.shell.platform.SharedPreferences
import com.limelight.shell.platform.ShellText
import com.limelight.shell.ps.ConsoleSettingsKind
import com.limelight.shell.side.PlatformSide
import com.limelight.shell.xbox.xboxKind
import com.limelight.xbox.XboxPrefs

/**
 * "Use for PlayStation and XBOX too": gives the value of an own row to the other platforms that offer the same one. A PlayStation is both its
 * files (PS5 and PS4). [shown]: the platforms this app has.
 */
internal class ScopeCopy(private val files: Map<PlatformSide, List<File>>, private val shown: List<PlatformSide> = PlatformSide.shown) {
    /** The settings of one kind of device: its [stream] settings, and whether it can hold a value for a key ([offers]). */
    class File(val prefs: SharedPreferences, val stream: StreamSettingsStore, val offers: (key: String, value: Any) -> Boolean)

    /** The other platforms with a row of their own for [key], shown on [side]. */
    fun others(key: String, side: PlatformSide): List<PlatformSide> = SettingScopes.others(key, side).filter { it in shown }

    /** Those of [others] that offer [value]. */
    fun offering(key: String, side: PlatformSide, value: Any): List<PlatformSide> = others(key, side).filter { taking(key, it, value).isNotEmpty() }

    /** Those of [offering] that hold another value now. */
    fun targets(key: String, side: PlatformSide, value: Any): List<PlatformSide> =
        offering(key, side, value).filter { other -> taking(key, other, value).any { (file, there, same) -> held(file, there) != same } }

    /** Writes [value] of the row [key] on [side] to [targets]; the result puts back what they held. */
    fun copy(key: String, side: PlatformSide, value: Any): () -> Unit {
        val undo = targets(key, side, value).flatMap { other -> taking(key, other, value) }.map { (file, there, same) ->
            val before = HashMap(file.prefs.all)
            val spec = file.stream.catalog.all.firstOrNull { it.key == there }
            if (spec != null) file.stream.write(spec, same) else file.prefs.edit().putSetting(there, same).apply()
            val after = file.prefs.all
            val back = (before.keys + after.keys).filter { before[it] != after[it] }.associateWith { before[it] };
            { file.prefs.edit().apply { back.forEach { (at, was) -> putSetting(at, was) } }.apply() }
        }
        return { undo.forEach { it() } }
    }

    fun close() = files.values.flatten().forEach { it.stream.close() }

    /** The files of [side] that take [value] of [key], each with its own key and value of it. */
    private fun taking(key: String, side: PlatformSide, value: Any): List<Triple<File, String, Any>> {
        val there = SettingScopes.keyOn(key, side) ?: return emptyList()
        val same = translate(key, there, value) ?: return emptyList()
        return files[side].orEmpty().filter { it.offers(there, same) }.map { Triple(it, there, same) }
    }

    /** What the row of [file] shows: the stored value, else the default. */
    private fun held(file: File, key: String): Any? =
        file.stream.values.value[key] ?: PsPrefs.DEFAULTS[key] ?: file.stream.catalog.all.firstOrNull { it.key == key }?.default

    companion object {
        /** An XBOX names a size by its lines, a PC and a PlayStation by both sides; null: the other one has no such value. */
        fun translate(from: String, to: String, value: Any): Any? = when {
            (from == XboxPrefs.SIZE) == (to == XboxPrefs.SIZE) -> value
            to == XboxPrefs.SIZE -> SIZES.entries.firstOrNull { it.value == value }?.key
            else -> SIZES[value]
        }

        private val SIZES = mapOf("720" to "1280x720", "1080" to "1920x1080", "1440" to "2560x1440")

        /** Every platform's settings on this device, whose abilities are [caps]. */
        fun of(context: Context, profiles: ProfileStore, res: ShellText, caps: SettingsCapabilities?, shown: List<PlatformSide> = PlatformSide.shown): ScopeCopy {
            val catalog = profiles.catalog
            val pc = StreamSettingsStore(catalog, profiles::settings).apply { capabilities = caps }
            fun console(prefs: SharedPreferences, kind: ConsoleSettingsKind) = File(prefs, StreamSettingsStore(catalog) { prefs }) { key, value ->
                key !in kind.hidden && key !in caps?.hidden.orEmpty() && kind.offers(key, value, prefs)
            }
            return ScopeCopy(mapOf(
                PlatformSide.PC to listOf(File(profiles.settings(), pc) { key, value ->
                    val spec = catalog.all.firstOrNull { it.key == key }
                    spec != null && key !in caps?.hidden.orEmpty() && when (spec.kind) {
                        SettingKind.CHOICE -> (caps?.choices(res, spec, pc.values.value) ?: spec.choices).any { it.value == value }
                        SettingKind.SLIDER -> value is Int && value in spec.min..spec.max
                        else -> true
                    }
                }),
                PlatformSide.PLAYSTATION to listOf(true, false).map { ps5 -> console(PsPrefs.prefs(context, ps5), ConsoleSettingsKind.playStation(ps5)) },
                PlatformSide.XBOX to listOf(console(XboxPrefs.prefs(context), xboxKind())),
            ), shown)
        }
    }
}
