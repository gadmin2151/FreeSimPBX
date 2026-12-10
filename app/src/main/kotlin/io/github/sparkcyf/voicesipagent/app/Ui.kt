package io.github.sparkcyf.voicesipagent.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** UI language. Pure presentation; stored as "ru"/"en" in settings. */
enum class UiLang { RU, EN, ZH;
    companion object { fun of(s: String?) = if (s == "en") EN else RU }
}

/**
 * Current UI language. A plain top-level value (not a CompositionLocal) so that [t] can be called
 * from ordinary lambdas too (e.g. a Choice's option-name lambda or a Toggle's detail lambda), not
 * only from @Composable scope. [Screen] keeps it in sync with the saved setting on every
 * recomposition, and a language change re-emits settings → recomposes → updates this before the
 * subtree reads it.
 */
@Volatile
var currentUiLang: UiLang = UiLang.RU

/** Pick the string for the current UI language. Safe to call anywhere. */
fun t(ru: String, en: String, zh: String): String = when (currentUiLang) {
    UiLang.RU -> ru
    UiLang.EN -> en
    UiLang.ZH -> zh
}

/**
 * A small "ⓘ" affordance next to a label. Tapping it opens a dialog that explains, in the current
 * language, what the setting is, why it matters and (where relevant) where to get what it needs.
 * [key] selects the text from [helpText]; unknown keys render nothing.
 */
@Composable
fun InfoButton(key: String) {
    val lang = currentUiLang
    val entry = helpText(key, lang) ?: return
    var open by remember { mutableStateOf(false) }
    Text(
        "  ⓘ",
        color = MaterialTheme.colorScheme.primary,
        fontSize = 16.sp,
        modifier = Modifier.clickable { open = true }.padding(2.dp),
    )
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton(onClick = { open = false }) { Text(t("Понятно", "Got it", "知道了")) } },
            title = { Text(entry.first, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(entry.second, fontSize = 14.sp, lineHeight = 20.sp)
                }
            },
        )
    }
}

/** A label line that carries an inline info button. */
@Composable
fun LabelWithInfo(label: String, infoKey: String?, style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = style)
        if (infoKey != null) InfoButton(infoKey)
    }
}

/**
 * Help / info text per key, returned as (title, body) already localized.
 * Keep bodies self-contained and practical: what it is, why, and where to get anything it needs.
 */
