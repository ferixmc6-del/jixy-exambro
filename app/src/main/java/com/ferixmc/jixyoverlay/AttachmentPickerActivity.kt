package com.ferixmc.jixyoverlay

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity

class AttachmentPickerActivity : ComponentActivity() {
    private val pickImage = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data
            if (uri != null) {
                try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
                val service = Intent(this, com.ferixmc.jixyoverlay.overlay.OverlayService::class.java)
                    .setAction(com.ferixmc.jixyoverlay.overlay.OverlayService.ACTION_ADD_ATTACHMENT)
                    .setData(uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                startService(service)
            }
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val getContent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "image/*"
            addCategory(Intent.CATEGORY_OPENABLE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try { pickImage.launch(getContent) } catch (_: Exception) {
            Toast.makeText(this, "Tidak ada aplikasi pemilih gambar.", Toast.LENGTH_LONG).show()
            finish()
        }
    }
}
