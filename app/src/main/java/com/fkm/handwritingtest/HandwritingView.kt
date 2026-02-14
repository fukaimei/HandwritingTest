package com.fkm.handwritingtest

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Region
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import androidx.annotation.IntDef
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.sqrt

/**
 *  手写 View
 */
class HandwritingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    // 画笔和画布相关
    private val paths = mutableListOf<PathWithPaint>()
    private val redoPaths = mutableListOf<PathWithPaint>()
    private var currentPath = Path()
    private var currentPaint = Paint()
    private var canvasBitmap: Bitmap? = null
    private var canvas: Canvas? = null
    private var bitmapBackground = Color.WHITE

    // 画笔设置
    private var currentColor = Color.BLACK
    private var currentStrokeWidth = 5f
    private var currentBrushType = BrushType.NORMAL
    private var isEraser = false

    // 圈选模式
    private var isLassoMode = false
    private val lassoPath = Path()
    private val selectedPaths = mutableSetOf<Int>()
    private var isLassoClosed = false
    private var lassoStartX = 0f
    private var lassoStartY = 0f

    // 笔锋效果
    private var lastVelocity = 0f
    private var lastWidth = currentStrokeWidth
    private val velocityTracker = VelocityTracker.obtain()

    // 手写笔按钮状态跟踪
    private var isStylusButtonPressed = false
    private var stylusButtonPressStartTime = 0L

    // 保存长按前的状态
    private var preEraserState = false
    private var preLassoState = false
    private var preBrushType = BrushType.NORMAL
    private var preColor = Color.BLACK
    private var preStrokeWidth = 5f

    // 只允许手写笔手写标志
    private var isStylusOnlyMode = false

    object BrushType {
        const val NORMAL = 0            // 普通笔
        const val CALLIGRAPHY = 1       // 书法笔（有笔锋效果）
        const val MARKER = 2            // 马克笔（半透明）

        @Retention(AnnotationRetention.SOURCE)
        @IntDef(NORMAL, CALLIGRAPHY, MARKER)
        annotation class Type
    }

    init {
        setupPaint()
    }

    private fun setupPaint() {
        currentPaint = Paint().apply {
            if (isEraser) {
                // 橡皮擦模式使用 CLEAR 模式
                color = Color.TRANSPARENT
                xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            } else {
                // 正常画笔模式
                color = currentColor
                xfermode = null
            }
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            strokeWidth = currentStrokeWidth
            isAntiAlias = true

            // 根据画笔类型设置透明度（橡皮擦模式下不设置透明度）
            if (!isEraser) {
                alpha = when (currentBrushType) {
                    BrushType.MARKER -> 128
                    else -> 255
                }
            }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (canvasBitmap == null) {
            canvasBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            canvas = Canvas(canvasBitmap!!)
            canvas?.drawColor(bitmapBackground)
        }
    }

    @SuppressLint("DrawAllocation")
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        // 绘制背景
        canvas.drawColor(bitmapBackground)

        // 绘制已保存的路径
        canvasBitmap?.let { canvas.drawBitmap(it, 0f, 0f, null) }

        // 绘制当前路径（如果是橡皮擦，使用特殊绘制方式）
        if (isEraser) {
            // 橡皮擦模式下，直接使用 CLEAR 模式绘制
            val saveCount = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
            canvas.drawPath(currentPath, currentPaint)
            canvas.restoreToCount(saveCount)
        } else {
            canvas.drawPath(currentPath, currentPaint)
        }

        // 绘制圈选路径
        if (isLassoMode && !lassoPath.isEmpty) {
            val lassoPaint = Paint().apply {
                color = if (isLassoClosed) Color.RED else Color.BLUE
                style = Paint.Style.STROKE
                strokeWidth = 2f
                pathEffect = DashPathEffect(floatArrayOf(10f, 5f), 0f)
            }
            canvas.drawPath(lassoPath, lassoPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        // 检查是否只允许手写笔手写，如果是且当前事件不是手写笔，则直接返回
        if (isStylusOnlyMode && !isStylusEvent(event)) {
            return false
        }

        // 检查是否是手写笔事件
        val isStylusEvent = isStylusEvent(event)
        // 检查是否有按钮按下（使用 BUTTON_STYLUS_PRIMARY 或 BUTTON_STYLUS_SECONDARY）
        val hasButtonPressed = event.buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY != 0 ||
                event.buttonState and MotionEvent.BUTTON_STYLUS_SECONDARY != 0

        // 处理手写笔按钮事件
        handleStylusButtonEvent(event, isStylusEvent, hasButtonPressed)

        val action = event.actionMasked
        val pointerIndex = event.actionIndex
        val x = event.getX(pointerIndex)
        val y = event.getY(pointerIndex)

        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (isLassoMode) {
                    lassoPath.reset()
                    lassoPath.moveTo(x, y)
                    lassoStartX = x
                    lassoStartY = y
                    selectedPaths.clear()
                    isLassoClosed = false
                } else {
                    // 计算速度用于笔锋效果
                    velocityTracker.addMovement(event)

                    redoPaths.clear()
                    currentPath.reset()
                    currentPath.moveTo(x, y)

                    // 初始化笔锋效果
                    lastVelocity = 0f
                    lastWidth = currentStrokeWidth

                    // 设置当前画笔
                    setupPaint()
                }
                invalidate()
            }

            MotionEvent.ACTION_MOVE -> {
                if (isLassoMode) {
                    lassoPath.lineTo(x, y)
                    // 实时检测是否接近起点形成闭合
                    val distance = calculateDistance(x, y, lassoStartX, lassoStartY)
                    if (distance < 30f && lassoPath.measureLength() > 100f) {
                        isLassoClosed = true
                        selectPathsInLasso()
                    } else {
                        isLassoClosed = false
                    }
                } else {
                    // 计算速度用于笔锋效果
                    velocityTracker.addMovement(event)
                    velocityTracker.computeCurrentVelocity(1000)
                    val xVelocity = velocityTracker.xVelocity
                    val yVelocity = velocityTracker.yVelocity
                    val velocity = sqrt(xVelocity * xVelocity + yVelocity * yVelocity)

                    // 根据速度调整笔锋（只在非橡皮擦模式下）
                    if (currentBrushType == BrushType.CALLIGRAPHY && !isEraser) {
                        val newWidth = when {
                            velocity < 500 -> currentStrokeWidth * 1.5f
                            velocity > 2000 -> currentStrokeWidth * 0.5f
                            else -> currentStrokeWidth
                        }
                        currentPaint.strokeWidth = lastWidth * 0.8f + newWidth * 0.2f
                        lastWidth = currentPaint.strokeWidth
                    }

                    lastVelocity = velocity

                    // 添加点到路径
                    val historicalSize = event.historySize
                    for (i in 0 until historicalSize) {
                        val historicalX = event.getHistoricalX(i)
                        val historicalY = event.getHistoricalY(i)
                        currentPath.lineTo(historicalX, historicalY)
                    }
                    currentPath.lineTo(x, y)

                    // 如果是橡皮擦，实时应用到画布（但不保存到路径历史）
                    if (isEraser) {
                        canvas?.drawPath(currentPath, currentPaint)
                    }
                }
                invalidate()
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                // 手写笔按钮松开处理
                if (isStylusEvent && !hasButtonPressed && isStylusButtonPressed) {
                    onStylusButtonReleased()
                }

                if (isLassoMode) {
                    val distance = calculateDistance(x, y, lassoStartX, lassoStartY)

                    if (distance < 50f && lassoPath.measureLength() > 80f) {
                        // 形成闭合区域
                        lassoPath.lineTo(lassoStartX, lassoStartY)
                        lassoPath.close()
                        isLassoClosed = true
                        selectPathsInLasso()
                        // 立即清除选中的笔迹
                        deleteSelectedPaths()
                    } else {
                        // 未形成闭合区域，重置
                        isLassoClosed = false
                        selectedPaths.clear()
                        lassoPath.reset()
                    }
                    invalidate()
                } else {
                    // 计算速度用于笔锋效果
                    velocityTracker.addMovement(event)

                    // 只有在非橡皮擦模式下才保存路径到历史
                    if (!isEraser) {
                        // 正常画笔操作：保存路径到历史
                        val pathWithPaint =
                            PathWithPaint(Path(currentPath), Paint(currentPaint).apply {
                                // 确保保存的画笔没有 xfermode
                                xfermode = null
                            })
                        paths.add(pathWithPaint)
                        canvas?.drawPath(currentPath, currentPaint)
                    } else {
                        // 橡皮擦操作：直接应用到画布，但不保存到路径历史
                        canvas?.drawPath(currentPath, currentPaint)
                    }

                    // 重置当前路径
                    currentPath.reset()

                    // 重置速度跟踪器
                    velocityTracker.clear()
                }
            }
        }
        return true
    }

    /**
     * 检查是否是手写笔事件
     */
    private fun isStylusEvent(event: MotionEvent): Boolean {
        // 检查所有指针，如果有任何一个指针是手写笔，就认为是手写笔事件
        val pointerCount = event.pointerCount
        for (i in 0 until pointerCount) {
            if (event.getToolType(i) == MotionEvent.TOOL_TYPE_STYLUS) {
                return true
            }
        }
        return false
    }

    /**
     * 处理手写笔按钮事件
     */
    private fun handleStylusButtonEvent(
        event: MotionEvent,
        isStylusEvent: Boolean,
        hasButtonPressed: Boolean
    ) {
        if (!isStylusEvent) return

        val action = event.actionMasked

        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (hasButtonPressed) {
                    // 记录按钮按下状态和时间
                    isStylusButtonPressed = true
                    stylusButtonPressStartTime = System.currentTimeMillis()

                    // 保存当前状态
                    saveCurrentState()
                }
            }

            MotionEvent.ACTION_MOVE -> {
                if (isStylusButtonPressed && hasButtonPressed) {
                    // 切换到橡皮擦模式
                    switchToEraserMode()
                } else if (isStylusButtonPressed && !hasButtonPressed) {
                    // 按钮松开了
                    onStylusButtonReleased()
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                if (isStylusButtonPressed) {
                    onStylusButtonReleased()
                }
            }
        }
    }

    /**
     * 保存当前状态（用于恢复）
     */
    private fun saveCurrentState() {
        preEraserState = isEraser
        preLassoState = isLassoMode
        preBrushType = currentBrushType
        preColor = currentColor
        preStrokeWidth = currentStrokeWidth
    }

    /**
     * 切换到橡皮擦模式
     */
    private fun switchToEraserMode() {
        if (!isEraser) {
            isEraser = true
            isLassoMode = false // 切换到橡皮擦时退出圈选模式
            setupPaint()
            invalidate()
        }
    }

    /**
     * 手写笔按钮松开时的处理
     */
    private fun onStylusButtonReleased() {
        isStylusButtonPressed = false

        // 如果是橡皮擦模式，清除当前路径（不保存到历史）
        if (isEraser) {
            currentPath.reset()
        }

        // 恢复之前的状态
        restorePreviousState()
    }

    /**
     * 恢复之前的状态
     */
    private fun restorePreviousState() {
        isEraser = preEraserState
        isLassoMode = preLassoState
        currentBrushType = preBrushType
        currentColor = preColor
        currentStrokeWidth = preStrokeWidth
        setupPaint()
        invalidate()
    }

    /**
     *  计算两点之间的距离
     */
    private fun calculateDistance(x1: Float, y1: Float, x2: Float, y2: Float): Float {
        return sqrt((x1 - x2) * (x1 - x2) + (y1 - y2) * (y1 - y2))
    }

    /**
     *  计算路径的大致长度
     */
    private fun Path.measureLength(): Float {
        val bounds = RectF()
        this.computeBounds(bounds, true)
        return bounds.width() + bounds.height()
    }

    /**
     *  圈选模式中选择与圈选区域相交的路径
     */
    private fun selectPathsInLasso() {
        if (lassoPath.isEmpty || !isLassoClosed) return

        val lassoRegion = createRegionFromPath(lassoPath)

        selectedPaths.clear()

        // 选择所有与圈选区域相交的路径
        paths.forEachIndexed { index, pathWithPaint ->
            val pathRegion = createRegionFromPath(pathWithPaint.path)

            // 检查路径是否与圈选区域相交
            if (pathRegion.op(lassoRegion, Region.Op.INTERSECT)) {
                selectedPaths.add(index)
            }
        }
    }

    /**
     * 从Path创建Region
     */
    private fun createRegionFromPath(path: Path): Region {
        val bounds = RectF()
        path.computeBounds(bounds, true)

        val region = Region()
        region.setPath(
            path, Region(
                bounds.left.toInt() - 2, bounds.top.toInt() - 2,
                bounds.right.toInt() + 2, bounds.bottom.toInt() + 2
            )
        )
        return region
    }

    /**
     *  删除选中的笔迹（只删除圈内部分）
     */
    private fun deleteSelectedPaths() {
        if (selectedPaths.isEmpty()) {
            lassoPath.reset()
            isLassoClosed = false
            return
        }

        val lassoRegion = createRegionFromPath(lassoPath)
        val pathsToAdd = mutableListOf<PathWithPaint>()
        val pathsToRemove = mutableListOf<Int>()

        // 从大到小处理以避免索引问题
        selectedPaths.sortedDescending().forEach { index ->
            if (index in paths.indices) {
                val originalPath = paths[index]
                val pathRegion = createRegionFromPath(originalPath.path)

                // 检查路径是否完全在圈选区域内
                if (isPathFullyContained(pathRegion, lassoRegion)) {
                    // 完全在圈内，直接删除
                    pathsToRemove.add(index)
                } else if (pathRegion.op(lassoRegion, Region.Op.INTERSECT)) {
                    // 部分在圈内，需要分割
                    val splitPaths =
                        splitPathByRegion(originalPath.path, lassoRegion, originalPath.paint)

                    if (splitPaths.isNotEmpty()) {
                        // 移除原始路径
                        pathsToRemove.add(index)
                        // 添加分割后的路径（只保留圈外部分）
                        pathsToAdd.addAll(splitPaths)
                    }
                }
                // 完全在圈外的路径不做处理
            }
        }

        // 执行删除和添加操作
        pathsToRemove.forEach { index ->
            if (index in paths.indices) {
                paths.removeAt(index)
            }
        }
        paths.addAll(pathsToAdd)

        redrawCanvas()
        selectedPaths.clear()
        lassoPath.reset()
        isLassoClosed = false
        invalidate()
    }

    /**
     *  将路径按区域分割，只保留区域外的部分
     */
    private fun splitPathByRegion(path: Path, region: Region, paint: Paint): List<PathWithPaint> {
        val result = mutableListOf<PathWithPaint>()

        // 提取路径中的所有点
        val points = extractPointsFromPath(path)
        if (points.size < 2) {
            return result
        }

        val newPath = Path()
        var isOutside = !region.contains(points[0].x.toInt(), points[0].y.toInt())

        if (isOutside) {
            newPath.moveTo(points[0].x, points[0].y)
        }

        for (i in 1 until points.size) {
            val prevPoint = points[i - 1]
            val currentPoint = points[i]
            val isCurrentOutside = !region.contains(currentPoint.x.toInt(), currentPoint.y.toInt())

            if (isOutside && isCurrentOutside) {
                // 两个点都在区域外，继续绘制
                newPath.lineTo(currentPoint.x, currentPoint.y)
            } else if (isOutside && !isCurrentOutside) {
                // 从区域外进入区域内，结束当前段
                if (!newPath.isEmpty) {
                    result.add(PathWithPaint(Path(newPath), Paint(paint)))
                    newPath.reset()
                }
                isOutside = false
            } else if (!isOutside && isCurrentOutside) {
                // 从区域内进入区域外，开始新段
                newPath.moveTo(currentPoint.x, currentPoint.y)
                isOutside = true
            }
            // 两个点都在区域内，不绘制
        }

        // 添加最后一段
        if (!newPath.isEmpty) {
            result.add(PathWithPaint(Path(newPath), Paint(paint)))
        }

        return result
    }

    /**
     *  从Path中提取所有点
     */
    private fun extractPointsFromPath(path: Path): List<PointF> {
        val points = mutableListOf<PointF>()

        try {
            val pathMeasure = android.graphics.PathMeasure(path, false)
            val length = pathMeasure.length
            val coords = FloatArray(2)

            if (length > 0) {
                // 根据路径长度动态调整采样密度
                val step = maxOf(2f, length / 100f)
                var distance = 0f

                while (distance < length) {
                    if (pathMeasure.getPosTan(distance, coords, null)) {
                        points.add(PointF(coords[0], coords[1]))
                    }
                    distance += step
                }

                // 确保包含终点
                if (pathMeasure.getPosTan(length, coords, null)) {
                    points.add(PointF(coords[0], coords[1]))
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            // 如果PathMeasure失败，使用边界框的角点作为备用
            val bounds = RectF()
            path.computeBounds(bounds, true)
            points.add(PointF(bounds.left, bounds.top))
            points.add(PointF(bounds.right, bounds.top))
            points.add(PointF(bounds.right, bounds.bottom))
            points.add(PointF(bounds.left, bounds.bottom))
        }

        return points
    }

    /**
     * 检查路径是否完全包含在区域内
     */
    private fun isPathFullyContained(pathRegion: Region, targetRegion: Region): Boolean {
        // 创建临时区域进行差异操作
        val tempRegion = Region(pathRegion)
        tempRegion.op(targetRegion, Region.Op.DIFFERENCE)

        // 如果差异操作后区域为空，说明原路径完全在目标区域内
        return tempRegion.isEmpty
    }

    /**
     * 设置是否只允许手写笔手写
     * @param stylusOnly true: 只允许手写笔手写；false: 允许手写笔和手指手写
     */
    fun setStylusOnlyMode(stylusOnly: Boolean) {
        isStylusOnlyMode = stylusOnly
    }

    /**
     * 获取当前是否只允许手写笔手写
     */
    fun isStylusOnlyMode(): Boolean {
        return isStylusOnlyMode
    }

    /**
     * 设置画布背景颜色
     */
    fun setCanvasBackgroundColor(color: Int) {
        bitmapBackground = color
        // 重新绘制画布以应用新背景色
        canvas?.drawColor(bitmapBackground)
        redrawCanvas()
        invalidate()
    }

    /**
     *  设置画笔颜色
     */
    fun setPenColor(color: Int) {
        currentColor = color
        isEraser = false
        setupPaint()
    }

    /**
     *  设置画笔大小
     */
    fun setPenSize(size: Float) {
        currentStrokeWidth = size
        setupPaint()
    }

    /**
     *  设置画笔类型
     */
    fun setBrushType(@BrushType.Type type: Int) {
        currentBrushType = type
        isEraser = false
        setupPaint()
    }

    /**
     *  启用/禁用橡皮擦
     */
    fun setEraserMode(enabled: Boolean) {
        isEraser = enabled
        setupPaint()
    }

    /**
     *  设置橡皮擦大小
     */
    fun setEraserSize(size: Float) {
        if (isEraser) {
            currentStrokeWidth = size
            setupPaint()
        }
    }

    /**
     *  启用/禁用圈选模式
     */
    fun setLassoMode(enabled: Boolean) {
        isLassoMode = enabled
        if (!enabled) {
            selectedPaths.clear()
            lassoPath.reset()
            isLassoClosed = false
            invalidate()
        }
    }

    /**
     *  撤销上一步
     */
    fun undo() {
        if (paths.isNotEmpty()) {
            redoPaths.add(paths.removeAt(paths.size - 1))
            redrawCanvas()
            invalidate()
        }
    }

    /**
     *  重做上一步
     */
    fun redo() {
        if (redoPaths.isNotEmpty()) {
            paths.add(redoPaths.removeAt(redoPaths.size - 1))
            redrawCanvas()
            invalidate()
        }
    }

    /**
     *  清除所有笔迹
     */
    fun clear() {
        paths.clear()
        redoPaths.clear()
        currentPath.reset()
        canvas?.drawColor(bitmapBackground, PorterDuff.Mode.CLEAR)
        canvas?.drawColor(bitmapBackground)
        invalidate()
    }

    /**
     *  重新绘制画布
     */
    private fun redrawCanvas() {
        // 清除画布
        canvas?.drawColor(bitmapBackground, PorterDuff.Mode.CLEAR)
        canvas?.drawColor(bitmapBackground)

        // 重新绘制所有路径
        paths.forEach { pathWithPaint ->
            val paint = Paint(pathWithPaint.paint).apply {
                // 确保没有残留的 xfermode
                xfermode = null
            }
            canvas?.drawPath(pathWithPaint.path, paint)
        }
    }

    /**
     *  保存笔迹到文件
     */
    fun saveToFile(file: File): Boolean {
        try {
            val bitmap = getBitmapFromView()
            val stream = FileOutputStream(file)
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            stream.close()
            return true
        } catch (e: Exception) {
            e.printStackTrace()
            return false
        }
    }

    /**
     *  获取当前画布的Bitmap
     */
    fun getBitmapFromView(): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(bitmapBackground)

        // 绘制所有路径
        paths.forEach { pathWithPaint ->
            val paint = Paint(pathWithPaint.paint).apply {
                xfermode = null
            }
            canvas.drawPath(pathWithPaint.path, paint)
        }

        return bitmap
    }

    /**
     *  获取当前画布的字节数组 (PNG格式)
     */
    fun getBitmapAsByteArray(): ByteArray {
        val bitmap = getBitmapFromView()
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        return stream.toByteArray()
    }

    /**
     *  获取当前路径数量（用于调试）
     */
    fun getPathCount(): Int = paths.size

    /**
     *  获取当前是否是橡皮擦模式
     */
    fun isEraserMode(): Boolean = isEraser

    // 内部类，用于保存路径和对应的画笔设置
    private data class PathWithPaint(val path: Path, val paint: Paint)
}