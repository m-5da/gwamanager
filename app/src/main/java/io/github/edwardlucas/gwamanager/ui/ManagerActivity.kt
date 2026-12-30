package io.github.edwardlucas.gwamanager.ui

import android.app.ActivityManager
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.content.res.AppCompatResources
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import io.github.edwardlucas.gwamanager.GwaManagerApplication
import io.github.edwardlucas.gwamanager.R
import io.github.edwardlucas.gwamanager.data.ImportedWebExtension
import io.github.edwardlucas.gwamanager.data.InvalidWebExtensionException
import io.github.edwardlucas.gwamanager.data.SharedLinkParser
import io.github.edwardlucas.gwamanager.data.SharedWebAppDraft
import io.github.edwardlucas.gwamanager.data.StoredWebExtension
import io.github.edwardlucas.gwamanager.data.UserAgentMode
import io.github.edwardlucas.gwamanager.data.WebAppConfig
import io.github.edwardlucas.gwamanager.data.WebAppUrlValidator
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.WebExtension
import java.io.IOException
import java.util.UUID

class ManagerActivity : AppCompatActivity() {
    private val app: GwaManagerApplication
        get() = application as GwaManagerApplication

    private lateinit var webAppList: LinearLayout
    private lateinit var webAppCountBadge: TextView
    private lateinit var extensionList: LinearLayout
    private lateinit var extensionCountBadge: TextView
    private lateinit var addWebAppFab: ExtendedFloatingActionButton