fun helpText(key: String, lang: UiLang): Pair<String, String>? {
    fun p(titleRu: String, titleEn: String, bodyRu: String, bodyEn: String, titleZh: String, bodyZh: String) =
        when (lang) {
            UiLang.RU -> titleRu to bodyRu
            UiLang.EN -> titleEn to bodyEn
            UiLang.ZH -> titleZh to bodyZh
        }
    return when (key) {
        "takeover" -> p(
            "Перехват звонков", "Take over calls",
            "Главный выключатель. Включён — входящие сотовые звонки на SIM этого телефона перехватываются и переводятся в SIP-клиент по сети. Выключен — звонки звонят как обычно на этом телефоне.",
            "Master switch. On: incoming cellular calls on this phone's SIM are intercepted and bridged to your SIP client over the network. Off: calls ring normally on this phone.",
            "接管来电",
            "总开关。开启时，本机 SIM 卡的蜂窝来电会通过网络转接到软电话。关闭时，本机按平常方式响铃。",
        )
        "server_mode" -> p(
            "Режим «устройство в себе»", "Device-in-itself mode",
            "Включён (рекомендуется): этот телефон сам работает SIP-сервером. Твой софтфон (например baresip) регистрируется прямо на него — внешний сервер/АТС не нужны.\n\nВыключен: шлюз сам подключается к внешней SIP-АТС — тогда заполни поля PBX host / user / password ниже.",
            "On (recommended): this phone is its own SIP server. Your softphone (e.g. baresip) registers straight to it — no external server/PBX needed.\n\nOff: the gateway registers to an external SIP PBX — then fill in PBX host / user / password below.",
            "内置 SIP 服务器模式",
            "开启（推荐）时，本机充当 SIP 服务器，软电话（如 baresip）直接注册到本机，无需外部服务器或 PBX。\n\n关闭时，网关会注册到外部 SIP PBX。请填写下方的 PBX 主机地址、用户名和密码。",
        )
        "local_port" -> p(
            "Порт регистратора", "Local SIP port",
            "UDP-порт, на котором этот телефон ждёт регистрацию софтфона. Именно его указываешь в софтфоне как адрес: «<IP телефона>:<порт>», транспорт UDP. По умолчанию 5062.",
            "The UDP port this phone listens on for the softphone's registration. Enter it in the softphone as «<phone IP>:<port>», transport UDP. Default 5062.",
            "本地 SIP 端口",
            "本机通过此 UDP 端口接收软电话注册请求。在软电话中输入「<手机 IP>:<端口>」，传输协议选 UDP。默认端口为 5062。",
        )
        "lease" -> p(
            "Аренда регистрации", "Registration lease",
            "Сколько секунд держать регистрацию софтфона. Софтфон обновляет её примерно раз в половину этого времени. Больше значение — реже обновления, устойчивее к «засыпанию» софтфона в фоне. Адрес удерживается ещё примерно вдвое дольше, прежде чем шлюз решит, что телефон пропал. По умолчанию 600 с.\n\nЕсли регистрация у тебя «протухает» — увеличь это значение (например, 1200) и убери ограничения батареи у софтфона.",
            "How many seconds to keep the softphone's registration. The softphone refreshes it about every half of this. Larger = fewer refreshes, more tolerant of the softphone sleeping in the background. The contact is held for about twice this before the gateway gives up. Default 600 s.\n\nIf your registration keeps expiring, raise this (e.g. 1200) and lift battery limits on the softphone.",
            "注册有效期",
            "软电话注册的有效期，单位为秒。软电话通常每隔半个有效期重新注册。数值越大，注册刷新越少，也更能容忍软电话在后台休眠。网关会将最后一次登记的联系地址保留约两个有效期。默认 600 秒。\n\n如果注册频繁过期，请增大此值（例如 1200）并为软电话解除电池限制。",
        )
        "pbx" -> p(
            "Внешняя АТС (PBX)", "External PBX",
            "Нужны только если «Режим устройство в себе» выключен. PBX host — адрес сервера; user/password — логин на нём; SIP domain — домен, если отличается от адреса.",
            "Only needed when Device-in-itself mode is off. PBX host — the server address; user/password — your login there; SIP domain — the domain if different from the address.",
            "外部 PBX",
            "仅在关闭内置 SIP 服务器模式时需要填写。PBX 主机地址是服务器地址，用户名和密码用于登录。如果 SIP 域名与地址不同，请另行填写。",
        )
        "inbound_target" -> p(
            "Куда переводить входящие", "Inbound → SIP target",
            "SIP-адресат, которому отдаётся входящий сотовый звонок. Пусто — на твой зарегистрированный софтфон (в режиме «устройство в себе») или на имя пользователя (в режиме АТС).",
            "The SIP destination an incoming cellular call is handed to. Empty — your registered softphone (device-in-itself mode) or the username (PBX mode).",
            "来电转接的 SIP 目标",
            "蜂窝来电转接到的 SIP 地址。留空时，内置服务器模式下转到已注册的软电话，PBX 模式下使用账户名。",
        )
        "prefixes" -> p(
            "Префиксы для исходящих", "Dial-out prefixes",
            "Ограничение на номера, которые можно набирать через SIM (для будущих исходящих звонков). Через запятую. Пусто — любой номер.",
            "Restricts which numbers may be dialed out through the SIM (for future outbound calls). Comma-separated. Empty — any number.",
            "外拨号码前缀",
            "限制可通过 SIM 卡外拨的号码（适用于未来的外拨功能）。使用逗号分隔，留空则允许任意号码。",
        )
        "busy" -> p(
            "Второй звонок при занятости", "Second call while busy",
            "Reject — отклонять второй входящий во время разговора. Leave to phone — оставить его обычной звонилке телефона (а SIP-стороне вернуть «занято»).",
            "Reject — refuse a second incoming call during a conversation. Leave to phone — let the phone's native dialer handle it (SIP side gets busy).",
            "通话中的第二个来电",
            "选择「拒接」会拒绝通话中的第二个来电。选择「交给系统电话应用」会由系统电话应用处理，SIP 端收到忙线响应。",
        )
        "call_access" -> p(
            "Доступ к звонкам", "Call access",
            "Как приложение получает доступ к звонкам. Automatic — само. Alongside dialer — рядом со штатной звонилкой (роль «телефон по умолчанию» не забирается, обычно лучший вариант). Default dialer — стать телефоном по умолчанию (нужно на части прошивок и на Android 11, если «рядом» не работает).",
            "How the app gets access to calls. Automatic — chooses for you. Alongside dialer — works next to the native dialer without taking the default-dialer role (usually best). Default dialer — become the default phone app (needed on some firmwares and Android 11 if the alongside mode fails).",
            "通话访问",
            "应用访问通话的方式。「自动」会自动选择。「与原电话应用并行」无需成为默认电话应用，通常优先选择。「默认电话应用」会接管该角色。某些系统需要这种方式，Android 11 的并行方式失效时也可使用。",
        )
        "keep_dialer" -> p(
            "Сохранять роль звонилки", "Keep default-dialer role",
            "Если шлюз был «телефоном по умолчанию» — при выключении оставить роль за ним, а не возвращать прежнюю звонилку. Применяется при следующем выключении.",
            "If the gateway was the default phone app, keep that role when switching off instead of restoring the previous dialer. Applies at the next switch-off.",
            "保留默认电话应用角色",
            "如果网关是默认电话应用，关闭网关时会保留该角色，下次关闭时生效。",
        )
        "audio_method" -> p(
            "Способ захвата звука", "Cellular audio method",
            "САМЫЙ ВАЖНЫЙ параметр при проблемах со звуком — зависит от модели телефона.\n\n• Direct telephony — прямой захват тракта телефонии (рабочий на многих Qualcomm, в т.ч. Nubia).\n• Call redirection — официальная переадресация звука (Android 13+), на части устройств не работает.\n• Automatic — выбор сам, но иногда ошибается.\n\nКак проверить: включи «pjsip debug log», позвони, в журнале найди строку «tap closed … method=… backendFailures=…». Правильный метод: backendFailures ПУСТО и собеседники слышат друг друга. Если тишина или есть «record read 0» — переключи метод и позвони снова.",
            "THE most important setting for audio problems — it depends on the phone model.\n\n• Direct telephony — direct capture of the telephony path (works on many Qualcomm phones, incl. Nubia).\n• Call redirection — the official call-audio redirection (Android 13+); fails on some devices.\n• Automatic — chooses for you, but sometimes wrongly.\n\nHow to check: turn on «pjsip debug log», make a call, find the log line «tap closed … method=… backendFailures=…». The right method shows backendFailures EMPTY and both sides hear each other. If there's silence or «record read 0», switch the method and call again.",
            "蜂窝通话音频方式",
            "这是排查音频问题时最重要的设置，具体取决于手机型号。\n\n• 直接访问通话音频：直接从电话音频通路采集声音，支持许多采用高通芯片的手机，包括努比亚。\n• 重定向通话音频：使用 Android 13 及以上版本提供的通话音频重定向，部分设备不支持。\n• 自动：由应用自动选择，有时可能选错。\n\n验证方法：开启「pjsip debug log」后拨打电话，查看日志中的「tap closed … method=… backendFailures=…」。正常时 backendFailures 为空，双方都能听见对方。如果没有声音，或看到「record read 0」，请切换方式后重试。",
        )
        "mute_earpiece" -> p(
            "Глушить динамик шлюза", "Mute local call output",
            "Глушить звук вызова из динамика самого телефона-шлюза, пока идёт мост (чтобы он не «фонил» рядом). Применяется со следующего звонка.",
            "Mute the call audio from the gateway phone's own speaker while bridging. Applies from the next call.",
            "将本机通话声音静音",
            "转接通话时让网关手机的扬声器保持静音。下次通话时生效。",
        )
        "loopback" -> p(
            "Эхо-тест", "Loopback test",
            "Диагностика: входящие звонки не соединяются с софтфоном, а возвращаются эхом звонящему. Удобно проверить сам звуковой тракт. В обычной работе — выкл.",
            "Diagnostic: incoming calls are echoed back to the caller instead of bridging to the softphone. Handy to test the audio path. Keep off in normal use.",
            "回环测试",
            "此诊断会将来电音频回放给来电者，用于测试音频通路。测试时不转接到软电话，平时请关闭。",
        )
        "debug_log" -> p(
            "Подробный журнал", "Debug log",
            "Включает подробный журнал (номера маскируются). Нужен для диагностики звука и регистрации. В обычной работе можно выключить.",
            "Enables verbose logging (phone numbers masked). Useful for diagnosing audio and registration. Can be off in normal use.",
            "调试日志",
            "开启详细日志，电话号码会被遮蔽。适合排查音频和注册问题，平时可以关闭。",
        )
        "language" -> p(
            "Язык интерфейса", "Interface language",
            "Язык этого приложения. Меняется сразу, перезапуск не нужен.",
            "The language of this app. Applies immediately, no restart needed.",
            "界面语言",
            "切换应用语言后立即生效，无需重启。",
        )
        else -> null
    }
}

