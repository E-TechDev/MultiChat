package com.jayb.multichat

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.text.method.DigitsKeyListener
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.*
import android.widget.*
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.util.UUID

class MainActivity : Activity() {
    private data class Account(val id: String, var name: String, val web: WebView)

    private val accounts = mutableListOf<Account>()
    private lateinit var pages: FrameLayout
    private lateinit var homeView: ScrollView
    private lateinit var homeCards: GridLayout
    private lateinit var settingsView: ScrollView
    private lateinit var settingsCards: LinearLayout
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var lockUnlocked = false
    private var lockPromptVisible = false
    private val prefs by lazy { getSharedPreferences("app", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applySecureScreenSetting()

        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            setContentView(TextView(this).apply {
                text = "Update 'Android System WebView' in the Play Store, then reopen."
                setPadding(40, 120, 40, 40)
            })
            return
        }

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(24, 24, 24, 12)
        }
        val homeButton = Button(this).apply {
            text = ""
            setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_home, 0, 0, 0)
            contentDescription = "Home"
            setOnClickListener { showHome() }
        }
        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }
        val settingsButton = Button(this).apply {
            text = ""
            setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_settings, 0, 0, 0)
            contentDescription = "Settings"
            setOnClickListener { showSettings() }
        }
        header.addView(homeButton)
        header.addView(spacer)
        header.addView(settingsButton)
        root.addView(header)
        pages = FrameLayout(this)
        root.addView(pages, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)

        homeCards = GridLayout(this).apply {
            columnCount = 3
            setPadding(32, 32, 32, 32)
        }
        homeView = ScrollView(this).apply { addView(homeCards) }
        pages.addView(homeView)

        settingsCards = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 32, 32, 32)
        }
        settingsView = ScrollView(this).apply { addView(settingsCards) }
        pages.addView(settingsView)
        settingsView.visibility = View.GONE

        val savedIds = prefs.getString("account_ids", null)
            ?.split(',')
            ?.filter { it.isNotBlank() }
        val ids = savedIds ?: List(prefs.getInt("count", 2)) { "account$it" }
        ids.forEachIndexed { index, id -> addAccount(id, prefs.getString("name_$id", "Account ${index + 1}")!!) }
        persistAccounts()
        refreshHome()
        refreshSettings()
        showHome()
        applyInterfaceTheme()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun addAccount(id: String, name: String) {
        val web = WebView(this)
        // Separate profile = separate login. Must be set before loading anything.
        WebViewCompat.setProfile(web, id)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            applyDesktopUserAgent(this)
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                if (r.url.host == "web.whatsapp.com") return false
                try { startActivity(Intent(Intent.ACTION_VIEW, r.url)) } catch (_: Exception) {}
                return true
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(v: WebView, cb: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = cb
                return try { startActivityForResult(p.createIntent(), 1); true }
                catch (_: Exception) { fileCallback = null; false }
            }
            // Microphone only, and only for WhatsApp, for voice notes
            override fun onPermissionRequest(request: PermissionRequest) {
                val audio = PermissionRequest.RESOURCE_AUDIO_CAPTURE
                if (request.origin.host != "web.whatsapp.com" || audio !in request.resources) return request.deny()
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                    request.grant(arrayOf(audio))
                else {
                    request.deny()
                    requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 2)
                }
            }
        }
        web.loadUrl("https://web.whatsapp.com")
        accounts.add(Account(id, name, web))
        pages.addView(web)
        web.visibility = View.GONE
    }

    private fun createAccount() {
        val id = "account_${UUID.randomUUID()}"
        val name = "Account ${accounts.size + 1}"
        addAccount(id, name)
        persistAccounts()
        refreshHome()
        show(accounts.lastIndex)
    }

    private fun refreshHome() {
        homeCards.removeAllViews()
        val title = TextView(this).apply {
            text = "Accounts"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, 24)
        }
        val titleParams = GridLayout.LayoutParams(
            GridLayout.spec(0, 1, 1f),
            GridLayout.spec(0, 3, 1f)
        )
        titleParams.width = GridLayout.LayoutParams.MATCH_PARENT
        titleParams.bottomMargin = dp(20)
        homeCards.addView(title, titleParams)

        val tileSize = (resources.displayMetrics.widthPixels - dp(64)) / 3
        accounts.forEachIndexed { index, account ->
            homeCards.addView(accountTile(
                name = account.name,
                icon = R.drawable.ic_account,
                tileSize = tileSize,
                onClick = { show(index) }
            ),
                homeTileParams(index + 1, tileSize)
            )
            homeCards.getChildAt(homeCards.childCount - 1).setOnLongClickListener {
                showAccountOptions(index)
                true
            }
        }

        val addIndex = accounts.size + 1
        homeCards.addView(accountTile(
            name = "",
            icon = R.drawable.ic_add,
            tileSize = tileSize,
            contentDescription = "Add account",
            onClick = { createAccount() }
        ), homeTileParams(addIndex, tileSize))
    }

    private fun accountTile(
        name: String,
        icon: Int,
        tileSize: Int,
        contentDescription: String = name,
        onClick: () -> Unit,
        onLongPress: (() -> Boolean)? = null
    ): LinearLayout {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            setPadding(dp(8), dp(12), dp(8), dp(12))
            setBackgroundColor(Color.parseColor("#242424"))
            this.contentDescription = contentDescription
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
            if (onLongPress != null) {
                setOnLongClickListener { onLongPress() }
            }
        }
        tile.addView(ImageView(this).apply {
            setImageResource(icon)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
        })
        if (name.isNotEmpty()) {
            tile.addView(TextView(this).apply {
                text = name
                textSize = 13f
                maxLines = 2
                gravity = android.view.Gravity.CENTER
                setTypeface(null, Typeface.BOLD)
                setPadding(0, dp(10), 0, 0)
            })
        }
        return tile
    }

    private fun homeTileParams(
        index: Int,
        tileSize: Int
    ): GridLayout.LayoutParams {
        val row = 1 + (index - 1) / 3
        val column = (index - 1) % 3
        val params = GridLayout.LayoutParams(
            GridLayout.spec(row, 1f),
            GridLayout.spec(column, 1f)
        )
        params.width = tileSize
        params.height = tileSize
        params.setMargins(dp(4), dp(4), dp(4), dp(4))
        return params
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    private fun showAccountOptions(index: Int) {
        val account = accounts[index]
        val options = arrayOf("Edit account name", "Delete account")
        AlertDialog.Builder(this)
            .setTitle(account.name)
            .setItems(options) { _, selected ->
                if (selected == 0) editAccountName(index) else confirmDeleteAccount(index)
            }
            .show()
    }

    private fun editAccountName(index: Int) {
        val account = accounts[index]
        val input = EditText(this).apply {
            setText(account.name)
            setSelection(text.length)
            inputType = InputType.TYPE_CLASS_TEXT
            isSingleLine = true
        }
        AlertDialog.Builder(this)
            .setTitle("Edit account name")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    account.name = name
                    persistAccounts()
                    refreshHome()
                    show(index)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmDeleteAccount(index: Int) {
        val account = accounts[index]
        AlertDialog.Builder(this)
            .setTitle("Delete account?")
            .setMessage("Remove ${account.name} and its session from this app?")
            .setPositiveButton("Delete") { _, _ -> deleteAccount(index) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun deleteAccount(index: Int) {
        val account = accounts[index]
        pages.removeView(account.web)
        account.web.destroy()
        prefs.edit().remove("name_${account.id}").apply()
        accounts.removeAt(index)
        persistAccounts()
        refreshHome()
        if (accounts.isEmpty()) showHome()
        else show(index.coerceAtMost(accounts.lastIndex))
    }

    private fun persistAccounts() {
        val editor = prefs.edit()
        editor.putString("account_ids", accounts.joinToString(",") { it.id })
        editor.putInt("count", accounts.size)
        accounts.forEach { editor.putString("name_${it.id}", it.name) }
        editor.apply()
    }

    private fun showHome() {
        settingsView.visibility = View.GONE
        homeView.visibility = View.VISIBLE
        accounts.forEach { it.web.visibility = View.GONE }
        refreshHome()
    }

    private fun showSettings() {
        homeView.visibility = View.GONE
        settingsView.visibility = View.VISIBLE
        accounts.forEach { it.web.visibility = View.GONE }
        refreshSettings()
    }

    private fun show(index: Int) {
        if (lockPromptVisible) return
        if (prefs.getString("app_pin", null)?.isNotEmpty() == true && !lockUnlocked) {
            showAppLockPrompt()
            return
        }
        homeView.visibility = View.GONE
        settingsView.visibility = View.GONE
        accounts.forEachIndexed { i, account ->
            account.web.visibility = if (i == index) View.VISIBLE else View.GONE
        }
    }

    private fun refreshSettings() {
        settingsCards.removeAllViews()
        settingsCards.addView(TextView(this).apply {
            text = "Privacy"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, 24)
        })
        settingsCards.addView(settingSwitch(
            "App lock",
            "Require a PIN whenever the app opens.",
            prefs.getString("app_pin", null)?.isNotEmpty() == true
        ) { enabled ->
            if (enabled) setOrChangePin() else {
                prefs.edit().remove("app_pin").apply()
                lockUnlocked = true
                refreshSettings()
            }
        })
        settingsCards.addView(settingSwitch(
            "Block screenshots",
            "Hide app content in recent apps and block captures.",
            prefs.getBoolean("secure_screen", true)
        ) { enabled ->
            prefs.edit().putBoolean("secure_screen", enabled).apply()
            applySecureScreenSetting()
            refreshSettings()
        })

        settingsCards.addView(TextView(this).apply {
            text = "Notifications"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 48, 0, 24)
        })
        settingsCards.addView(settingSwitch(
            "Chat notifications",
            "Allow WhatsApp Web notification prompts and Android notifications.",
            prefs.getBoolean("chat_notifications", true)
        ) { enabled ->
            prefs.edit().putBoolean("chat_notifications", enabled).apply()
            if (enabled && Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 3)
            }
            refreshSettings()
        })

        settingsCards.addView(TextView(this).apply {
            text = "Display"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 48, 0, 24)
        })
        settingsCards.addView(settingSwitch(
            "Desktop mode",
            "Use a desktop browser layout for WhatsApp Web.",
            prefs.getBoolean("desktop_mode", true)
        ) { enabled ->
            prefs.edit().putBoolean("desktop_mode", enabled).apply()
            accounts.forEach { applyDesktopUserAgent(it.web.settings) }
            refreshSettings()
        })
        settingsCards.addView(settingSwitch(
            "Dark interface",
            "Use a dark background for the app interface.",
            prefs.getBoolean("dark_interface", false)
        ) { enabled ->
            prefs.edit().putBoolean("dark_interface", enabled).apply()
            applyInterfaceTheme()
            refreshSettings()
        })
    }

    private fun settingSwitch(title: String, description: String, checked: Boolean, onChanged: (Boolean) -> Unit): LinearLayout {
        val switch = Switch(this).apply { isChecked = checked }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(24, 24, 24, 24)
            setBackgroundColor(Color.parseColor("#1A000000"))
        }
        val copy = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        copy.addView(TextView(this).apply {
            text = title
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
        })
        copy.addView(TextView(this).apply {
            text = description
            textSize = 13f
            setPadding(0, 8, 16, 0)
        })
        switch.setOnCheckedChangeListener { _, isChecked -> onChanged(isChecked) }
        row.addView(copy)
        row.addView(switch)
        return row
    }

    private fun setOrChangePin() {
        val (container, input) = createPinInput("Enter 4 or more digits")
        AlertDialog.Builder(this)
            .setTitle("Set app PIN")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val pin = input.text.toString()
                if (pin.length >= 4) {
                    prefs.edit().putString("app_pin", pin).apply()
                    lockUnlocked = true
                    refreshSettings()
                } else {
                    Toast.makeText(this, "PIN must be at least 4 digits", Toast.LENGTH_SHORT).show()
                    refreshSettings()
                }
            }
            .setNegativeButton("Cancel") { _, _ -> refreshSettings() }
            .show()
    }

    private fun showAppLockPrompt() {
        if (lockPromptVisible) return
        val pin = prefs.getString("app_pin", null) ?: return
        lockPromptVisible = true
        val (container, input) = createPinInput("PIN")
        AlertDialog.Builder(this)
            .setTitle("Unlock MultiChat")
            .setView(container)
            .setCancelable(false)
            .setPositiveButton("Unlock") { _, _ ->
                lockPromptVisible = false
                if (input.text.toString() == pin) {
                    lockUnlocked = true
                    showHome()
                } else {
                    Toast.makeText(this, "Incorrect PIN", Toast.LENGTH_SHORT).show()
                    showAppLockPrompt()
                }
            }
            .show()
    }

    private fun createPinInput(hint: String): Pair<LinearLayout, EditText> {
        val input = EditText(this).apply {
            this.hint = hint
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            keyListener = DigitsKeyListener.getInstance("0123456789")
            transformationMethod = PasswordTransformationMethod.getInstance()
            isSingleLine = true
        }
        val showPin = CheckBox(this).apply {
            text = "Show PIN"
            setOnCheckedChangeListener { _, checked ->
                input.transformationMethod = if (checked) {
                    HideReturnsTransformationMethod.getInstance()
                } else {
                    PasswordTransformationMethod.getInstance()
                }
                input.setSelection(input.text.length)
            }
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(16), dp(24), dp(8))
            addView(input)
            addView(showPin)
        }
        return container to input
    }

    private fun applySecureScreenSetting() {
        if (prefs.getBoolean("secure_screen", true)) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun applyInterfaceTheme() {
        val dark = prefs.getBoolean("dark_interface", false)
        val background = if (dark) Color.parseColor("#121212") else Color.parseColor("#F5F5F5")
        val text = if (dark) Color.WHITE else Color.BLACK
        findViewById<View>(android.R.id.content).setBackgroundColor(background)
        setTextColors(findViewById(android.R.id.content), text)
    }

    private fun setTextColors(view: View, color: Int) {
        if (view is TextView) view.setTextColor(color)
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) setTextColors(view.getChildAt(i), color)
        }
    }

    private fun applyDesktopUserAgent(settings: WebSettings) {
        val desktop = prefs.getBoolean("desktop_mode", true)
        if (!desktop) {
            settings.userAgentString = null
            return
        }
        val chrome = Regex("Chrome/[\\d.]+").find(settings.userAgentString)?.value ?: "Chrome/120.0.0.0"
        settings.userAgentString =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) $chrome Safari/537.36"
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (homeView.visibility == View.VISIBLE) {
            super.onBackPressed()
        } else {
            showHome()
        }
    }

    override fun onStart() {
        super.onStart()
        val pin = prefs.getString("app_pin", null)
        if (!pin.isNullOrEmpty() && !lockUnlocked) showAppLockPrompt()
    }

    override fun onStop() {
        lockUnlocked = false
        super.onStop()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == 1) {
            fileCallback?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data))
            fileCallback = null
        }
    }
}
