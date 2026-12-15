package com.limelight.shell.platform

/*
 * The input events and devices the shell reads (which kind of input was used, which controller and remote): Android's own types.
 * DELOS for Linux has classes with the same names, members and constant values (shell-desktop platform/UiInput.kt).
 */
typealias MotionEvent = android.view.MotionEvent
typealias InputDevice = android.view.InputDevice

/** Android 10 first exposed whether a physical input device is external. */
internal fun controllerBuiltIn(device: InputDevice): Boolean? =
    if (android.os.Build.VERSION.SDK_INT >= 29) !device.isExternal else null

private val aynDevice = android.os.Build.MANUFACTURER.equals("AYN", ignoreCase = true) || // l10n-ignore: hardware maker
    android.os.Build.BRAND.equals("AYN", ignoreCase = true) // l10n-ignore: hardware maker

internal fun aynHandheld(): Boolean = aynDevice
