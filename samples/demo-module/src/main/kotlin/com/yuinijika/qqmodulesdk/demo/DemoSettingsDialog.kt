package com.yuinijika.qqmodulesdk.demo

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.ContextWrapper
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.io.File
import android.os.Handler
import android.os.Looper
import com.yuinijika.qqmodulesdk.api.qq.ChatType
import com.yuinijika.qqmodulesdk.api.qq.ContactRef
import com.yuinijika.qqmodulesdk.api.qq.Message
import com.yuinijika.qqmodulesdk.api.qq.MessageElement
import com.yuinijika.qqmodulesdk.api.qq.MemberRole
import com.yuinijika.qqmodulesdk.api.qq.MessageReceivedEvent
import com.yuinijika.qqmodulesdk.api.qq.ats
import com.yuinijika.qqmodulesdk.api.qq.images
import com.yuinijika.qqmodulesdk.api.qq.isGroup
import com.yuinijika.qqmodulesdk.dexkit.DexCacheKey
import com.yuinijika.qqmodulesdk.dexkit.DexKitSession
import com.yuinijika.qqmodulesdk.event.subscribe
import com.yuinijika.qqmodulesdk.protocol.OidbCodec
import com.yuinijika.qqmodulesdk.protocol.OidbPacket
import com.yuinijika.qqmodulesdk.protocol.WupCodec
import com.yuinijika.qqmodulesdk.store.ConfigBackup
import com.yuinijika.qqmodulesdk.store.InMemoryConfigStore
import com.yuinijika.qqmodulesdk.api.ActionMeta
import com.yuinijika.qqmodulesdk.api.HostCondition
import com.yuinijika.qqmodulesdk.api.ProcessRole
import com.yuinijika.qqmodulesdk.api.StartupPhase
import com.yuinijika.qqmodulesdk.core.StartupPlan
import com.yuinijika.qqmodulesdk.core.StartupSequencer
import com.yuinijika.qqmodulesdk.qq.QqServiceLocator
import com.yuinijika.qqmodulesdk.qq.QqMessageMapper
import com.yuinijika.qqmodulesdk.store.ConfigMigration
import com.yuinijika.qqmodulesdk.store.ConfigMigrations
import com.yuinijika.qqmodulesdk.store.ObservableConfigStore
import com.yuinijika.qqmodulesdk.qq.ui.QqToast
import com.yuinijika.qqmodulesdk.api.ConfigStore
import com.yuinijika.qqmodulesdk.feature.Feature
import com.yuinijika.qqmodulesdk.feature.OptionDescriptor
import com.yuinijika.qqmodulesdk.feature.OptionKind

/**
 * Basic SDK debug and settings panel shown from the injected QQ settings entry.
 * Uses framework views only; cards, controls and colors are built programmatically
 * and follow the current light/dark mode.
 */
internal object DemoSettingsDialog {
    private class Palette(
        val background: Int,
        val card: Int,
        val primaryText: Int,
        val secondaryText: Int,
        val accent: Int,
        val divider: Int,
        val field: Int,
        val switchOff: Int,
        val pill: Int,
        val pillText: Int,
        val badgeBg: Int,
    )

    private fun paletteFor(dark: Boolean): Palette = if (dark) {
        Palette(
            background = 0xFF000000.toInt(),
            card = 0xFF1C1C1E.toInt(),
            primaryText = 0xFFFFFFFF.toInt(),
            secondaryText = 0xFF98989F.toInt(),
            accent = 0xFF0A84FF.toInt(),
            divider = 0xFF38383A.toInt(),
            field = 0xFF2C2C2E.toInt(),
            switchOff = 0xFF39393D.toInt(),
            pill = 0xFF2C2C2E.toInt(),
            pillText = 0xFF0A84FF.toInt(),
            badgeBg = 0xFF2C2C2E.toInt(),
        )
    } else {
        Palette(
            background = 0xFFF2F2F7.toInt(),
            card = 0xFFFFFFFF.toInt(),
            primaryText = 0xFF000000.toInt(),
            secondaryText = 0xFF6C6C70.toInt(),
            accent = 0xFF007AFF.toInt(),
            divider = 0xFFE5E5EA.toInt(),
            field = 0xFFF2F2F7.toInt(),
            switchOff = 0xFFD1D1D6.toInt(),
            pill = 0xFFE9E9EE.toInt(),
            pillText = 0xFF007AFF.toInt(),
            badgeBg = 0xFFE9E9EE.toInt(),
        )
    }

