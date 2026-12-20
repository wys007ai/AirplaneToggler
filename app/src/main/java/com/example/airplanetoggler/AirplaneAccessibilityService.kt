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
            service.executeAirplaneToggleSequence()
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
        handler.postDelayed({
            if (!isInternetAvailable()) {
                executeAirplaneToggleSequence()
            }
        }, 25_000L)
    }

    private fun isInternetAvailable(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
               capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun executeAirplaneToggleSequence() {
        val intent = Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        startActivity(intent)

        // 1. 1.5秒後に機内モードをONにする
        handler.postDelayed({
            toggleAirplaneSwitch()

            // 2. 5秒後に機内モードをOFFに戻す
            handler.postDelayed({
                toggleAirplaneSwitch()

                // 3. 1.5秒後に元の画面へ戻る
                handler.postDelayed({
                    performGlobalAction(GLOBAL_ACTION_BACK)
                }, 1_500L)

            }, 5_000L)
        }, 1_500L)
    }

    private fun toggleAirplaneSwitch() {
        // 最新の画面情報を取得し直す
        val rootNode = windows.firstOrNull { it.isActive }?.root ?: rootInActiveWindow ?: return

        // 方法A：画面内の「Switch（トグルスイッチ）」部品を直接探してクリック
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

        // 方法B：見つからない場合は「機内モード」のテキストから親を辿ってクリック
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
