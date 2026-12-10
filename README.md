<img src="app/src/main/res/drawable-nodpi/free_sim_pbx_mark.png" alt="Free SIM PBX" width="96" />

# Free SIM PBX

Free SIM PBX turns a voice-capable SIM in an Android phone into a SIP line. Use the phone as a small PBX on your local network, register SIP clients such as Linphone, or connect an existing PBX such as FreePBX. Calls to the SIM ring the registered clients. An authenticated SIP client can also place an outgoing call through the SIM.

[Logo and palette](docs/brand.md)

```text
Phone network  ↔  SIM in Android phone  ↔  Free SIM PBX  ↔  SIP clients or FreePBX
```

Version **0.4.0** targets **Google Pixel 8**. The gateway requires Android 13 or newer and a SIM with voice service. The APK includes the SIP server and call access service. The service needs the user's approval through Android [Wireless debugging](https://developer.android.com/tools/adb#connect-to-a-device-over-wi-fi) to access the protected cellular audio path. Run the [device acceptance checks](PIXEL8.md#проверка-на-pixel-8) with the target Android build and SIM before using the gateway as a support line.

The Android gateway handles voice calls. Enabling the gateway requests any missing Phone permissions. The app's own notifications are optional and can be enabled in **Settings → Android permissions**. Existing permission grants stay in effect after an update.

## Set up a line

1. On the SIM phone, install Free SIM PBX and open **Set up SIM gateway** from **Overview**. Grant Phone access, switch the gateway on and tap the button that opens Android Developer options. In **Wireless debugging**, pair the app using the displayed code, then start the call access service from Free SIM PBX. If Android requests the default phone role, review the system prompt.
2. Under **Extensions**, enable SIP over UDP and add an extension. Open its card to find the phone address, SIP port, username, and generated password. The default SIP port is `5062`.
3. Register a client on the same local network with those settings. Select UDP and enable G.711 (`PCMA` or `PCMU`). Create a separate account if FreePBX will register as the SIP client.
4. Under **Routes**, choose all registered clients or specific extensions, set the dialing prefixes, and choose what to do with a waiting mobile call. If no inbound destination is registered, the call stays with the Android phone. Use the test call in **Extensions** to check SIP signaling and voice echo before testing both directions on the SIM.
5. Under **Settings**, find the ports and connection mode, audio and phone access options, and diagnostics. When a port is occupied, the gateway reports its protocol and port. Change the port or switch off encrypted pairing if you only use ordinary SIP over UDP.

Keep the UDP interface inside a trusted local network or VPN. Standard SIP clients can use plain RTP. After a reboot, open the setup screen and start the service again. Android can retain the pairing, allowing you to start without entering another code. The [Pixel 8 guide in Russian](PIXEL8.md) covers setup, FreePBX, and end-to-end verification.

## Build from source

Install JDK 17 and Android SDK Platform 37. Configure `JAVA_HOME` and `ANDROID_HOME`, then run the Gradle wrapper from the repository root.

```bash
./gradlew :sip:test :gateway:test :app:assembleDebug
```

The installable debug build is `app/build/outputs/apk/debug/app-debug.apk`. The Android package ID is `md.idomus.sipsimgateway`.

To build a signed release, provide `storeFile`, `storePassword`, `keyAlias`, and `keyPassword` in a local `signing.properties`, or use the equivalent `vsa.signing.*` Gradle properties. Keep the signing file, private key, and passwords outside version control. Then run `./gradlew :app:assembleRelease` and verify the APK with `apksigner verify --verbose --print-certs`. Updating an installed release requires the same key and a higher version code.

## Upstream and license

Free SIM PBX is based on [SimBridge 2.10.0](https://github.com/ttabouch12/simbridge/tree/v2.10.0), which builds on [Voice SIP Agent](https://github.com/sparkcyf/android-voice-sip-agent) and its [self-hosted fork](https://github.com/yyano/voice-sip-agent-selfhost). The [original SimBridge README](https://github.com/ttabouch12/simbridge/blob/v2.10.0/README.md) describes the upstream project.

The source is available under the [GNU GPL v2 or later with an Apache-2.0 linking exception](LICENSE). See [Third-party notices](THIRD_PARTY_NOTICES.md) for attribution and license details.