    fun show(context: Context) {
        val activity = context.findActivity()
        if (activity == null) {
            Toast.makeText(context, "SDK 调试面板：无法取得 Activity 上下文", Toast.LENGTH_LONG).show()
            return
        }
        val night = (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val palette = paletteFor(night)
        val density = activity.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)

        val scroll = ScrollView(activity).apply { isFillViewport = true }
        val page = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(28))
        }
        scroll.addView(page)

        // Header
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(8), 0, dp(8))
        }
        val titleBox = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleBox.addView(makeText(activity, "QQ Module SDK", 26f, palette.primaryText, bold = true))
        titleBox.addView(makeText(activity, "调试与设置", 13f, palette.secondaryText))
        header.addView(titleBox)
        header.addView(pillButton(activity, "完成", palette, ::dp, primary = true).apply {
            setOnClickListener { dialog.dismiss() }
        })
        page.addView(header)

        val runtime = DemoModuleRuntime
        val env = runtime.env
        val engine = runtime.engine

        // Status card
        page.addView(sectionTitle(activity, "运行状态", palette, ::dp))
        val statusCard = card(activity, palette, ::dp)
        if (env == null) {
            statusCard.addView(infoRow(activity, "状态", "SDK 未就绪（Bootstrap 回调尚未执行）", palette, ::dp))
        } else {
            statusCard.addView(
                infoRow(
                    activity,
                    "宿主",
                    "${env.hostProfile.hostType} ${env.hostProfile.version.versionName} " +
                        "(${env.hostProfile.version.versionCode})",
                    palette,
                    ::dp,
                ),
            )
            statusCard.addView(divider(activity, palette, ::dp, inset = true))
            statusCard.addView(infoRow(activity, "进程", "${env.processName} · ${env.processRole}", palette, ::dp))
            statusCard.addView(divider(activity, palette, ::dp, inset = true))
            statusCard.addView(
                infoRow(
                    activity,
                    "环境",
                    "API ${env.hostProfile.androidApiLevel} · " +
                        env.hostProfile.capabilities.joinToString { it.name }.ifEmpty { "无能力" },
                    palette,
                    ::dp,
                ),
            )
        }
        if (engine != null) {
            statusCard.addView(divider(activity, palette, ::dp, inset = true))
            statusCard.addView(
                infoRow(
                    activity,
                    "框架",
                    "${engine.info.name} ${engine.info.version} · ${engine.info.kind}",
                    palette,
                    ::dp,
                ),
            )
        }
        val lifecycle = runtime.featureLifecycle
        statusCard.addView(divider(activity, palette, ::dp, inset = true))
        statusCard.addView(
            infoRow(
                activity,
                "阶段",
                lifecycle?.completedPhases()?.joinToString { it.name }?.ifEmpty { "无" } ?: "未初始化",
                palette,
                ::dp,
            ),
        )
        if (runtime.postFrameTasks.isNotEmpty()) {
            statusCard.addView(divider(activity, palette, ::dp, inset = true))
            statusCard.addView(
                infoRow(activity, "后置任务", runtime.postFrameTasks.joinToString(), palette, ::dp),
            )
        }
        statusCard.addView(divider(activity, palette, ::dp, inset = true))
        statusCard.addView(
            infoRow(activity, "菜单入口", runtime.menuStatus.ifBlank { "尚未注入" }, palette, ::dp),
        )
        val accountView = makeText(activity, "读取中…", 14f, palette.primaryText)
        statusCard.addView(divider(activity, palette, ::dp, inset = true))
        statusCard.addView(infoRow(activity, "账号", accountView, palette, ::dp))
        page.addView(statusCard)
        fun refreshAccount() {
            val result = runtime.qq?.account?.current()
            accountView.text = when {
                result == null -> "不可用（QqServices 尚未初始化）"
                result.isSuccess -> result.getOrNull()?.let { info ->
                    "${info.uin}${info.nickname?.let { nickname -> "（$nickname）" } ?: ""}"
                } ?: "空"
                else -> "读取失败：${result.errorOrNull()?.message}"
            }
        }
        refreshAccount()

        // Features
        page.addView(sectionTitle(activity, "功能与选项", palette, ::dp))
        val registry = runtime.featureRegistry
        val store = runtime.store
        if (registry == null || store == null) {
            val card = card(activity, palette, ::dp)
            card.addView(infoRow(activity, "提示", "FeatureRegistry / ConfigStore 尚未初始化", palette, ::dp))
            page.addView(card)
        } else {
            for (feature in registry.all) {
                page.addView(featureCard(activity, store, feature, palette, ::dp))
            }
            page.addView(
                makeText(
                    activity,
                    "开关仅持久化，已安装 Hook 不会卸载，下次启动生效；选项修改实时读写。",
                    12f,
                    palette.secondaryText,
                ).apply { setPadding(dp(4), dp(8), dp(4), 0) },
            )
        }

        // Service debugging
        page.addView(sectionTitle(activity, "服务调试（只读）", palette, ::dp))
        val serviceCard = card(activity, palette, ::dp)
        val groupsView = makeText(activity, "群列表：未读取", 14f, palette.primaryText).apply {
            setPadding(dp(16), dp(12), dp(16), dp(4))
        }
        serviceCard.addView(groupsView)
        val buttonRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), dp(6), dp(12), dp(12))
        }
        buttonRow.addView(pillButton(activity, "刷新账号", palette, ::dp, primary = false).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
            setOnClickListener { refreshAccount() }
        })
        buttonRow.addView(pillButton(activity, "读取群列表", palette, ::dp, primary = false).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(6)
            }
            setOnClickListener {
                val result = runtime.qq?.groups?.groups()
                val text = when {
                    result == null -> "QqServices 尚未初始化"
                    result.isSuccess -> result.getOrNull()
                        ?.joinToString("\n") { "${it.groupUin}  ${it.name}" }
                        ?.ifEmpty { "（空）" } ?: "（空）"
                    else -> "失败：${result.errorOrNull()?.code} ${result.errorOrNull()?.message}"
                }
                groupsView.text = "群列表：\n$text"
            }
        })
        buttonRow.addView(pillButton(activity, "读取群成员", palette, ::dp, primary = false).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(6)
            }
            setOnClickListener {
                val groupService = runtime.qq?.groups
                if (groupService == null) {
                    groupsView.text = "群成员：QqServices 尚未初始化"
                    return@setOnClickListener
                }
                groupsView.text = "群成员：读取中…"
                val groupsResult = groupService.groups()
                val firstGroup = groupsResult.getOrNull()?.firstOrNull()
                if (firstGroup == null) {
                    groupsView.text = if (groupsResult.isSuccess) {
                        "群成员：当前账号没有群"
                    } else {
                        "群成员：群列表读取失败 ${groupsResult.errorOrNull()?.message}"
                    }
                    return@setOnClickListener
                }
                val groupUin = firstGroup.groupUin
                groupService.members(groupUin) { result ->
                    Handler(Looper.getMainLooper()).post {
                        val text = if (result.isSuccess) {
                            val members = result.getOrNull().orEmpty()
                            val preview = members.take(8).joinToString("\n") { member ->
                                val role = when (member.role) {
                                    MemberRole.OWNER -> "[群主]"
                                    MemberRole.ADMIN -> "[管理]"
                                    else -> ""
                                }
                                "$role${member.uin} ${member.card ?: member.nickname.orEmpty()}"
                            }
                            val more = if (members.size > 8) "\n…" else ""
                            "群 $groupUin 成员 ${members.size} 人：\n$preview$more"
                        } else {
                            "群成员读取失败：${result.errorOrNull()?.code} ${result.errorOrNull()?.message}"
                        }
                        runCatching { groupsView.text = text }
                    }
                }
            }
        })
        serviceCard.addView(buttonRow)
        page.addView(serviceCard)

        // SDK self checks
        page.addView(sectionTitle(activity, "SDK 自检", palette, ::dp))
        fun actionRow(target: LinearLayout, vararg buttons: Button) {
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(12), dp(8), dp(12), dp(4))
            }
            buttons.forEachIndexed { index, button ->
                row.addView(button.apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (index > 0) marginStart = dp(6)
                    }
                })
            }
            target.addView(row)
        }
        fun statusView(initial: String): TextView = makeText(activity, initial, 13f, palette.secondaryText).apply {
            setPadding(dp(16), dp(4), dp(16), dp(12))
        }

        val protocolCard = card(activity, palette, ::dp)
        val protocolStatus = statusView("WUP / OIDB 编解码往返")
        actionRow(
            protocolCard,
            pillButton(activity, "协议往返测试", palette, ::dp, primary = false).apply {
                setOnClickListener {
                    val payload = byteArrayOf(1, 2, 3, 4)
                    val wupOk = WupCodec.decode(WupCodec.encode(payload)).getOrNull()?.contentEquals(payload) == true
                    val packet = OidbPacket(command = 0xEB7, serviceType = 1, body = payload, clientVersion = "sdk-demo")
                    val oidbOk = OidbCodec.decode(OidbCodec.encode(packet)).getOrNull() == packet
                    protocolStatus.text = "WUP ${if (wupOk) "通过" else "失败"} · OIDB ${if (oidbOk) "通过" else "失败"}"
                    protocolStatus.setTextColor(if (wupOk && oidbOk) palette.secondaryText else 0xFFD70015.toInt())
                }
            },
        )
        protocolCard.addView(protocolStatus)
        page.addView(protocolCard)

        val backupCard = card(activity, palette, ::dp)
        val backupStatus = statusView("配置备份导出 / 恢复校验")
        actionRow(
            backupCard,
            pillButton(activity, "导出预览", palette, ::dp, primary = false).apply {
                setOnClickListener {
                    val currentStore = runtime.store
                    backupStatus.text = if (currentStore == null) {
                        "ConfigStore 未初始化"
                    } else {
                        val text = ConfigBackup.export(currentStore)
                        "已导出 ${text.length} 字符\n" + text.lineSequence().take(4).joinToString("\n")
                    }
                }
            },
            pillButton(activity, "恢复校验", palette, ::dp, primary = false).apply {
                setOnClickListener {
                    val currentStore = runtime.store
                    if (currentStore == null) {
                        backupStatus.text = "ConfigStore 未初始化"
                    } else {
                        val exported = ConfigBackup.export(currentStore)
                        val scratch = InMemoryConfigStore()
                        val restored = ConfigBackup.restore(scratch, exported)
                        backupStatus.text = if (restored.isSuccess && scratch.snapshot() == currentStore.snapshot()) {
                            "校验通过：${restored.getOrNull()} 项，快照一致"
                        } else {
                            "校验失败：${restored.errorOrNull()?.message}"
                        }
                    }
                }
            },
        )
        backupCard.addView(backupStatus)
        page.addView(backupCard)

        val eventCard = card(activity, palette, ::dp)
        val eventStatus = statusView("Dispatch 测试事件并统计订阅结果")
        actionRow(
            eventCard,
            pillButton(activity, "事件总线自检", palette, ::dp, primary = false).apply {
                setOnClickListener {
                    val bus = runtime.eventBus
                    if (bus == null) {
                        eventStatus.text = "EventBus 未初始化"
                    } else {
                        var delivered = 0
                        val subscription = bus.subscribe<MessageReceivedEvent> { delivered++ }
                        val sample = Message(
                            id = 1L,
                            contact = ContactRef(ChatType.GROUP, "12345"),
                            senderUin = "10001",
                            elements = listOf(
                                MessageElement.Text("ping"),
                                MessageElement.Image(path = "/tmp/a.jpg"),
                                MessageElement.At(targetUin = "10086"),
                            ),
                        )
                        val report = bus.dispatch(MessageReceivedEvent(sample))
                        subscription.close()
                        eventStatus.text = "投递 $delivered 次，delivered=${report.delivered} failed=${report.failed}；" +
                            "isGroup=${sample.isGroup} images=${sample.images.size} ats=${sample.ats.size}"
                    }
                }
            },
        )
        eventCard.addView(eventStatus)
        page.addView(eventCard)

        val taskCard = card(activity, palette, ::dp)
        val taskStatus = statusView("TaskScheduler 延迟任务")
        actionRow(
            taskCard,
            pillButton(activity, "3 秒后提示", palette, ::dp, primary = false).apply {
                setOnClickListener {
                    val scheduler = runtime.scheduler
                    if (scheduler == null) {
                        taskStatus.text = "TaskScheduler 未初始化"
                    } else {
                        scheduler.schedule("demo-toast", 3000L) {
                            Handler(Looper.getMainLooper()).post {
                                runCatching {
                                    Toast.makeText(activity.applicationContext, "QQ Module SDK 定时任务触发", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                        taskStatus.text = "已调度：3 秒后弹出 Toast"
                    }
                }
            },
        )
        taskCard.addView(taskStatus)
        page.addView(taskCard)

        val dexCard = card(activity, palette, ::dp)
        val dexStatus = statusView("DexKit 会话检测（后台线程）")
        actionRow(
            dexCard,
            pillButton(activity, "检测 DexKit", palette, ::dp, primary = false).apply {
                setOnClickListener {
                    val currentEnv = runtime.env
                    if (currentEnv == null) {
                        dexStatus.text = "HostEnv 未就绪"
                    } else {
                        dexStatus.text = "检测中…"
                        Thread {
                            val session = DexKitSession(cacheFile = File(currentEnv.moduleDataPath, "dexkit/demo-cache.properties"))
                            val key = DexCacheKey(
                                moduleVersion = "0.1.0",
                                hostVersionCode = currentEnv.hostProfile.version.versionCode,
                                hostVersionName = currentEnv.hostProfile.version.versionName,
                            )
                            val opened = session.open(activity.applicationInfo.sourceDir, currentEnv.hostClassLoader, key)
                            val text = if (opened.isSuccess) {
                                "DexKit 已打开：dex=${session.dexCount}，复用缓存=${session.isCacheReused}"
                            } else {
                                "打开失败：${opened.errorOrNull()?.message}"
                            }
                            session.close()
                            Handler(Looper.getMainLooper()).post {
                                runCatching { dexStatus.text = text }
                            }
                        }.start()
                    }
                }
            },
        )
        dexCard.addView(dexStatus)
        page.addView(dexCard)

        val convenienceCard = card(activity, palette, ::dp)
        val convenienceStatus = statusView("Dry-Run 网关验证便捷消息与群管理封装")
        actionRow(
            convenienceCard,
            pillButton(activity, "便捷 API 自检", palette, ::dp, primary = false).apply {
                setOnClickListener {
                    val dry = DemoDryRunGateway()
                    val api = QqServiceLocator(dry)
                    val group = ContactRef(ChatType.GROUP, "12345")
                    val results = listOf(
                        api.messages.sendText(group, "hello"),
                        api.messages.sendImage(group, "/tmp/a.jpg", "sum"),
                        api.messages.sendVoice(group, "/tmp/a.silk", 1500),
                        api.messages.sendVideo(group, "/tmp/v.mp4"),
                        api.messages.sendFile(group, "/tmp/f.txt", "f.txt"),
                        api.messages.sendCard(group, "{\"app\":1}"),
                        api.messages.sendReplyText(group, 7L, "reply"),
                        api.messages.sendAt(group, "10086", "hi"),
                        api.messages.sendAt(group, ""),
                        api.groups.unmuteMember("12345", "10001"),
                        api.groups.kickMember("12345", "10001", false),
                        api.groups.setMemberAdmin("12345", "10001", true),
                        api.groups.setMemberCard("12345", "10001", "名片"),
                        api.groups.setShutUpAll("12345", true),
                        api.interaction.poke(group, "10086"),
                        api.interaction.like("10001", 2),
                    )
                    val failures = results.count { it.isFailure }
                    val lines = dry.sent.take(4).joinToString("\n") { sent ->
                        "${sent.contact.peerUin}: " + sent.elements.joinToString("+") { it::class.simpleName ?: "?" }
                    }
                    convenienceStatus.text = "调用 ${results.size} 项，失败 $failures；消息构造 ${dry.sent.size} 条\n$lines\n" +
                        "其他调用：${dry.calls.joinToString()}"
                }
            },
        )
        convenienceCard.addView(convenienceStatus)
        page.addView(convenienceCard)

        val extensionCard = card(activity, palette, ::dp)
        val extensionStatus = statusView("协程 / 配置监听与迁移 / 消息元素映射自检")
        actionRow(
            extensionCard,
            pillButton(activity, "协程调度", palette, ::dp, primary = false).apply {
                setOnClickListener {
                    val scope = runtime.moduleScope
                    if (scope == null) {
                        extensionStatus.text = "ModuleScope 未初始化"
                    } else {
                        extensionStatus.text = "协程运行中…"
                        scope.launchDefault {
                            val value = 6 * 7
                            scope.postMain { extensionStatus.text = "Default -> Main 调度通过: $value" }
                        }
                    }
                }
            },
            pillButton(activity, "配置监听", palette, ::dp, primary = false).apply {
                setOnClickListener {
                    val inner = InMemoryConfigStore()
                    val observable = ObservableConfigStore(inner)
                    val events = mutableListOf<String>()
                    val handle = observable.addListener { key, value -> events += "$key=$value" }
                    observable.putBoolean("flag", true)
                    observable.remove("flag")
                    handle.close()
                    observable.putString("after_close", "x")
                    val migrations = listOf(
                        object : ConfigMigration {
                            override val version: Int = 1
                            override fun migrate(store: com.yuinijika.qqmodulesdk.api.ConfigStore) {
                                store.putString("migrated", "ok")
                            }
                        },
                    )
                    val result = ConfigMigrations.run(inner, migrations)
                    extensionStatus.text = "监听 ${events.joinToString()}；迁移 ${result.getOrNull()} 步，版本 ${ConfigMigrations.currentVersion(inner)}"
                }
            },
            pillButton(activity, "消息映射", palette, ::dp, primary = false).apply {
                setOnClickListener {
                    val record = HostRecord(
                        msgId = 7L,
                        chatType = 2,
                        peerUin = "12345",
                        senderUin = "10001",
                        elements = listOf(
                            HostElement(1, textElement = HostAtText("@小明 ", 2, "uid-at", 10086L)),
                            HostElement(1, textElement = HostAtText("hello ", 0, "", 0L)),
                            HostElement(4, pttElement = HostPtt("/tmp/a.silk", 2000)),
                        ),
                    )
                    val message = QqMessageMapper.fromHostRecord(record)
                    val atCount = message?.elements?.count { it is MessageElement.At } ?: 0
                    val voice = message?.elements?.filterIsInstance<MessageElement.Voice>()?.firstOrNull()
                    extensionStatus.text =
                        "元素 ${message?.elements?.size}；text=${message?.text}；at=$atCount；voice=${voice?.path}/${voice?.durationMs}ms"
                }
            },
        )
        extensionCard.addView(extensionStatus)
        page.addView(extensionCard)

        val systemCard = card(activity, palette, ::dp)
        val systemStatus = statusView("启动阶段 / 宿主 Toast 自检")
        actionRow(
            systemCard,
            pillButton(activity, "启动阶段自检", palette, ::dp, primary = false).apply {
                setOnClickListener {
                    val plan = StartupPlan(
                        critical = listOf(SelfCheckAction("critical", StartupPhase.CRITICAL)),
                        early = listOf(SelfCheckAction("early", StartupPhase.EARLY)),
                        deferred = listOf(SelfCheckAction("deferred", StartupPhase.DEFERRED)),
                        background = listOf(SelfCheckAction("background", StartupPhase.BACKGROUND)),
                    )
                    val executed = mutableListOf<String>()
                    val sequencer = StartupSequencer(plan, runner = { executed += it.key })
                    sequencer.runCritical()
                    sequencer.runEarly()
                    sequencer.runDeferred()
                    sequencer.runDeferred()
                    sequencer.runBackground()
                    val firstFrame = sequencer.onFirstFrame()
                    val secondFrame = sequencer.onFirstFrame()
                    systemStatus.text =
                        "执行 ${executed.joinToString(" → ")}；首帧一次=$firstFrame，重复首帧被忽略=${!secondFrame}"
                }
            },
            pillButton(activity, "宿主 Toast", palette, ::dp, primary = false).apply {
                setOnClickListener {
                    val currentEnv = runtime.env
                    if (currentEnv == null) {
                        systemStatus.text = "HostEnv 未就绪"
                    } else {
                        val hosted = QqToast.show(currentEnv.hostClassLoader, activity, "QQ Module SDK Toast")
                        systemStatus.text = if (hosted) {
                            "已通过宿主 QQToastUtil 提示"
                        } else {
                            "宿主 API 不可用，已回退系统 Toast"
                        }
                    }
                }
            },
        )
        systemCard.addView(systemStatus)
        page.addView(systemCard)

        dialog.setContentView(scroll)
        dialog.show()
        dialog.window?.apply {
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ColorDrawable(palette.background))
            statusBarColor = palette.background
        }
    }

    private fun rounded(color: Int, radiusDp: Float, density: Float, strokeDp: Float = 0f, strokeColor: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusDp * density
            setColor(color)
            if (strokeDp > 0f) {
                setStroke((strokeDp * density).toInt().coerceAtLeast(1), strokeColor)
            }
        }

    private fun makeText(activity: Activity, text: String, sp: Float, color: Int, bold: Boolean = false): TextView =
        TextView(activity).apply {
            this.text = text
            textSize = sp
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            includeFontPadding = false
        }

    private fun sectionTitle(activity: Activity, text: String, palette: Palette, dp: (Int) -> Int): TextView =
        TextView(activity).apply {
            this.text = text
            textSize = 13f
            setTextColor(palette.secondaryText)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(4), dp(18), dp(4), dp(6))
            includeFontPadding = false
        }

    private fun card(activity: Activity, palette: Palette, dp: (Int) -> Int): LinearLayout =
        LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(palette.card, 14f, activity.resources.displayMetrics.density)
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = dp(4) }
        }

    private fun divider(activity: Activity, palette: Palette, dp: (Int) -> Int, inset: Boolean): View =
        View(activity).apply {
            setBackgroundColor(palette.divider)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                1,
            ).apply { if (inset) marginStart = dp(16) }
        }

    private fun infoRow(activity: Activity, label: String, value: String, palette: Palette, dp: (Int) -> Int): View {
        val valueView = makeText(activity, value, 14f, palette.primaryText)
        return infoRow(activity, label, valueView, palette, dp)
    }

    private fun infoRow(activity: Activity, label: String, valueView: TextView, palette: Palette, dp: (Int) -> Int): View {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        row.addView(makeText(activity, label, 14f, palette.secondaryText).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.32f)
        })
        valueView.gravity = Gravity.END
        row.addView(valueView.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.68f)
        })
        return row
    }

    private fun pillButton(activity: Activity, text: String, palette: Palette, dp: (Int) -> Int, primary: Boolean): Button =
        Button(activity).apply {
            this.text = text
            isAllCaps = false
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            minWidth = 0
            minimumWidth = 0
            stateListAnimator = null
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = rounded(
                if (primary) palette.accent else palette.pill,
                12f,
                activity.resources.displayMetrics.density,
            )
            setTextColor(if (primary) 0xFFFFFFFF.toInt() else palette.pillText)
        }

    private fun styledSwitch(activity: Activity, palette: Palette, checked: Boolean, onChanged: (Boolean) -> Unit): Switch =
        Switch(activity).apply {
            isChecked = checked
            thumbTintList = ColorStateList.valueOf(0xFFFFFFFF.toInt())
            trackTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(palette.accent, palette.switchOff),
            )
            setOnCheckedChangeListener { _, value -> onChanged(value) }
        }

    private fun featureCard(
        activity: Activity,
        store: ConfigStore,
        feature: Feature,
        palette: Palette,
        dp: (Int) -> Int,
    ): View {
        val card = card(activity, palette, dp)
        val headerRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(12), dp(12))
        }
        val titleColumn = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(0, 0, dp(8), 0)
        }
        titleColumn.addView(makeText(activity, feature.name, 16f, palette.primaryText))
        titleColumn.addView(makeText(activity, feature.key, 12f, palette.secondaryText).apply {
            setPadding(0, dp(2), 0, 0)
        })
        if (feature.description.isNotBlank()) {
            titleColumn.addView(makeText(activity, feature.description, 13f, palette.secondaryText).apply {
                setPadding(0, dp(4), 0, 0)
            })
        }
        headerRow.addView(titleColumn)
        if (feature.hidden) {
            headerRow.addView(makeText(activity, "INFRA", 11f, palette.secondaryText, bold = true).apply {
                background = rounded(palette.badgeBg, 8f, activity.resources.displayMetrics.density)
                setPadding(dp(8), dp(4), dp(8), dp(4))
            })
        } else {
            headerRow.addView(
                styledSwitch(activity, palette, store.getBoolean(feature.key, feature.defaultEnabled)) { checked ->
                    store.putBoolean(feature.key, checked)
                },
            )
        }
        card.addView(headerRow)

        for (option in feature.options) {
            card.addView(divider(activity, palette, dp, inset = true))
            card.addView(optionRow(activity, store, option, palette, dp))
        }
        return card
    }

    private fun optionRow(
        activity: Activity,
        store: ConfigStore,
        option: OptionDescriptor,
        palette: Palette,
        dp: (Int) -> Int,
    ): View {
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(12))
        }
        val title = option.name.ifBlank { option.settingKey }
        container.addView(makeText(activity, title, 15f, palette.primaryText))
        container.addView(makeText(activity, option.fullKey, 12f, palette.secondaryText).apply {
            setPadding(0, dp(2), 0, dp(6))
        })
        when (option.kind) {
            OptionKind.BOOLEAN -> {
                val default = option.defaultValue as? Boolean ?: false
                container.addView(
                    styledSwitch(activity, palette, store.getBoolean(option.fullKey, default)) { checked ->
                        store.putBoolean(option.fullKey, checked)
                    },
                )
            }
            OptionKind.INT_CHOICE -> {
                val default = option.defaultValue as? Int ?: 0
                val spinner = Spinner(activity).apply {
                    background = rounded(palette.field, 10f, activity.resources.displayMetrics.density)
                    adapter = PaletteSpinnerAdapter(
                        activity,
                        option.choices,
                        palette,
                        activity.resources.displayMetrics.density,
                    ).also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
                    val current = store.getInt(option.fullKey, default)
                        .coerceIn(0, (option.choices.size - 1).coerceAtLeast(0))
                    setSelection(current)
                    onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                        override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                            store.putInt(option.fullKey, position)
                        }

                        override fun onNothingSelected(parent: AdapterView<*>?) = Unit
                    }
                }
                container.addView(
                    spinner,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
                )
            }
            OptionKind.INT -> {
                val default = option.defaultValue as? Int ?: 0
                container.addView(
                    styledEditText(activity, palette, dp).apply {
                        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED
                        setText(store.getInt(option.fullKey, default).toString())
                        addTextChangedListener(object : TextWatcher {
                            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                            override fun afterTextChanged(s: Editable?) {
                                val parsed = s?.toString()?.trim()?.toIntOrNull()
                                if (parsed != null) store.putInt(option.fullKey, parsed)
                            }
                        })
                    },
                )
            }
            OptionKind.STRING -> {
                val default = option.defaultValue as? String ?: ""
                container.addView(
                    styledEditText(activity, palette, dp).apply {
                        setText(store.getString(option.fullKey, default) ?: default)
                        addTextChangedListener(object : TextWatcher {
                            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                            override fun afterTextChanged(s: Editable?) {
                                store.putString(option.fullKey, s?.toString().orEmpty())
                            }
                        })
                    },
                )
            }
        }
        return container
    }

    private fun styledEditText(activity: Activity, palette: Palette, dp: (Int) -> Int): EditText =
        EditText(activity).apply {
            textSize = 15f
            setTextColor(palette.primaryText)
            setHintTextColor(palette.secondaryText)
            background = rounded(palette.field, 10f, activity.resources.displayMetrics.density)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            isSingleLine = true
            includeFontPadding = false
        }

    private class PaletteSpinnerAdapter(
        context: Context,
        items: List<String>,
        private val palette: Palette,
        private val density: Float,
    ) : ArrayAdapter<String>(context, android.R.layout.simple_spinner_item, items) {
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = super.getView(position, convertView, parent) as TextView
            style(view)
            return view
        }

        override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = super.getDropDownView(position, convertView, parent) as TextView
            style(view)
            view.setBackgroundColor(palette.card)
            return view
        }

        private fun style(view: TextView) {
            view.setTextColor(palette.primaryText)
            view.textSize = 15f
            view.setPadding((12 * density).toInt(), (10 * density).toInt(), (12 * density).toInt(), (10 * density).toInt())
        }
    }

    private data class SelfCheckAction(
        override val key: String,
        override val phase: StartupPhase,
        override val roles: Set<ProcessRole> = setOf(ProcessRole.MAIN),
        override val condition: HostCondition = HostCondition.None,
    ) : ActionMeta

    private class HostAtText(
        val content: String,
        val atType: Int,
        val atNtUid: String,
        val atUid: Long,
    )

    private class HostPtt(val filePath: String, val duration: Int)

    private class HostElement(
        val elementType: Int,
        val textElement: HostAtText? = null,
        val pttElement: HostPtt? = null,
    )

    private class HostRecord(
        val msgId: Long,
        val chatType: Int,
        val peerUin: String,
        val senderUin: String,
        val elements: List<HostElement>,
    )

    private fun Context.findActivity(): Activity? {
        var current: Context? = this
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return current as? Activity
    }
}
