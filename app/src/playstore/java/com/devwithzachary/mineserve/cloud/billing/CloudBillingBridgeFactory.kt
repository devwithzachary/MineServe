package com.devwithzachary.mineserve.cloud.billing

import android.content.Context

object CloudBillingBridgeFactory {
    fun create(context: Context): CloudBillingBridge = GooglePlayBillingBridge(context)
}
