// Draws the full-screen blocking panel over whatever app is on screen.
// Input  is the app context and the message to show.
// Output is a window added to or removed from the screen.
// Built from plain Views rather than Compose, because an overlay window has no Activity to
// give Compose the lifecycle owners it needs.
package com.animeshdali.appbudget.service

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.animeshdali.appbudget.R
import com.animeshdali.appbudget.data.Prefs
import com.animeshdali.appbudget.ui.motion.RoosterMood
import com.animeshdali.appbudget.ui.motion.RoosterView

class BlockOverlay(private val context: Context) {

    private val windowManager: WindowManager? =
        context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager

    private var view: View? = null

    // Function that reports whether the overlay is on screen.
    val isShowing: Boolean get() = view != null

    // Function that reports whether the user has granted the draw-over-other-apps permission.
    // Without it the overlay cannot be added and the app cannot block anything.
    // Variables:
    // context is any context.
    // Returns true when the overlay may be drawn.
    companion object {
        fun hasOverlayPermission(context: Context): Boolean = Settings.canDrawOverlays(context)
    }

    // Function that puts the panel on screen, or updates its text if it is already there.
    // Variables:
    // headline is the large line, for example "Instagram is out of time".
    // detail is the smaller line underneath explaining when it comes back.
    fun show(headline: String, detail: String) {
        val wm = windowManager ?: return

        // Step 1: If it is already up, only the words need changing.
        val existing = view
        if (existing != null) {
            existing.findViewById<TextView>(ID_HEADLINE)?.text = headline
            existing.findViewById<TextView>(ID_DETAIL)?.text = detail
            return
        }

        // Step 2: Build the panel.
        val root = buildView(headline, detail)

        // Step 3: Add it as an overlay window. TYPE_APPLICATION_OVERLAY is the only type a
        // normal app may use from Android 8 onwards.
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            // Focusable, so the button and the back key work. Without focus the panel would
            // sit there with no way to dismiss it, which is how a blocker traps its user.
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            android.graphics.PixelFormat.OPAQUE,
        )
        params.gravity = Gravity.CENTER

        try {
            wm.addView(root, params)
            view = root
        } catch (e: WindowManager.BadTokenException) {
            // The permission was revoked between the check and the add. Nothing to do but
            // leave the screen alone; the service re-checks on its next tick.
            view = null
        }
    }

    // Function that takes the panel off screen. Safe to call when it is not showing.
    fun hide() {
        val wm = windowManager ?: return
        val existing = view ?: return
        try {
            wm.removeView(existing)
        } catch (e: IllegalArgumentException) {
            // Already gone, for instance because the window was torn down with the service.
        }
        view = null
    }

    // Function that builds the panel's views.
    // Variables:
    // headline is the large line.
    // detail is the smaller line.
    // Returns the root view.
    internal fun buildView(headline: String, detail: String): View {
        val density = context.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        // Step 1: Read the palette and the serif face the app's own screen uses, so the
        // panel the user sees most often looks like the rest of the product.
        val slate1 = ContextCompat.getColor(context, R.color.slate1)
        val chalk = ContextCompat.getColor(context, R.color.chalk)
        val mist = ContextCompat.getColor(context, R.color.mist)
        val ochre = ContextCompat.getColor(context, R.color.ochre)
        val onOchre = ContextCompat.getColor(context, R.color.on_ochre)
        val serif: Typeface? = ResourcesCompat.getFont(context, R.font.instrument_serif)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(slate1)
            setPadding(dp(32), dp(32), dp(32), dp(32))
            isFocusableInTouchMode = true
        }

        // The headline is the one place the serif appears, as on the app's own screen.
        val headlineView = TextView(context).apply {
            id = ID_HEADLINE
            text = headline
            setTextColor(chalk)
            if (serif != null) typeface = serif
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f)
            gravity = Gravity.CENTER
        }

        val detailView = TextView(context).apply {
            id = ID_DETAIL
            text = detail
            setTextColor(mist)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, dp(32))
        }

        // The one action on the panel, so it is the one thing with the accent on it.
        val homeButton = Button(context).apply {
            text = context.getString(R.string.blocked_go_home)
            setTextColor(onOchre)
            setAllCaps(false)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            minimumHeight = dp(48)
            setPadding(dp(32), 0, dp(32), 0)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(ochre)
            }
        }

        // The bird from the app's own screen, looking straight at whoever opened this. It can be
        // touched here as it can there.
        val screen = context.resources.displayMetrics.heightPixels
        val bird = RoosterView(context, RoosterMood.STARING, sounds = Prefs(context).soundsOn())
        root.addView(
            bird,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, minOf(dp(260), screen * 3 / 10)),
        )
        root.addView(View(context).apply { setBackgroundColor(ContextCompat.getColor(context, R.color.slate5)) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply { bottomMargin = dp(32) })
        root.addView(headlineView)
        root.addView(detailView)
        root.addView(homeButton)

        // The back key leaves the blocked app rather than dismissing the panel over it,
        // because dismissing it would hand the app straight back.
        root.setOnKeyListener { _, keyCode, keyEvent ->
            if (keyCode == KeyEvent.KEYCODE_BACK && keyEvent.action == KeyEvent.ACTION_UP) {
                goHome()
                true
            } else {
                false
            }
        }

        return root
    }

    // Function that sends the user to the home screen and takes the panel down.
    private fun goHome() {
        hide()
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }
}

private const val ID_HEADLINE = 0x7F001001
private const val ID_DETAIL = 0x7F001002
