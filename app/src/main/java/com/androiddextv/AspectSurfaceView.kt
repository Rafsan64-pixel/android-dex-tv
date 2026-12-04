package com.androiddextv

import android.content.Context
import android.view.SurfaceView

class AspectSurfaceView(context: Context) : SurfaceView(context) {
    private var videoW = 0
    private var videoH = 0

    fun setVideoSize(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        if (w == videoW && h == videoH) return
        videoW = w
        videoH = h
        requestLayout()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val maxW = MeasureSpec.getSize(widthMeasureSpec)
        val maxH = MeasureSpec.getSize(heightMeasureSpec)
        if (videoW == 0 || videoH == 0) {
            setMeasuredDimension(maxW, maxH)
            return
        }
        val scale = minOf(maxW.toFloat() / videoW, maxH.toFloat() / videoH)
        setMeasuredDimension((videoW * scale).toInt(), (videoH * scale).toInt())
    }
}
