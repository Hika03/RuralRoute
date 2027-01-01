package com.example.ruralroute.app.ui

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.constraintlayout.widget.ConstraintSet
import com.google.android.libraries.navigation.layoutcustomization.ActiveGuidanceUiState
import com.google.android.libraries.navigation.layoutcustomization.AutoHidingVerticalLayout
import com.google.android.libraries.navigation.layoutcustomization.NavigationLayoutDelegate
import com.google.android.libraries.navigation.layoutcustomization.NavigationReadyUiState
import com.google.android.libraries.navigation.layoutcustomization.NavigationUiButton.ButtonKnownType.COMPASS
import com.google.android.libraries.navigation.layoutcustomization.NavigationUiParent
import com.google.android.libraries.navigation.layoutcustomization.StyleValues.headerNominalHeightDp

/**
 * Layout personalizzato RuralRoute: indirizzo della fermata e scheda ETA Google
 * condividono un unico pannello scuro, senza una fascia separata sovrapposta alla mappa.
 */
class RuralRouteNavigationLayoutDelegate(
    private val destinationAddress: String
) : NavigationLayoutDelegate() {

    private val layoutId = View.generateViewId()
    private val buttonsContainerId = View.generateViewId()
    private val etaGroupId = View.generateViewId()

    private var layout: ConstraintLayout? = null
    private var buttonsContainer: AutoHidingVerticalLayout? = null
    private var etaGroup: LinearLayout? = null
    private var activeState: ActiveGuidanceUiState? = null
    private var readyConstraints: ConstraintSet? = null
    private var activeConstraints: ConstraintSet? = null
    private var promptConstraints: ConstraintSet? = null

    override fun onEnterNavigationReady(
        navigationUiParent: NavigationUiParent,
        newState: NavigationReadyUiState
    ) {
        val context = navigationUiParent.viewContext
        val root = layout ?: ConstraintLayout(context).also {
            it.id = layoutId
            it.layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            layout = it
        }

        removeFromParent(newState.viewport)
        root.addView(newState.viewport, ConstraintLayout.LayoutParams(0, 0))

        removeFromParent(newState.googleLogo)
        root.addView(newState.googleLogo, ConstraintLayout.LayoutParams(0, 0))

        val buttons = buttonsContainer ?: AutoHidingVerticalLayout(context).also {
            it.id = buttonsContainerId
            buttonsContainer = it
        }
        removeFromParent(buttons)
        root.addView(buttons, ConstraintLayout.LayoutParams(0, 0))
        newState.navigationReadyButtons.forEach { button ->
            removeFromParent(button.view)
            buttons.addView(button.view)
        }

        readyConstraints = ConstraintSet().apply {
            clone(root)
            connect(newState.viewport.id, ConstraintSet.START, ConstraintSet.PARENT_ID, ConstraintSet.START)
            connect(newState.viewport.id, ConstraintSet.TOP, ConstraintSet.PARENT_ID, ConstraintSet.TOP)
            connect(newState.viewport.id, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END)
            connect(newState.viewport.id, ConstraintSet.BOTTOM, ConstraintSet.PARENT_ID, ConstraintSet.BOTTOM)
            connect(newState.googleLogo.id, ConstraintSet.START, ConstraintSet.PARENT_ID, ConstraintSet.START)
            connect(newState.googleLogo.id, ConstraintSet.BOTTOM, ConstraintSet.PARENT_ID, ConstraintSet.BOTTOM)
            connect(buttonsContainerId, ConstraintSet.TOP, ConstraintSet.PARENT_ID, ConstraintSet.TOP)
            connect(buttonsContainerId, ConstraintSet.BOTTOM, ConstraintSet.PARENT_ID, ConstraintSet.BOTTOM)
            connect(buttonsContainerId, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END)
        }
        readyConstraints?.applyTo(root)
        navigationUiParent.removeNavigationLayout(root)
        navigationUiParent.setNavigationLayout(root)
    }

    override fun onLeaveNavigationReady(
        navigationUiParent: NavigationUiParent,
        oldState: NavigationReadyUiState
    ) {
        buttonsContainer?.removeAllViews()
        layout?.removeAllViews()
        layout?.let { navigationUiParent.removeNavigationLayout(it) }
    }

    override fun onEnterActiveGuidance(
        navigationUiParent: NavigationUiParent,
        oldState: NavigationReadyUiState,
        newState: ActiveGuidanceUiState
    ) {
        val context = navigationUiParent.viewContext
        val root = checkNotNull(layout)
        val buttons = checkNotNull(buttonsContainer)
        activeState = newState

        removeFromParent(newState.turnCard)
        root.addView(newState.turnCard, ConstraintLayout.LayoutParams(0, 0))

        val panel = LinearLayout(context).apply {
            id = etaGroupId
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
            background = GradientDrawable().apply {
                setColor(Color.BLACK)
                cornerRadius = dp(context, 18f).toFloat()
            }
            clipToOutline = true
            elevation = dp(context, 4f).toFloat()
        }

        val address = TextView(context).apply {
            text = destinationAddress.substringBefore(",").trim()
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(context, 18f), dp(context, 9f), dp(context, 18f), dp(context, 2f))
        }
        panel.addView(address, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        removeFromParent(newState.etaCard)
        panel.addView(newState.etaCard, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        etaGroup = panel
        root.addView(panel, ConstraintLayout.LayoutParams(0, 0))

        oldState.navigationReadyButtons.forEach { removeFromParent(it.view) }
        buttons.removeAllViews()
        newState.activeGuidanceButtons.forEach { button ->
            val params = AutoHidingVerticalLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            if (button.type == COMPASS) params.isHighPriority = true
            removeFromParent(button.view)
            buttons.addView(button.view, params)
        }

        activeConstraints = ConstraintSet().apply {
            clone(root)
            connect(newState.turnCard.id, ConstraintSet.TOP, ConstraintSet.PARENT_ID, ConstraintSet.TOP)
            connect(newState.turnCard.id, ConstraintSet.START, ConstraintSet.PARENT_ID, ConstraintSet.START)

            connect(newState.viewport.id, ConstraintSet.START, ConstraintSet.PARENT_ID, ConstraintSet.START)
            connect(newState.viewport.id, ConstraintSet.TOP, ConstraintSet.PARENT_ID, ConstraintSet.TOP)
            setMargin(newState.viewport.id, ConstraintSet.TOP, dp(context, headerNominalHeightDp().toFloat()))
            connect(newState.viewport.id, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END)
            connect(newState.viewport.id, ConstraintSet.BOTTOM, etaGroupId, ConstraintSet.TOP)

            connect(newState.googleLogo.id, ConstraintSet.START, ConstraintSet.PARENT_ID, ConstraintSet.START)
            connect(newState.googleLogo.id, ConstraintSet.BOTTOM, etaGroupId, ConstraintSet.TOP)

            connect(etaGroupId, ConstraintSet.START, ConstraintSet.PARENT_ID, ConstraintSet.START)
            connect(etaGroupId, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END)
            connect(etaGroupId, ConstraintSet.BOTTOM, ConstraintSet.PARENT_ID, ConstraintSet.BOTTOM)

            connect(buttonsContainerId, ConstraintSet.TOP, ConstraintSet.PARENT_ID, ConstraintSet.TOP)
            connect(buttonsContainerId, ConstraintSet.BOTTOM, etaGroupId, ConstraintSet.TOP)
            connect(buttonsContainerId, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END)
            setMargin(buttonsContainerId, ConstraintSet.TOP, dp(context, headerNominalHeightDp().toFloat()))
        }
        activeConstraints?.applyTo(root)
    }

    override fun onLeaveActiveGuidance(
        navigationUiParent: NavigationUiParent,
        oldState: ActiveGuidanceUiState,
        newState: NavigationReadyUiState
    ) {
        removeFromParent(oldState.etaCard)
        removeFromParent(oldState.turnCard)
        etaGroup?.let { layout?.removeView(it) }
        etaGroup = null
        activeState = null
        buttonsContainer?.removeAllViews()
        newState.navigationReadyButtons.forEach { button ->
            removeFromParent(button.view)
            buttonsContainer?.addView(button.view)
        }
        readyConstraints?.applyTo(layout)
    }

    override fun onShowPrompt(navigationUiParent: NavigationUiParent, newPrompt: View) {
        val root = layout ?: return
        removeFromParent(newPrompt)
        root.addView(newPrompt, ConstraintLayout.LayoutParams(0, 0))
        val state = activeState ?: return
        val context = navigationUiParent.viewContext
        promptConstraints = ConstraintSet().apply {
            clone(root)
            connect(state.viewport.id, ConstraintSet.START, ConstraintSet.PARENT_ID, ConstraintSet.START)
            connect(state.viewport.id, ConstraintSet.TOP, ConstraintSet.PARENT_ID, ConstraintSet.TOP)
            setMargin(state.viewport.id, ConstraintSet.TOP, dp(context, headerNominalHeightDp().toFloat()))
            connect(state.viewport.id, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END)
            connect(state.viewport.id, ConstraintSet.BOTTOM, newPrompt.id, ConstraintSet.TOP)
            connect(newPrompt.id, ConstraintSet.START, ConstraintSet.PARENT_ID, ConstraintSet.START)
            connect(newPrompt.id, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END)
            connect(newPrompt.id, ConstraintSet.BOTTOM, ConstraintSet.PARENT_ID, ConstraintSet.BOTTOM)
            connect(state.googleLogo.id, ConstraintSet.BOTTOM, newPrompt.id, ConstraintSet.TOP)
        }
        promptConstraints?.applyTo(root)
    }

    override fun onChangePrompt(
        navigationUiParent: NavigationUiParent,
        oldPrompt: View,
        newPrompt: View
    ) {
        layout?.removeView(oldPrompt)
        onShowPrompt(navigationUiParent, newPrompt)
    }

    override fun onHidePrompt(navigationUiParent: NavigationUiParent, oldPrompt: View) {
        layout?.removeView(oldPrompt)
        activeConstraints?.applyTo(layout)
    }

    private fun removeFromParent(view: View) {
        (view.parent as? ViewGroup)?.removeView(view)
    }

    private fun dp(context: android.content.Context, value: Float): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.resources.displayMetrics
        ).toInt()
}