    private val extensionPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let(::importExtension)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyTaskIdentity()
        setContentView(createContentView())
        renderWebApps()
        renderExtensions()
        handleShareIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (::webAppList.isInitialized) {
            renderWebApps()
            renderExtensions()
        }
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND || intent.type != "text/plain") {
            return
        }
        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
        val sharedSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
        intent.action = Intent.ACTION_MAIN
        val draft = SharedLinkParser.parse(sharedText, sharedSubject)
        if (draft == null) {
            Toast.makeText(this, R.string.share_link_invalid, Toast.LENGTH_LONG).show()
            return
        }
        showEditor(existing = null, draft = draft)
    }

    private fun createContentView(): View {
        val surfaceColor = color(com.google.android.material.R.attr.colorSurface)
        val coordinator = CoordinatorLayout(this).apply {
            setBackgroundColor(surfaceColor)
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(surfaceColor)
        }

        val toolbar = MaterialToolbar(this).apply {
            title = getString(R.string.manager_title)
            setTitleTextColor(color(com.google.android.material.R.attr.colorOnSurface))
            setBackgroundColor(surfaceColor)
            elevation = dp(1).toFloat()
            val settingsItem = menu.add(R.string.settings_title)
            settingsItem.icon = AppCompatResources.getDrawable(this@ManagerActivity, R.drawable.ic_settings)
            settingsItem.setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS)
            setOnMenuItemClickListener { item ->
                if (item.title == getString(R.string.settings_title)) {
                    showSettingsDialog()
                    true
                } else {
                    false
                }
            }
        }
        container.addView(
            toolbar,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dimension(R.dimen.toolbar_height)
            )
        )

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(104))
        }

        // WebApps Section (Primary)
        val webAppHeader = createSectionHeader(
            titleResId = R.string.web_apps_title,
            descriptionResId = R.string.web_apps_description
        ) { badge ->
            webAppCountBadge = badge
        }
        content.addView(webAppHeader)

        webAppList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        content.addView(
            webAppList,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        // Divider spacing
        content.addView(View(this), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(24)))

        // Extensions Section
        val extensionHeader = createSectionHeader(
            titleResId = R.string.extensions_title,
            descriptionResId = R.string.extensions_description
        ) { badge ->
            extensionCountBadge = badge
        }
        content.addView(extensionHeader)

        val extensionActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        extensionActions.addView(
            createTonalButton(R.string.add_extension) {
                extensionPicker.launch(EXTENSION_MIME_TYPES)
            },
            actionButtonLayoutParams()
        )
        extensionActions.addView(
            createOutlinedButton(R.string.browse_amo_extensions) {
                startActivity(ExtensionStoreActivity.createIntent(this@ManagerActivity))
            },
            actionButtonLayoutParams().apply {
                marginStart = dp(8)
            }
        )
        content.addView(
            extensionActions,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(12)
            }
        )

        extensionList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        content.addView(
            extensionList,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        // Footer License Button
        content.addView(
            MaterialButton(
                this,
                null,
                com.google.android.material.R.attr.borderlessButtonStyle
            ).apply {
                text = getString(R.string.open_source_licenses)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(color(com.google.android.material.R.attr.colorOnSurfaceVariant))
                setOnClickListener { openLicenseLink() }
            },
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(16)
            }
        )

        val scrollView = ScrollView(this).apply {
            clipToPadding = false
            addView(
                content,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
        container.addView(
            scrollView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        coordinator.addView(
            container,
            CoordinatorLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        addWebAppFab = ExtendedFloatingActionButton(this).apply {
            text = getString(R.string.add_web_app)
            icon = AppCompatResources.getDrawable(this@ManagerActivity, R.drawable.ic_add)
            setOnClickListener { showEditor(existing = null) }
        }
        coordinator.addView(
            addWebAppFab,
            CoordinatorLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.BOTTOM or Gravity.END
                setMargins(dp(20), dp(20), dp(20), dp(20))
            }
        )

        ViewCompat.setOnApplyWindowInsetsListener(coordinator) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            toolbar.setPadding(0, systemBars.top, 0, 0)
            toolbar.layoutParams = (toolbar.layoutParams as LinearLayout.LayoutParams).apply {
                height = dimension(R.dimen.toolbar_height) + systemBars.top
            }
            content.setPadding(dp(20), dp(16), dp(20), dp(104) + systemBars.bottom)
            addWebAppFab.layoutParams = (addWebAppFab.layoutParams as CoordinatorLayout.LayoutParams).apply {
                bottomMargin = dp(20) + systemBars.bottom
            }
            insets
        }
        ViewCompat.requestApplyInsets(coordinator)
        return coordinator
    }

    private fun renderWebApps() {
        webAppList.removeAllViews()
        val configs = app.webAppRepository.getAll()
        webAppCountBadge.text = getString(R.string.web_app_count, configs.size)
        if (configs.isEmpty()) {
            webAppList.addView(createEmptyCard(R.string.empty_web_apps))
            return
        }
        configs.forEach { config ->
            webAppList.addView(createWebAppItem(config))
        }
    }

    private fun createWebAppItem(config: WebAppConfig): View {
        val item = createCard().apply {
            setOnClickListener { openWebApp(config) }
        }
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(12))
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val iconContainer = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                setColor(color(com.google.android.material.R.attr.colorPrimaryContainer))
                cornerRadius = dp(12).toFloat()
            }
            clipToOutline = true
        }
        val fallbackLetter = TextView(this).apply {
            text = config.name.firstOrNull()?.uppercase() ?: "W"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(color(com.google.android.material.R.attr.colorOnPrimaryContainer))
        }
        val iconView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
        }
        iconContainer.addView(
            fallbackLetter,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        iconContainer.addView(
            iconView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        iconView.tag = config.id
        app.webAppShortcutManager.requestIcon(config) { bitmap ->
            if (bitmap != null && !isDestroyed && iconView.tag == config.id) {
                iconView.setImageBitmap(bitmap)
                iconView.visibility = View.VISIBLE
                fallbackLetter.visibility = View.GONE
            }
        }
        headerRow.addView(
            iconContainer,
            LinearLayout.LayoutParams(dp(44), dp(44)).apply {
                marginEnd = dp(14)
            }
        )

        val metaColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        metaColumn.addView(
            TextView(this).apply {
                text = config.name
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(color(com.google.android.material.R.attr.colorOnSurface))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
        )
        metaColumn.addView(
            TextView(this).apply {
                text = config.url
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(color(com.google.android.material.R.attr.colorOnSurfaceVariant))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(2)
            }
        )
        val modeChip = TextView(this).apply {
            text = userAgentModeLabel(config.userAgentMode)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(color(com.google.android.material.R.attr.colorOnSecondaryContainer))
            setPadding(dp(8), dp(2), dp(8), dp(2))
            background = GradientDrawable().apply {
                setColor(color(com.google.android.material.R.attr.colorSecondaryContainer))
                cornerRadius = dp(8).toFloat()
            }
        }
        metaColumn.addView(
            modeChip,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
            }
        )
        headerRow.addView(
            metaColumn,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        outer.addView(headerRow)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        val launcherSupported = app.webAppShortcutManager.supportsPinnedShortcuts()
        val launcherPinned = app.webAppShortcutManager.isPinned(config.id)
        val launcherButton = createCompactTextButton(
            when {
                !launcherSupported -> R.string.launcher_add_not_supported
                launcherPinned -> R.string.launcher_added
                else -> R.string.add_to_launcher
            }
        ) {
            if (app.webAppShortcutManager.requestPinnedShortcut(config)) {
                Toast.makeText(this@ManagerActivity, R.string.launcher_add_requested, Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(
                    this@ManagerActivity,
                    if (app.webAppShortcutManager.supportsPinnedShortcuts()) {
                        R.string.launcher_add_failed
                    } else {
                        R.string.launcher_add_not_supported
                    },
                    Toast.LENGTH_LONG
                ).show()
            }
            renderWebApps()
        }.apply {
            isEnabled = launcherSupported && !launcherPinned
        }
        actions.addView(launcherButton)
        actions.addView(createCompactTextButton(R.string.edit) { showEditor(config) })
        actions.addView(
            createCompactTextButton(R.string.delete) { confirmDelete(config) }.apply {
                setTextColor(color(androidx.appcompat.R.attr.colorError))
            }
        )
        outer.addView(
            actions,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
            }
        )

        item.addView(outer)
        return item.apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(12)
            }
        }
    }

    private fun renderExtensions() {
        extensionList.removeAllViews()
        val extensions = app.webExtensionRepository.getAll()
        extensionCountBadge.text = getString(R.string.extension_count, extensions.size)
        if (extensions.isEmpty()) {
            extensionList.addView(createEmptyCard(R.string.empty_extensions))
            return
        }
        extensions.forEach { extension ->
            extensionList.addView(createExtensionItem(extension))
        }
    }

    private fun createExtensionItem(extension: StoredWebExtension): View {
        val item = createCard().apply {
            isClickable = false
            isFocusable = false
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(12), dp(14))
        }
        val info = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        info.addView(
            TextView(this).apply {
                text = extension.name
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(color(com.google.android.material.R.attr.colorOnSurface))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
        )
        info.addView(
            TextView(this).apply {
                text = getString(R.string.extension_version, extension.version)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(color(com.google.android.material.R.attr.colorOnSurfaceVariant))
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(2)
            }
        )
        row.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(
            createCompactTextButton(R.string.delete) { confirmRemoveExtension(extension) }.apply {
                setTextColor(color(androidx.appcompat.R.attr.colorError))
            }
        )
        item.addView(row)
        return item.apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }
    }

    private fun createSectionHeader(
        titleResId: Int,
        descriptionResId: Int,
        onBadgeCreated: (TextView) -> Unit
    ): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val titleRow = LinearLayout(this@ManagerActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            titleRow.addView(
                TextView(this@ManagerActivity).apply {
                    text = getString(titleResId)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(color(com.google.android.material.R.attr.colorOnSurface))
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            val badge = TextView(this@ManagerActivity).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(color(com.google.android.material.R.attr.colorOnSurfaceVariant))
                setPadding(dp(10), dp(3), dp(10), dp(3))
                background = GradientDrawable().apply {
                    setColor(color(com.google.android.material.R.attr.colorSurfaceVariant))
                    cornerRadius = dp(12).toFloat()
                }
            }
            onBadgeCreated(badge)
            titleRow.addView(badge)
            addView(titleRow)
            addView(
                TextView(this@ManagerActivity).apply {
                    text = getString(descriptionResId)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setTextColor(color(com.google.android.material.R.attr.colorOnSurfaceVariant))
                    setPadding(0, dp(4), 0, dp(12))
                }
            )
        }
    }

    private fun createEmptyCard(textResId: Int): View {
        return createCard().apply {
            isClickable = false
            isFocusable = false
            addView(
                TextView(this@ManagerActivity).apply {
                    text = getString(textResId)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    gravity = Gravity.CENTER
                    setTextColor(color(com.google.android.material.R.attr.colorOnSurfaceVariant))
                    setPadding(dp(20), dp(24), dp(20), dp(24))
                }
            )
        }
    }

    private fun createCard(): MaterialCardView {
        return MaterialCardView(this).apply {
            setCardBackgroundColor(color(com.google.android.material.R.attr.colorSurfaceContainerLow))
            strokeColor = color(com.google.android.material.R.attr.colorOutlineVariant)
            strokeWidth = dp(1)
            radius = dp(18).toFloat()
            cardElevation = 0f
            isClickable = true
            isFocusable = true
        }
    }

    private fun createTonalButton(textResId: Int, onClick: () -> Unit): MaterialButton {
        return MaterialButton(this).apply {
            text = getString(textResId)
            backgroundTintList = android.content.res.ColorStateList.valueOf(
                color(com.google.android.material.R.attr.colorSecondaryContainer)
            )
            setTextColor(color(com.google.android.material.R.attr.colorOnSecondaryContainer))
            elevation = 0f
            setOnClickListener { onClick() }
        }
    }

    private fun createOutlinedButton(textResId: Int, onClick: () -> Unit): MaterialButton {
        return MaterialButton(
            this,
            null,
            com.google.android.material.R.attr.materialButtonOutlinedStyle
        ).apply {
            text = getString(textResId)
            setOnClickListener { onClick() }
        }
    }

    private fun createCompactTextButton(textResId: Int, onClick: () -> Unit): MaterialButton {
        return MaterialButton(
            this,
            null,
            com.google.android.material.R.attr.borderlessButtonStyle
        ).apply {
            text = getString(textResId)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(10), dp(4), dp(10), dp(4))
            setOnClickListener { onClick() }
        }
    }

    private fun actionButtonLayoutParams(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    }

    private fun showSettingsDialog() {
        val currentDefault = app.appPreferences.getDefaultUserAgentMode()
        val modes = listOf(UserAgentMode.AUTO, UserAgentMode.MOBILE, UserAgentMode.DESKTOP)
        val labels = modes.map(::userAgentModeLabel).toTypedArray()
        var selectedIndex = modes.indexOf(currentDefault).coerceAtLeast(0)

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        container.addView(
            TextView(this).apply {
                text = getString(R.string.default_user_agent_description)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(color(com.google.android.material.R.attr.colorOnSurfaceVariant))
                setPadding(0, 0, 0, dp(8))
            }
        )
        val radioGroup = RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
        }
        val buttons = labels.mapIndexed { index, label ->
            RadioButton(this).apply {
                id = View.generateViewId()
                text = label
                isChecked = index == selectedIndex
                setOnClickListener { selectedIndex = index }
            }.also(radioGroup::addView)
        }
        radioGroup.check(buttons[selectedIndex].id)
        container.addView(radioGroup)

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.settings_title)
            .setView(container)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save) { _, _ ->
                app.appPreferences.setDefaultUserAgentMode(modes[selectedIndex])
                Toast.makeText(this, R.string.settings_saved, Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun showEditor(existing: WebAppConfig?, draft: SharedWebAppDraft? = null) {
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val nameInput = EditText(this).apply {
            hint = getString(R.string.web_app_name)
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setText(existing?.name ?: draft?.suggestedName.orEmpty())
        }
        val urlInput = EditText(this).apply {
            hint = getString(R.string.web_app_url)
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setText(existing?.url ?: draft?.url.orEmpty())
        }
        form.addView(nameInput)
        form.addView(urlInput)

        val modeLabel = TextView(this).apply {
            text = getString(R.string.user_agent_mode)
            setTextColor(color(com.google.android.material.R.attr.colorOnSurfaceVariant))
            setPadding(0, dp(14), 0, dp(4))
        }
        form.addView(modeLabel)

        val modeGroup = RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
        }
        val autoRadio = RadioButton(this).apply {
            id = View.generateViewId()
            text = getString(R.string.auto_user_agent)
        }
        val mobileRadio = RadioButton(this).apply {
            id = View.generateViewId()
            text = getString(R.string.mobile_user_agent)
        }
        val desktopRadio = RadioButton(this).apply {
            id = View.generateViewId()
            text = getString(R.string.desktop_user_agent)
        }
        modeGroup.addView(autoRadio)
        modeGroup.addView(mobileRadio)
        modeGroup.addView(desktopRadio)

        val initialMode = existing?.userAgentMode ?: app.appPreferences.getDefaultUserAgentMode()
        modeGroup.check(
            when (initialMode) {
                UserAgentMode.AUTO -> autoRadio.id
                UserAgentMode.MOBILE -> mobileRadio.id
                UserAgentMode.DESKTOP -> desktopRadio.id
            }
        )
        form.addView(modeGroup)

        val dialogTitle = when {
            existing != null -> R.string.edit_web_app
            draft != null -> R.string.share_create_title
            else -> R.string.add_web_app
        }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(dialogTitle)
            .setView(form)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = nameInput.text.toString().trim()
                if (name.isEmpty()) {
                    nameInput.error = getString(R.string.name_required)
                    return@setOnClickListener
                }

                val url = WebAppUrlValidator.validate(urlInput.text.toString())
                if (url == null) {
                    urlInput.error = getString(
                        if (urlInput.text.toString().trim().isEmpty()) {
                            R.string.url_required
                        } else {
                            R.string.url_invalid
                        }
                    )
                    return@setOnClickListener
                }

                val mode = when (modeGroup.checkedRadioButtonId) {
                    mobileRadio.id -> UserAgentMode.MOBILE
                    desktopRadio.id -> UserAgentMode.DESKTOP
                    else -> UserAgentMode.AUTO
                }
                val config = existing?.copy(
                    name = name,
                    url = url,
                    userAgentMode = mode
                ) ?: WebAppConfig(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    url = url,
                    userAgentMode = mode
                )
                if (!app.webAppRepository.save(config)) {
                    Toast.makeText(this, R.string.save_failed, Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                app.webAppShortcutManager.sync(app.webAppRepository.getAll())
                if (existing == null) {
                    app.webAppShortcutManager.requestPinnedShortcut(config)
                }
                dialog.dismiss()
                renderWebApps()
            }
        }
        dialog.show()
    }

    private fun importExtension(uri: Uri) {
        val imported = try {
            app.webExtensionRepository.importPackage(uri)
        } catch (exception: InvalidWebExtensionException) {
            Toast.makeText(this, R.string.extension_file_invalid, Toast.LENGTH_LONG).show()
            return
        } catch (exception: IOException) {
            Toast.makeText(this, R.string.extension_file_unavailable, Toast.LENGTH_LONG).show()
            return
        } catch (exception: SecurityException) {
            Toast.makeText(this, R.string.extension_file_unavailable, Toast.LENGTH_LONG).show()
            return
        }
        showExtensionConfirmation(imported)
    }

    private fun showExtensionConfirmation(imported: ImportedWebExtension) {
        val requestedPermissions = (imported.requiredPermissions + imported.requiredOrigins)
            .distinct()
        val permissionText = if (requestedPermissions.isEmpty()) {
            getString(R.string.extension_no_permissions)
        } else {
            requestedPermissions.joinToString(separator = "\n") { permission -> "- $permission" }
        }
        val message = getString(
            R.string.extension_install_message,
            imported.version,
            permissionText
        )
        MaterialAlertDialogBuilder(this)
            .setTitle(imported.name)
            .setMessage(message)
            .setNegativeButton(R.string.cancel) { _, _ ->
                app.webExtensionRepository.discard(imported)
            }
            .setPositiveButton(R.string.install_extension) { _, _ ->
                installExtension(imported)
            }
            .setOnCancelListener {
                app.webExtensionRepository.discard(imported)
            }
            .show()
    }

    private fun installExtension(imported: ImportedWebExtension) {
        val runtimePrompt: ((WebExtension, Array<String>, Array<String>, Array<String>) -> GeckoResult<WebExtension.PermissionPromptResponse>)? =
            if (imported.manifestId == null) {
                { _, _, _, _ ->
                    GeckoResult.fromValue(WebExtension.PermissionPromptResponse(true, false, false))
                }
            } else {
                null
            }
        app.webExtensionManager.install(imported, prompt = runtimePrompt) { result ->
            result.fold(
                onSuccess = {
                    renderExtensions()
                    Toast.makeText(this, R.string.extension_install_succeeded, Toast.LENGTH_SHORT).show()
                },
                onFailure = {
                    Toast.makeText(this, R.string.extension_install_failed, Toast.LENGTH_LONG).show()
                }
            )
        }
    }

    private fun confirmRemoveExtension(extension: StoredWebExtension) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.remove_extension_title)
            .setMessage(R.string.remove_extension_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.remove_extension) { _, _ ->
                app.webExtensionManager.uninstall(extension) { result ->
                    result.fold(
                        onSuccess = {
                            renderExtensions()
                            Toast.makeText(this, R.string.extension_removed, Toast.LENGTH_SHORT).show()
                        },
                        onFailure = {
                            Toast.makeText(this, R.string.extension_remove_failed, Toast.LENGTH_LONG).show()
                        }
                    )
                }
            }
            .show()
    }

    private fun confirmDelete(config: WebAppConfig) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.delete_web_app_title)
            .setMessage(R.string.delete_web_app_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                if (app.webAppRepository.delete(config.id)) {
                    app.sessionManager.close(config.id)
                    app.webAppShortcutManager.remove(config.id)
                    renderWebApps()
                } else {
                    Toast.makeText(this, R.string.delete_failed, Toast.LENGTH_LONG).show()
                }
            }
            .show()
    }

    private fun openWebApp(config: WebAppConfig) {
        startActivity(WebAppActivity.createIntent(this, config.id))
    }

    private fun openLicenseLink() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(MPL_LICENSE_URL)))
        } catch (exception: ActivityNotFoundException) {
            Toast.makeText(this, R.string.license_link_unavailable, Toast.LENGTH_LONG).show()
        } catch (exception: SecurityException) {
            Toast.makeText(this, R.string.license_link_unavailable, Toast.LENGTH_LONG).show()
        }
    }

    private fun applyTaskIdentity() {
        val icon = requireNotNull(AppCompatResources.getDrawable(this, R.mipmap.ic_launcher))
        val iconBitmap = Bitmap.createBitmap(
            MANAGER_TASK_ICON_SIZE,
            MANAGER_TASK_ICON_SIZE,
            Bitmap.Config.ARGB_8888
        )
        Canvas(iconBitmap).apply {
            icon.setBounds(0, 0, width, height)
            icon.draw(this)
        }
        setTaskDescription(
            ActivityManager.TaskDescription(
                getString(R.string.manager_title),
                iconBitmap
            )
        )
    }

    private fun userAgentModeLabel(mode: UserAgentMode): String {
        return getString(
            when (mode) {
                UserAgentMode.AUTO -> R.string.auto_user_agent
                UserAgentMode.MOBILE -> R.string.mobile_user_agent
                UserAgentMode.DESKTOP -> R.string.desktop_user_agent
            }
        )
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    private fun dimension(resourceId: Int): Int {
        return resources.getDimensionPixelSize(resourceId)
    }

    private fun color(attributeResId: Int): Int {
        return MaterialColors.getColor(this, attributeResId, 0)
    }

    private companion object {
        const val MANAGER_TASK_ICON_SIZE = 512
        const val MPL_LICENSE_URL = "https://www.mozilla.org/en-US/MPL/2.0/"
        val EXTENSION_MIME_TYPES = arrayOf(
            "application/x-xpinstall",
            "application/zip",
            "application/octet-stream"
        )
    }
}
