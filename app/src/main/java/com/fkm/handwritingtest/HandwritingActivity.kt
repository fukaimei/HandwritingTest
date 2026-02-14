package com.fkm.handwritingtest

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.fkm.handwritingtest.HandwritingView.BrushType
import java.io.File

/**
 *  手写 Activity
 */
class HandwritingActivity : AppCompatActivity() {

    private lateinit var mBtnStylusOnly: Button
    private lateinit var mBtnCanvasColor: Button
    private lateinit var mBtnPenColor: Button
    private lateinit var mBtnBrushType: Button
    private lateinit var mBtnPenSize: Button
    private lateinit var mBtnEraserMode: Button
    private lateinit var mBtnEraserSize: Button
    private lateinit var mBtnLassoMode: Button
    private lateinit var mBtnUndo: Button
    private lateinit var mBtnRedo: Button
    private lateinit var mBtnSaveHandwriting: Button
    private lateinit var mBtnClearHandwriting: Button
    private lateinit var mHandwritingView: HandwritingView

    private var isCanvasColorCanChanged = true
    private var mCanvasBackgroundColor = Color.WHITE
    private var mPenColor = Color.BLACK
    private var mBrushType = BrushType.NORMAL
    private var mPenStrokeWidth = 5f
    private var mEraserStrokeWidth = 15f
    private var isEnabledEraser = false
    private var isLassoMode = false

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, HandwritingActivity::class.java))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_handwriting)
        initView()
        initListener()
    }

    private fun initView() {
        mBtnStylusOnly = findViewById(R.id.btn_stylus_only)
        mBtnCanvasColor = findViewById(R.id.btn_canvas_color)
        mBtnPenColor = findViewById(R.id.btn_pen_color)
        mBtnBrushType = findViewById(R.id.btn_brush_type)
        mBtnPenSize = findViewById(R.id.btn_pen_size)
        mBtnEraserMode = findViewById(R.id.btn_eraser_mode)
        mBtnEraserSize = findViewById(R.id.btn_eraser_size)
        mBtnLassoMode = findViewById(R.id.btn_lasso_mode)
        mBtnUndo = findViewById(R.id.btn_undo)
        mBtnRedo = findViewById(R.id.btn_redo)
        mBtnSaveHandwriting = findViewById(R.id.btn_save_handwriting)
        mBtnClearHandwriting = findViewById(R.id.btn_clear_handwriting)
        mHandwritingView = findViewById(R.id.handwriting_view)

    }

    private fun initListener() {
        // 是否只允许手写笔手写 按钮点击事件
        mBtnStylusOnly.setOnClickListener {
            val isStylusOnlyMode = !mHandwritingView.isStylusOnlyMode()
            mHandwritingView.setStylusOnlyMode(isStylusOnlyMode)
            if (isStylusOnlyMode) {
                mBtnStylusOnly.text = "关闭只允许手写笔手写"
            } else {
                mBtnStylusOnly.text = "开启只允许手写笔手写"
            }
        }

        // 画布背景颜色 按钮点击事件
        mBtnCanvasColor.setOnClickListener {
            if (!isCanvasColorCanChanged) {
                Toast.makeText(this, "画布背景不可更换", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            when (mCanvasBackgroundColor) {
                Color.WHITE -> {
                    mCanvasBackgroundColor = Color.parseColor("#FF6B6B")
                    mBtnCanvasColor.text = "画布背景颜色（红色）"
                }

                Color.parseColor("#FF6B6B") -> {
                    mCanvasBackgroundColor = Color.TRANSPARENT
                    mBtnCanvasColor.text = "画布背景颜色（透明）"
                }

                Color.TRANSPARENT -> {
                    mCanvasBackgroundColor = Color.parseColor("#38659C")
                    mBtnCanvasColor.text = "画布背景颜色（蓝色）"
                }

                Color.parseColor("#38659C") -> {
                    mCanvasBackgroundColor = Color.WHITE
                    mBtnCanvasColor.text = "画布背景颜色（白色）"
                }
            }
            mHandwritingView.setCanvasBackgroundColor(mCanvasBackgroundColor)
        }

        // 笔迹颜色 按钮点击事件
        mBtnPenColor.setOnClickListener {
            when (mPenColor) {
                Color.BLACK -> {
                    mPenColor = Color.RED
                    mBtnPenColor.text = "笔迹颜色（红色）"
                }

                Color.RED -> {
                    mPenColor = Color.BLUE
                    mBtnPenColor.text = "笔迹颜色（蓝色）"
                }

                Color.BLUE -> {
                    mPenColor = Color.BLACK
                    mBtnPenColor.text = "笔迹颜色（黑色）"
                }
            }
            mHandwritingView.setPenColor(mPenColor)
            isCanvasColorCanChanged = false
        }

        // 笔锋类型 按钮点击事件
        mBtnBrushType.setOnClickListener {
            when (mBrushType) {
                BrushType.NORMAL -> {
                    mBrushType = BrushType.CALLIGRAPHY  // 书法笔
                    mBtnBrushType.text = "笔锋类型（书法笔）"
                }

                BrushType.CALLIGRAPHY -> {
                    mBrushType = BrushType.MARKER  // 马克笔
                    mBtnBrushType.text = "笔锋类型（马克笔）"
                }

                BrushType.MARKER -> {
                    mBrushType = BrushType.NORMAL  // 普通笔
                    mBtnBrushType.text = "笔锋类型（普通笔）"
                }
            }
            mHandwritingView.setBrushType(mBrushType)
            isCanvasColorCanChanged = false
        }

        // 笔锋大小 按钮点击事件
        mBtnPenSize.setOnClickListener {
            when (mPenStrokeWidth) {
                5f -> {
                    mPenStrokeWidth = 10f
                    mBtnPenSize.text = "笔锋大小（10f）"
                }

                10f -> {
                    mPenStrokeWidth = 15f
                    mBtnPenSize.text = "笔锋大小（15f）"
                }

                15f -> {
                    mPenStrokeWidth = 20f
                    mBtnPenSize.text = "笔锋大小（20f）"
                }

                20f -> {
                    mPenStrokeWidth = 5f
                    mBtnPenSize.text = "笔锋大小（5f）"
                }
            }
            mHandwritingView.setPenSize(mPenStrokeWidth)
            isCanvasColorCanChanged = false
        }

        // 橡皮擦开启 按钮点击事件
        mBtnEraserMode.setOnClickListener {
            isLassoMode = false
            mHandwritingView.setLassoMode(false)
            mBtnLassoMode.text = "开启圈除笔迹"

            isEnabledEraser = !isEnabledEraser
            mHandwritingView.setEraserMode(isEnabledEraser)
            if (isEnabledEraser) {
                mHandwritingView.setEraserSize(mEraserStrokeWidth)
                mBtnEraserMode.text = "开启手写"
            } else {
                mHandwritingView.setPenSize(mPenStrokeWidth)
                mBtnEraserMode.text = "开启橡皮擦"
            }
            isCanvasColorCanChanged = false
        }

        // 橡皮擦大小 按钮点击事件
        mBtnEraserSize.setOnClickListener {
            when (mEraserStrokeWidth) {
                5f -> {
                    mEraserStrokeWidth = 10f
                    mBtnEraserSize.text = "橡皮擦大小（10f）"
                }

                10f -> {
                    mEraserStrokeWidth = 15f
                    mBtnEraserSize.text = "橡皮擦大小（15f）"
                }

                15f -> {
                    mEraserStrokeWidth = 20f
                    mBtnEraserSize.text = "橡皮擦大小（20f）"
                }

                20f -> {
                    mEraserStrokeWidth = 5f
                    mBtnEraserSize.text = "橡皮擦大小（5f）"
                }
            }
            mHandwritingView.setEraserSize(mEraserStrokeWidth)
            isCanvasColorCanChanged = false
        }

        // 圈除笔迹 按钮点击事件
        mBtnLassoMode.setOnClickListener {
            isEnabledEraser = false
            mHandwritingView.setEraserMode(false)
            mBtnEraserMode.text = "开启橡皮擦"

            isLassoMode = !isLassoMode
            mHandwritingView.setLassoMode(isLassoMode)
            if (isLassoMode) {
                mBtnLassoMode.text = "关闭圈除笔迹"
            } else {
                mBtnLassoMode.text = "开启圈除笔迹"
            }
            isCanvasColorCanChanged = false
        }

        // 撤回上一笔 按钮点击事件
        mBtnUndo.setOnClickListener {
            mHandwritingView.undo()
            isCanvasColorCanChanged = false
        }

        // 恢复上一笔 按钮点击事件
        mBtnRedo.setOnClickListener {
            mHandwritingView.redo()
            isCanvasColorCanChanged = false
        }

        // 保存笔迹 按钮点击事件
        mBtnSaveHandwriting.setOnClickListener {
            val file = File(getExternalFilesDir(null), "drawing.png")
            val isSaveToFileSuccess = mHandwritingView.saveToFile(file) // 保存为PNG文件
            if (isSaveToFileSuccess) {
                Toast.makeText(this, "保存笔迹成功", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "保存笔迹失败", Toast.LENGTH_SHORT).show()
            }
            isCanvasColorCanChanged = false
        }

        // 清空笔迹 按钮点击事件
        mBtnClearHandwriting.setOnClickListener {
            mHandwritingView.clear()
            isCanvasColorCanChanged = true
        }
    }

}