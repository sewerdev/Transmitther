package com.transmitther

import android.animation.ValueAnimator
import android.content.Context
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.google.android.material.dialog.MaterialAlertDialogBuilder

object Motion {
    fun reveal(view: View, distance: Float = 12f, delay: Long = 0L) {
        if (!ValueAnimator.areAnimatorsEnabled()) return
        view.alpha = 0f
        view.translationY = distance * view.resources.displayMetrics.density
        view.animate().alpha(1f).translationY(0f).setStartDelay(delay).setDuration(300)
            .setInterpolator(DecelerateInterpolator(1.6f)).start()
    }
}

class MotionDialogBuilder(context: Context) : MaterialAlertDialogBuilder(context) {
    override fun create(): androidx.appcompat.app.AlertDialog = super.create().also {
        it.window?.setWindowAnimations(R.style.Transmitther_DialogMotion)
    }
}
