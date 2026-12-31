package com.btchat.app

import android.app.Application
import com.btchat.app.calling.CallManager
import com.btchat.app.data.ChatStore
import com.btchat.app.transport.BluetoothTransportManager

class BTChatApp : Application() {

    lateinit var store: ChatStore
        private set

    lateinit var transport: BluetoothTransportManager
        private set

    lateinit var callManager: CallManager
        private set

    override fun onCreate() {
        super.onCreate()
        store = ChatStore(this)
        transport = BluetoothTransportManager(
            context = this,
            localNameProvider = { store.settings.value.displayName.ifBlank { android.os.Build.MODEL } }
        )
        callManager = CallManager(
            context = this,
            transport = transport,
            localNameProvider = { store.settings.value.displayName.ifBlank { android.os.Build.MODEL } },
            onCallFinished = { log -> store.addCallLog(log) }
        )
    }

    override fun onTerminate() {
        callManager.destroy()
        transport.destroy()
        super.onTerminate()
    }
}
