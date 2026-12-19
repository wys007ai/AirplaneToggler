package com.example.airplanetoggler

import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
        }

        val statusText = TextView(this).apply {
            text = "起動25秒後に通信を確認し、未接続なら機内モードを自動切替します。"
            textSize = 16f
            setPadding(0, 0, 0, 48)
        }

        val testButton = Button(this).apply {
            text = "今すぐ機内モードON/OFFをテスト"
            setOnClickListener {
                val started = AirplaneAccessibilityService.runManualTest()
                if (!started) {
                    Toast.makeText(
                        this@MainActivity,
                        "ユーザー補助サービスが有効になっていません（ADBで有効化してください）",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        layout.addView(statusText)
        layout.addView(testButton)
        setContentView(layout)
    }
}
