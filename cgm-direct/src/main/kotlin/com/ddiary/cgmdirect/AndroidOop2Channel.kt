package com.ddiary.cgmdirect

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build

/** [Oop2Channel] over `sendBroadcast`: `setPackage` to OOP2, and receivers that live only as long as their handle. */
class AndroidOop2Channel(private val context: Context) : Oop2Channel {
    override fun listen(action: String, onJson: (String?) -> Unit): AutoCloseable {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                onJson(intent.getStringExtra(Oop2Wire.EXTRA_JSON))
            }
        }
        val filter = IntentFilter(action)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        return AutoCloseable { context.unregisterReceiver(receiver) }
    }

    override fun send(action: String, extras: Map<String, Any>) {
        val intent = Intent(action).setPackage(Oop2Wire.PACKAGE).addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
        for ((key, value) in extras) {
            when (value) {
                is String -> intent.putExtra(key, value)
                is Int -> intent.putExtra(key, value)
                is Long -> intent.putExtra(key, value)
                is ByteArray -> intent.putExtra(key, value)
                else -> throw IllegalArgumentException("unsupported extra type for $key")
            }
        }
        context.sendBroadcast(intent)
    }
}
