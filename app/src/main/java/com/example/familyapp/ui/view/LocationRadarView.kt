package com.example.familyapp.ui.view

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import com.example.familyapp.model.Relative
import kotlin.math.*

class LocationRadarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var relatives: List<Relative> = emptyList()
    private var currentLat: Double = 0.0
    private var currentLon: Double = 0.0
    
    private var scaleFactor = 1.0f
    private var maxScale = 1000.0f
    private var minScale = 0.5f
    
    private val paintCircle = Paint().apply {
        color = Color.parseColor("#E0E0E0")
        style = Paint.Style.STROKE
        strokeWidth = 1f
        isAntiAlias = true
    }
    
    private val paintCircleFill = Paint().apply {
        color = Color.parseColor("#F5F5F5")
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    
    private val paintLine = Paint().apply {
        color = Color.parseColor("#BDBDBD")
        style = Paint.Style.STROKE
        strokeWidth = 1f
        isAntiAlias = true
    }
    
    private val paintCenter = Paint().apply {
        color = Color.parseColor("#E91E63")
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    
    private val paintText = Paint().apply {
        color = Color.parseColor("#333333")
        textSize = 28f
        isAntiAlias = true
    }
    
    private val paintDistance = Paint().apply {
        color = Color.parseColor("#666666")
        textSize = 20f
        isAntiAlias = true
    }
    
    private val paintScaleText = Paint().apply {
        color = Color.parseColor("#999999")
        textSize = 18f
        isAntiAlias = true
        textAlign = Paint.Align.CENTER
    }
    
    private val colors = listOf(
        Color.parseColor("#4CAF50"),
        Color.parseColor("#2196F3"),
        Color.parseColor("#FF9800"),
        Color.parseColor("#9C27B0"),
        Color.parseColor("#00BCD4"),
        Color.parseColor("#F44336"),
        Color.parseColor("#3F51B5"),
        Color.parseColor("#FF5722")
    )
    
    private var maxDistance = 1000.0
    
    private val scaleGestureDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            scaleFactor *= detector.scaleFactor
            scaleFactor = scaleFactor.coerceIn(minScale, maxScale)
            invalidate()
            return true
        }
    })
    
    fun setData(relatives: List<Relative>, currentLat: Double, currentLon: Double) {
        this.relatives = relatives.filter { it.hasLocation() }
        this.currentLat = currentLat
        this.currentLon = currentLon
        
        // 计算最大距离
        maxDistance = 0.0
        for (relative in this.relatives) {
            if (relative.hasLocation()) {
                val distance = calculateDistance(currentLat, currentLon, relative.latitude, relative.longitude)
                if (distance > maxDistance) maxDistance = distance
            }
        }
        if (maxDistance == 0.0) maxDistance = 1000.0
        
        invalidate()
    }
    
    fun zoomIn() {
        scaleFactor = (scaleFactor * 1.2f).coerceIn(minScale, maxScale)
        invalidate()
    }
    
    fun zoomOut() {
        scaleFactor = (scaleFactor / 1.2f).coerceIn(minScale, maxScale)
        invalidate()
    }
    
    fun resetZoom() {
        scaleFactor = 1.0f
        invalidate()
    }
    
    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleGestureDetector.onTouchEvent(event)
        return true
    }
    
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        
        val width = width.toFloat()
        val height = height.toFloat()
        val centerX = width / 2
        val centerY = height / 2
        val baseRadius = min(width, height) / 2 - 80
        val radius = baseRadius * scaleFactor
        
        canvas.save()
        
        // 绘制背景圆
        canvas.drawCircle(centerX, centerY, radius, paintCircleFill)
        
        // 绘制同心圆
        for (i in 1..4) {
            val r = radius * i / 4
            canvas.drawCircle(centerX, centerY, r, paintCircle)
        }
        
        // 绘制十字线
        canvas.drawLine(centerX - radius, centerY, centerX + radius, centerY, paintLine)
        canvas.drawLine(centerX, centerY - radius, centerX, centerY + radius, paintLine)
        
        // 绘制方向标识
        paintText.textAlign = Paint.Align.CENTER
        canvas.drawText("北", centerX, centerY - radius - 15, paintText)
        canvas.drawText("南", centerX, centerY + radius + 35, paintText)
        canvas.drawText("西", centerX - radius - 25, centerY + 10, paintText)
        canvas.drawText("东", centerX + radius + 25, centerY + 10, paintText)
        
        // 绘制当前位置（中心点）
        canvas.drawCircle(centerX, centerY, 15f, paintCenter)
        paintText.color = Color.parseColor("#E91E63")
        canvas.drawText("我", centerX, centerY + 50, paintText)
        paintText.color = Color.parseColor("#333333")
        
        // 绘制缩放比例和范围
        val displayDistance = maxDistance / scaleFactor
        val distanceStr = if (displayDistance < 1000) {
            "${displayDistance.toInt()}米"
        } else {
            String.format("%.1f公里", displayDistance / 1000)
        }
        paintScaleText.color = Color.parseColor("#999999")
        canvas.drawText("范围: $distanceStr | 缩放: ${String.format("%.1f", scaleFactor)}x", centerX, height - 10, paintScaleText)
        
        if (currentLat == 0.0 && currentLon == 0.0) {
            paintText.color = Color.parseColor("#999999")
            canvas.drawText("请开启位置服务", centerX, centerY + 80, paintText)
            canvas.restore()
            return
        }
        
        // 绘制关系点
        for ((index, relative) in relatives.withIndex()) {
            if (!relative.hasLocation()) continue
            
            val distance = calculateDistance(currentLat, currentLon, relative.latitude, relative.longitude)
            val bearing = calculateBearing(currentLat, currentLon, relative.latitude, relative.longitude)
            
            // 计算在雷达图上的位置（使用缩放后的最大距离）
            val effectiveMaxDistance = maxDistance / scaleFactor
            val normalizedDistance = min(distance / effectiveMaxDistance, 1.0)
            val angle = Math.toRadians(90 - bearing)
            
            val x = centerX + (radius * normalizedDistance * cos(angle)).toFloat()
            val y = centerY - (radius * normalizedDistance * sin(angle)).toFloat()
            
            // 只绘制在圆内的点
            val distFromCenter = sqrt((x - centerX) * (x - centerX) + (y - centerY) * (y - centerY))
            if (distFromCenter > radius) continue
            
            // 绘制点
            val color = colors[index % colors.size]
            val paintPoint = Paint().apply {
                this.color = color
                style = Paint.Style.FILL
                isAntiAlias = true
            }
            canvas.drawCircle(x, y, 12f, paintPoint)
            
            // 绘制名称
            paintText.color = color
            paintText.textAlign = Paint.Align.CENTER
            val name = if (relative.name.length > 4) relative.name.substring(0, 4) else relative.name
            canvas.drawText(name, x, y - 20, paintText)
            
            // 绘制距离
            val distanceStr2 = if (distance < 1000) {
                "${distance.toInt()}米"
            } else {
                String.format("%.1f公里", distance / 1000)
            }
            paintDistance.color = color
            paintDistance.textAlign = Paint.Align.CENTER
            canvas.drawText(distanceStr2, x, y + 30, paintDistance)
        }
        
        canvas.restore()
    }
    
    private fun calculateDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        return com.example.familyapp.utils.RelativeManager.calculateDistance(lat1, lon1, lat2, lon2)
    }
    
    private fun calculateBearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val lat1Rad = Math.toRadians(lat1)
        val lat2Rad = Math.toRadians(lat2)
        val deltaLon = Math.toRadians(lon2 - lon1)
        
        val y = sin(deltaLon) * cos(lat2Rad)
        val x = cos(lat1Rad) * sin(lat2Rad) - sin(lat1Rad) * cos(lat2Rad) * cos(deltaLon)
        
        var bearing = Math.toDegrees(atan2(y, x))
        if (bearing < 0) bearing += 360.0
        
        return bearing
    }
}