/** FAQ / help content, as a list of (question, answer) pairs in the current language. */
fun faqEntries(lang: UiLang): List<Pair<String, String>> {
    fun e(qRu: String, aRu: String, qEn: String, aEn: String, qZh: String, aZh: String) =
        when (lang) {
            UiLang.RU -> qRu to aRu
            UiLang.EN -> qEn to aEn
            UiLang.ZH -> qZh to aZh
        }
    return listOf(
        e(
            "Как подключить SIP-клиент?",
            "Откройте «Добавочные», включите SIP по UDP и создайте аккаунт. В софтфоне в той же локальной сети введите адрес, порт, логин и пароль из карточки аккаунта. Выберите UDP и включите регистрацию.",
            "How do I connect a SIP client?",
            "Open Extensions, enable SIP over UDP, and create an account. In a softphone on the same local network, enter the server address, port, username, and password shown on the account card. Choose UDP and turn on registration.",
            "如何连接 SIP 客户端？",
            "打开「分机」，启用 SIP over UDP 并创建账户。在同一局域网的软电话中输入账户卡片上的服务器地址、端口、用户名和密码，选择 UDP 并启用注册。",
        ),
        e(
            "Как проверить звонки через SIM?",
            "Включите передачу звонков на экране «Обзор». Позвоните на номер SIM и ответьте в софтфоне. Затем наберите внешний номер из софтфона. Проверьте, что в обоих звонках слышно обе стороны.",
            "How do I test calls through the SIM?",
            "Enable SIM call routing on Overview. Call the SIM number and answer in the softphone. Then dial an external number from the softphone. Check that both parties can hear each other in both calls.",
            "如何测试通过 SIM 卡通话？",
            "在「概览」中开启 SIM 通话路由。拨打 SIM 卡号码并用软电话接听。再通过软电话拨打外部号码，确认两次通话的双方都能听到对方。",
        ),
        e(
            "Зачем нужен Shizuku?",
            "Free SIM PBX использует Shizuku для доступа к звуку сотового звонка. Запустите официальный Shizuku и разрешите доступ шлюзу. После перезагрузки проверьте его состояние на экране «Обзор».",
            "Why does the gateway need Shizuku?",
            "Free SIM PBX uses Shizuku to access cellular call audio. Start the official Shizuku app and grant access to the gateway. Check its status under Overview after a reboot.",
            "为什么网关需要 Shizuku？",
            "Free SIM PBX 通过 Shizuku 访问蜂窝通话音频。启动官方 Shizuku 应用并授权网关。设备重启后，在「概览」中检查其状态。",
        ),
        e(
            "SIP-клиент не регистрируется",
            "Проверьте, что устройства в одной локальной сети, адрес и порт совпадают с карточкой добавочного, выбран UDP и указан пароль именно этого аккаунта. Если регистрация пропадает в фоне, проверьте настройки энергосбережения софтфона.",
            "The SIP client does not register",
            "Check that both devices are on the same local network, the server and port match the extension card, UDP is selected, and the password belongs to that account. If registration drops in the background, check the softphone's battery settings.",
            "SIP 客户端无法注册",
            "确认设备位于同一局域网，服务器和端口与分机卡片一致，传输协议为 UDP，且使用的是该账户的密码。如果后台注册掉线，请检查软电话的电池设置。",
        ),
        e(
            "Звонок соединился, но нет звука",
            "В настройках и диагностике попробуйте другой способ доступа к звуку звонка и повторите вызов. Если удалённый собеседник не слышит только вас, проверьте разрешение на микрофон в софтфоне.",
            "The call connects but there is no audio",
            "Try the other cellular audio method under Settings and diagnostics, then repeat the call. If only the remote party cannot hear you, check the softphone's microphone permission.",
            "通话已接通但没有声音",
            "在「设置与诊断」中尝试另一种蜂窝通话音频方式并重拨。如果只有对方听不到你，请检查软电话的麦克风权限。",
        ),
    )
}
