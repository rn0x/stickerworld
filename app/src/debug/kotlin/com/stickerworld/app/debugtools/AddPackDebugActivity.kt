package com.stickerworld.app.debugtools

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import com.stickerworld.core.whatsapp.WhatsAppGateway
import com.stickerworld.core.whatsapp.WhatsAppPack
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Debug-only launcher for the WhatsApp add-pack flow. WhatsApp requires
 * startActivityForResult, and it reports a validation failure as a result
 * extra instead of showing a message, so this harness logs both.
 */
@AndroidEntryPoint
class AddPackDebugActivity : ComponentActivity() {
    @Inject
    lateinit var gateway: WhatsAppGateway

    private var identifier: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        identifier = intent.getStringExtra(EXTRA_IDENTIFIER).orEmpty()
        val packName = intent.getStringExtra(EXTRA_NAME).orEmpty()
        val addIntent =
            gateway.createAddIntent(
                WhatsAppPack(
                    identifier = identifier,
                    name = packName,
                    authority = gateway.providerAuthority(),
                ),
            )
        if (identifier.isBlank() || addIntent == null) {
            Log.i(TAG, "launch identifier=$identifier intent=$addIntent")
            finish()
            return
        }
        Log.i(TAG, "launch identifier=$identifier name=$packName")
        startActivityForResult(addIntent, REQUEST_ADD)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ) {
        super.onActivityResult(requestCode, resultCode, data)
        val extras =
            data
                ?.extras
                ?.keySet()
                ?.joinToString(separator = " | ") { key -> "$key=${data.extras?.get(key)}" }
                .orEmpty()
        Log.i(
            TAG,
            "result request=$requestCode code=$resultCode extras=[$extras] whitelist=${gateway.checkWhitelist(
                gateway.providerAuthority(),
                identifier,
            )}",
        )
        finish()
        overridePendingTransition(0, 0)
    }

    companion object {
        private const val TAG = "AddPackDebug"
        private const val REQUEST_ADD = 7_001
        private const val EXTRA_IDENTIFIER = "identifier"
        private const val EXTRA_NAME = "name"
    }
}
