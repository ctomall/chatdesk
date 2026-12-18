package com.ctomall.chatdesk

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent

class MainActivity : ComponentActivity() {
    private lateinit var store: ChatDeskStore
    private lateinit var updateController: UpdateController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = ChatDeskStore(applicationContext)
        updateController = UpdateController(applicationContext)
        setContent {
            ChatDeskApp(
                store = store,
                updateController = updateController,
                onExit = { finish() }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        if (::updateController.isInitialized) {
            updateController.onResume()
        }
    }
}
