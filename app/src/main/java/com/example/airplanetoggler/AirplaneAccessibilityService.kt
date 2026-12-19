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

        handler.postDelayed({
            clickAirplaneModeRow()

            handler.postDelayed({
                clickAirplaneModeRow()

                handler.postDelayed({
                    performGlobalAction(GLOBAL_ACTION_BACK)
                }, 1_000L)

            }, 5_000L)
        }, 1_500L)
    }

    private fun clickAirplaneModeRow() {
        val rootNode = rootInActiveWindow ?: return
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

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
