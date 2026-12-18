package com.yuinijika.qqmodulesdk.demo

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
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
import com.yuinijika.qqmodulesdk.api.ConfigStore
import com.yuinijika.qqmodulesdk.feature.Feature
import com.yuinijika.qqmodulesdk.feature.OptionDescriptor
import com.yuinijika.qqmodulesdk.feature.OptionKind

/**
 * Basic SDK debug and settings panel shown from the injected QQ settings entry.
 * Uses only framework views so it works inside the host process without extra
 * resources or Compose dependencies.
 */
internal object DemoSettingsDialog {
    fun show(context: Context) {
        val activity = context.findActivity()
        if (activity == null) {
            Toast.makeText(context, "SDK 调试面板：无法取得 Activity 上下文", Toast.LENGTH_LONG).show()
            return
        }
        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_Light_NoActionBar)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val density = activity.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(24))
        }
        fun addTitle(text: String, size: Float = 18f) {
            root.addView(TextView(activity).apply {
                this.text = text
                textSize = size
                setTypeface(typeface, Typeface.BOLD)
                setPadding(0, dp(14), 0, dp(6))
            })
        }
        fun addBody(text: String): TextView {
            val view = TextView(activity).apply {
                this.text = text
                textSize = 14f
                setPadding(0, dp(2), 0, dp(2))
            }
            root.addView(view)
            return view
        }

        addTitle("QQ Module SDK 调试", 22f)
        val runtime = DemoModuleRuntime
        val env = runtime.env
        val engine = runtime.engine
        addBody(
            if (env == null) {
                "状态：SDK 未就绪（Bootstrap 回调尚未执行）"
            } else {
                "宿主：${env.hostProfile.hostType} ${env.hostProfile.version.versionName} " +
                    "(${env.hostProfile.version.versionCode})\n进程：${env.processName} [${env.processRole}]\n" +
                    "Android API：${env.hostProfile.androidApiLevel}｜能力：" +
                    env.hostProfile.capabilities.joinToString { it.name }.ifEmpty { "无" }
            },
        )
        engine?.let {
            addBody("框架：${it.info.kind} / ${it.info.name} ${it.info.version} (api ${it.info.apiLevel})")
        }

        val accountView = addBody("账号：读取中…")
        fun refreshAccount() {
            val result = runtime.qq?.account?.current()
            val text = when {
                result == null -> "不可用（QqServices 尚未初始化）"
                result.isSuccess -> result.getOrNull()?.let { info ->
                    "${info.uin}${info.nickname?.let { nickname -> "（$nickname）" } ?: ""}"
                } ?: "空"
                else -> "读取失败：${result.errorOrNull()?.message}"
            }
            accountView.text = "账号：$text"
        }
        refreshAccount()

        addTitle("功能与选项")
        val registry = runtime.featureRegistry
        val store = runtime.store
        if (registry == null || store == null) {
            addBody("FeatureRegistry / ConfigStore 尚未初始化")
        } else {
            for (feature in registry.all) {
                root.addView(featureRow(activity, store, feature, ::dp))
                if (feature.description.isNotBlank()) addBody("  ${feature.description}")
                for (option in feature.options) {
                    root.addView(optionRow(activity, store, option, ::dp))
                }
            }
            addBody("提示：功能开关仅持久化（已安装 Hook 不会卸载，下次启动生效）；选项修改实时读写。")
        }

        addTitle("服务调试（只读）")
        val groupsView = addBody("群列表：未读取")
        val buttons = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        buttons.addView(Button(activity).apply {
            text = "刷新账号"
            setOnClickListener { refreshAccount() }
        })
        buttons.addView(Button(activity).apply {
            text = "读取群列表"
            setOnClickListener {
                val result = runtime.qq?.groups?.groups()
                val text = when {
                    result == null -> "QqServices 尚未初始化"
                    result.isSuccess -> result.getOrNull()
                        ?.joinToString("\n") { "${it.groupUin} ${it.name}" }
                        ?.ifEmpty { "（空）" } ?: "（空）"
                    else -> "失败：${result.errorOrNull()?.code} ${result.errorOrNull()?.message}"
                }
                groupsView.text = "群列表：\n$text"
            }
        })
        root.addView(buttons)
        root.addView(Button(activity).apply {
            text = "关闭"
            setOnClickListener { dialog.dismiss() }
        })

        dialog.setContentView(ScrollView(activity).apply { addView(root) })
        dialog.show()
        dialog.window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
    }

    private fun featureRow(activity: Activity, store: ConfigStore, feature: Feature, dp: (Int) -> Int): View {
        if (feature.hidden) {
            return TextView(activity).apply {
                text = "${feature.name}  [${feature.key}]（基础设施任务，始终运行）"
                textSize = 15f
                setPadding(0, dp(8), 0, 0)
            }
        }
        return Switch(activity).apply {
            text = "${feature.name}  [${feature.key}]"
            textSize = 15f
            isChecked = store.getBoolean(feature.key, feature.defaultEnabled)
            setOnCheckedChangeListener { _, checked -> store.putBoolean(feature.key, checked) }
        }
    }

    private fun optionRow(activity: Activity, store: ConfigStore, option: OptionDescriptor, dp: (Int) -> Int): View {
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), 0, dp(4))
        }
        container.addView(TextView(activity).apply {
            text = "${option.name.ifBlank { option.settingKey }}  (${option.fullKey})"
            textSize = 13f
        })
        when (option.kind) {
            OptionKind.BOOLEAN -> {
                val default = option.defaultValue as? Boolean ?: false
                container.addView(Switch(activity).apply {
                    isChecked = store.getBoolean(option.fullKey, default)
                    setOnCheckedChangeListener { _, checked -> store.putBoolean(option.fullKey, checked) }
                })
            }
            OptionKind.INT_CHOICE -> {
                val default = option.defaultValue as? Int ?: 0
                val spinner = Spinner(activity)
                val adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_item, option.choices)
                adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                spinner.adapter = adapter
                val current = store.getInt(option.fullKey, default)
                    .coerceIn(0, (option.choices.size - 1).coerceAtLeast(0))
                spinner.setSelection(current)
                spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                        store.putInt(option.fullKey, position)
                    }

                    override fun onNothingSelected(parent: AdapterView<*>?) = Unit
                }
                container.addView(spinner)
            }
            OptionKind.INT -> {
                val default = option.defaultValue as? Int ?: 0
                container.addView(EditText(activity).apply {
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
                })
            }
            OptionKind.STRING -> {
                val default = option.defaultValue as? String ?: ""
                container.addView(EditText(activity).apply {
                    setText(store.getString(option.fullKey, default) ?: default)
                    addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                        override fun afterTextChanged(s: Editable?) {
                            store.putString(option.fullKey, s?.toString().orEmpty())
                        }
                    })
                })
            }
        }
        return container
    }

    private fun Context.findActivity(): Activity? {
        var current: Context? = this
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return current as? Activity
    }
}
