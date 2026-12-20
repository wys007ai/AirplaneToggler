package com.example.airplanetoggler

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class AirplaneAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())

    companion object {
        private var instance: AirplaneAccessibilityService? = null
        private var pendingBootCheck = false

        fun triggerCheckOnBoot() {
            if (instance != null) {
                instance?.scheduleNetworkCheck()
            } else {
                pendingBootCheck = true
            }
        }

        fun runManualTest(): Boolean {
            val service = instance ?: return false
            service.startSmartRecovery(forceRun = true)
            return true
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        if (pendingBootCheck) {
            pendingBootCheck = false
            scheduleNetworkCheck()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
    }

    private fun scheduleNetworkCheck() {
        // P3起動後25秒待ってからチェック開始
        handler.postDelayed({
            startSmartRecovery(forceRun = false)
        }, 25_000L)
    }

    // 現在の機内モード状態をシステムから正確に取得（true = ON, false = OFF）
    private fun isAirplaneModeOn(): Boolean {
        return Settings.Global.getInt(
            contentResolver,
            Settings.Global.AIRPLANE_MODE_ON,
            0
        ) != 0
    }

    // モバイル通信（インターネット）が有効かチェック
    private fun isInternetAvailable(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
               capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun startSmartRecovery(forceRun: Boolean) {
        // 1. まずモバイル通信できるかチェック（手動テスト時はスキップ）
        if (!forceRun && isInternetAvailable()) {
            // Yesの場合：何もしないで終了
            return
        }

        // Noの場合：設定画面を開く
        val intent = Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        startActivity(intent)

        // 画面が開くのを1.5秒待ってから状態分岐
        handler.postDelayed({
            if (isAirplaneModeOn()) {
                // 2. すでに機内モードがONの場合 -> OFFにして終了
                ensureAirplaneModeState(targetOn = false) {
                    finishAndGoBack()
                }
            } else {
                // 3. 機内モードがOFFの場合 -> ONにして5秒待ち、再度OFFにして終了
                ensureAirplaneModeState(targetOn = true) {
                    handler.postDelayed({
                        ensureAirplaneModeState(targetOn = false) {
                            finishAndGoBack()
                        }
                    }, 5_000L)
                }
            }
        }, 1_500L)
    }

    // 指定した状態（ONまたはOFF）になるまで確認し、必要ならリトライする処理
    private fun ensureAirplaneModeState(targetOn: Boolean, retryCount: Int = 0, onComplete: () -> Unit) {
        if (isAirplaneModeOn() == targetOn) {
            // すでに目的の状態になっていれば完了
            onComplete()
            return
        }

        // まだ目的の状態になっていなければタップを実行
        clickAirplaneSwitch()

        // 1.2秒後に本当に切り替わったか確認（最大3回までリトライ）
        handler.postDelayed({
            if (isAirplaneModeOn() == targetOn || retryCount >= 3) {
                onComplete()
            } else {
                ensureAirplaneModeState(targetOn, retryCount + 1, onComplete)
            }
        }, 1_200L)
    }

    private fun finishAndGoBack() {
        handler.postDelayed({
            performGlobalAction(GLOBAL_ACTION_BACK)
        }, 1_000L)
    }

    private fun clickAirplaneSwitch() {
        val rootNode = windows.firstOrNull { it.isActive }?.root ?: rootInActiveWindow ?: return

        // Switch部品を直接探してクリック
        val switchNode = findSwitchNode(rootNode)
        if (switchNode != null) {
            if (switchNode.isClickable) {
                switchNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                return
            }
            var parent = switchNode.parent
            while (parent != null) {
                if (parent.isClickable) {
                    parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    return
                }
                parent = parent.parent
            }
        }

        // 見つからない場合は「機内モード」の行をクリック
        val nodes = rootNode.findAccessibilityNodeInfosByText("機内モード")
        for (node in nodes) {
            var target: AccessibilityNodeInfo? = node
            while (target != null) {
                if (target.isClickable) {
                    target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    return
                }
                target = target.parent
            }
        }
    }

    private fun findSwitchNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.className?.toString()?.contains("Switch", ignoreCase = true) == true) {
            return node
        }
        for (i in 0 until node.childCount) {
            val found = findSwitchNode(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
