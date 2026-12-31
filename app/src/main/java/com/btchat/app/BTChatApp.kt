package com.btchat.app

import android.app.Application
import com.btchat.app.calling.CallManager
import com.btchat.app.data.ChatStore
import com.btchat.app.transport.BluetoothTransportManager
import com.btchat.app.transport.WifiTransportManager

class BTChatApp : Application() {

    lateinit var store: ChatStore
        private set

    lateinit var btTransport: BluetoothTransportManager
        private set

    lateinit var wifiTransport: WifiTransportManager
        private set

    lateinit var callManager: CallManager
        private set

    override fun onCreate() {
        super.onCreate()
        store = ChatStore(this)
        btTransport = BluetoothTransportManager(
            context = this,
            localNameProvider = { store.settings.value.displayName.ifBlank { android.os.Build.MODEL } }
        )
        wifiTransport = WifiTransportManager(
            context = this,
            localIdProvider = { store.settings.value.wifiId },
            localNameProvider = { store.settings.value.displayName.ifBlank { android.os.Build.MODEL } },
            relayHostProvider = { store.settings.value.relayHost },
            relayPortProvider = { store.settings.value.relayPort }
        )
        callManager = CallManager(
            context = this,
            btTransport = btTransport,
            wifiTransport = wifiTransport,
            localNameProvider = { store.settings.value.displayName.ifBlank { android.os.Build.MODEL } },
            onCallFinished = { log -> store.addCallLog(log) }
        )
    }

    override fun onTerminate() {
        callManager.destroy()
        btTransport.destroy()
        wifiTransport.destroy()
        super.onTerminate()
    }
}
