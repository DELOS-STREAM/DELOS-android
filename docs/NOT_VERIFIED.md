# Not verified on real hardware

## Purpose

What Delos does that has not been tested on a real device, and the devices and hosts it is tested with. The changelog and the
release pages link here instead of repeating it. Updated with every release ([VERSIONING.md](VERSIONING.md), release checklist line 3).

## Test setup

| Part | Tested with |
|---|---|
| Handheld | AYN Odin 2 Portal Max, Android 13 |
| TV | TCL Smart TV Pro, MediaTek with Mali-G52 GPU, Android 14, 4K panel |
| PC host | Vibepollo on Windows |
| Console | One PS5, one XBOX Series X |
| XBOX cloud gaming | One account with the Starter plan of Game Pass |

There is no recorded test with Apollo, Sunshine or a Linux host.

## Not verified

| Feature | Why not | Tested instead |
|---|---|---|
| Variable refresh rate | No VRR display available | Not tested |
| Layouts of dual-screen handhelds | The AYN Thor was used only for the brightness of an HDR stream so far | Emulators and the shape simulator |
| The View button of a controller on NVIDIA Shield TV | No device | Unit tests with the key codes of a reporter's log |
| The HDR setting on devices that report HEVC Main 10 without HDR10 | No such device | Unit tests |
| 1.7.4 as a whole on TVs, and streams on Wi-Fi 7 without the low-latency Wi-Fi mode | The changes were run on handhelds; no Wi-Fi 7 network here | The same changes in the development build on the AYN Odin 2, a stream on the AYN Thor; unit tests |
| Leaving out video modes the decoder cannot run, and stepping down in a refused start | Not yet run on the TV whose decoder refuses 4K at 120 fps | Unit tests with that TV's reported limits (`DecoderLimitsTest`, `DecoderLimitsStoreTest`) |
| DELOS Geranos and a gamepad that comes or goes during a stream: the time a USB takeover or a Bluetooth drop takes, player 1 in a game, the gyroscope of a gamepad that takes over | No device test yet | Unit tests of the rule, the count of gamepads and the packets to the PC |
| DELOS Geranos (touch controls, beta): the feel in games with their own camera acceleration or a large dead zone, and taking over the settings of the old on-screen gamepad on a player's device | Too few games and devices so far | Unit tests of the touch rules, of the layouts on six screen shapes and of the takeover (`GeranosTouchTest`, `GeranosMigrationTest`) |
| Quit game or Disconnect with the screen turned off right after | Not yet run on a device | Unit tests (`StreamLeavingTest`) |
| Starting another game while a stream runs in Picture-in-Picture or on a TV | Not yet run on a device | Unit tests (`StreamSwitchTest`) |
| Phase lock frame pacing | Its effect is not measured yet | Not tested |
| The cellular part of the network warning | No device with a SIM | Not tested |
| Android TV and Google TV devices other than the TCL TV | No device; low-power TV boxes (Amlogic class) not tested | The TCL TV above |
| Android TV remotes other than TCL's | No device | TCL remote; RayNeo Pocket TV Pro reported by a contributor |
| PlayStation streams from a PS4, keeping a home stream going when Wi-Fi drops, and the data a metered network uses | No PS4; no Wi-Fi drop or metered network test | PS5 on the local network and over the internet; unit tests with stand-ins for PSN and the network |
| PlayStation streams after the network fails for a few seconds: the picture that recovers, and a controller that stops vibrating | Not tried on a console | Unit tests with a stand-in for the console |
| Sound of a PlayStation or XBOX stream after the console starts its sound anew | No console was seen doing it | Unit test of the sound buffer |
| The microphone of a PlayStation stream: whether others hear it, and what the console does when it is muted and unmuted | Not tried with a second person in a party; the console gets the state as chiaki-ng sends it | Unit tests of the messages to the console |
| XBOX streams from a console other than the Series X, and cloud gaming with the other Game Pass plans (1440p with Ultimate) | One console, one account | The Series X and the cloud on the AYN Odin 2 |
| XBOX streams on 32-bit devices (many TVs) | No stream has run on one yet | The transport's own tests, built for 32-bit, on the AYN Odin 2 |
| The microphone in an XBOX stream | Not yet tried in a real session, from a console or from the cloud | The transport against a stand-in for the console on the same computer; unit tests with a stand-in for the service |
| The console microphone once Android no longer asks for its permission, or took it back | Not yet run on a device | Unit tests (`PsMicrophoneRowTest`) |
| PlayStation sign-in on a device without a WebView | No such device | Unit test (`PsSignInPageTest`) |
| The vibration of a wired Nintendo Switch Pro Controller that DELOS drives over USB | No such controller | Unit tests against the published table of its strengths (`SwitchProControllerTest`) |
| TalkBack, Switch Access and Voice Access in the interface, also switched on by a shortcut while DELOS is open beside a launcher's own accessibility service | Not run with them on a device since Compose's events are held back for services that only watch windows | Unit tests with stand-ins for the services (`QuietAccessibilityTest`); the sources of Compose 1.12 and Android |
| Joy-Con rumble and interface haptics | No Joy-Cons | Not tested |
| Low-latency audio (AAudio) actually lowering the delay | No device here grants a low-latency audio path; the TCL TV refuses it | On the TCL TV: the fallback to normal playback works |
| Android 10, 11 and 12 | No device on these versions | Start, intro, profile and tutorial on an Android 10 emulator (1.6.2) |
| Refusing Android's USB question for a wired DualSense, which Android then drives in the stream | Not yet run on a device | Unit tests (`UsbDriverServiceTest`, `PadSequencesTest`) |
| Two wired DualSense controllers at once | One controller | Not tested |
| Select + Start and the tutorial on a TV with a gamepad | No gamepad paired to the TV | Unit tests |
| The Android TV launcher banner | The TCL TV runs Google TV, which shows round app icons | Not tested |
| The TV home screen row of recently played games and its wide cards | Not yet run on a TV | Unit tests against a simulated TV provider and of the cards |
| The Ethernet icon in the status bar | The test devices are on Wi-Fi | Unit tests |
| DELOS Pearl and DELOS Tide on Android graphics chips other than Snapdragon's Adreno (MediaTek's Mali, Exynos, Google Tensor) | No such handheld or phone; the TCL TV (MediaTek, Mali) hides both | The same passes on the Android emulator, on the Mac's OpenGL against DELOS for Apple's Metal, and on the Steam Deck (DELOS for Linux, AMD) |
| Camera cutout: the stream picture beside a camera hole or notch | No test device has a cutout | The setting and the stream size on an emulator with a punch-hole overlay; unit tests |
| Razer Kishi V3 Pro (the non-XL model) and a Kishi's own sleep and wake | No such pad; the 15-minute sleep not waited out | The XL; unit tests of the frames and the echo watchdog |
| The welcome screen's prompt for the input the device has (TV remote, keyboard, touch only) | Added on release day, not yet seen on a device | Unit tests (`WelcomePromptTest`) |
| Controller Select on an Nvidia Shield TV | No Shield TV | Tested by the contributor on a Shield TV Pro with a PS4 controller and a GameSir G8+ |
| DELOS Tide's planned display times in HDR without Phase lock: even frames in a PS5 stream, especially at 30 fps | Not yet run in a PS5 stream | Unit tests (`TideDecisionsTest`, `TideAnchorPacerTest`) |
| Select where the PC runs a PlayStation controller, after another pad or the touch controls took the player over, and with the controller type fixed on the PC | Not yet run against a real PC | Unit tests (`SelectIsTouchpadTest`); when a host asks for motion was read in the source of Sunshine, Apollo, Vibepollo and Wolf |
| The gyroscope of a Bluetooth pad that drops and comes back beside a handheld's own controls | Not yet run on a device | Unit tests (`PadSequencesTest`) |
| The notice that the PC does not allow an input of this device | Not yet run against an Apollo or Vibepollo that withholds a permission | Unit tests with a local stand-in for the host (`InputPermissionTest`); the notice itself on an emulator |
