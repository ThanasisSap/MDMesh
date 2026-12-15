package com.mdmesh.agent

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.mdmesh.core.support.RemoteSupportManager
import com.mdmesh.core.support.RustDeskManagement
import com.mdmesh.core.sync.CheckInWorker
import com.mdmesh.agent.ui.DialogSlot
import com.mdmesh.agent.ui.MdmDialog
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Only an employee's notification interaction opens this non-exported foreground activity. */
@AndroidEntryPoint
class RemoteSupportActivity : ComponentActivity() {
    @Inject lateinit var support: RemoteSupportManager
    private var revision: String? = null
    private var launched = false
    private var reviewed = false
    private val dialogs = DialogSlot("supportDialog")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        revision = intent.getStringExtra("revision")
        if (revision == null) { finish(); return }
        launched = savedInstanceState?.getBoolean("launched") == true
        dialogs.restore(savedInstanceState)
    }
    override fun onPostResume() {
        super.onPostResume()
        if (isFinishing || launched || reviewed) return
        reviewed = true
        dialogs.takeRestored()
        when (intent.getStringExtra("action")) {
            "accept" -> decide(true)
            "decline" -> decide(false)
            else -> {
                val dialog = MdmDialog.create(this, MdmDialog.Spec(
                    title = "Request Remote Support", message = "Allow RustDesk to request screen sharing?",
                    confirm = "Accept", cancel = "Decline",
                )) { it.dismiss(); decide(true) }
                dialog.setOnCancel { decide(false) }
                dialogs.show("consent", dialog)
            }
        }
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("launched", launched)
        dialogs.save(outState)
        super.onSaveInstanceState(outState)
    }
    override fun onDestroy() {
        dialogs.dismiss()
        super.onDestroy()
    }
    @Suppress("DEPRECATION") // RustDesk's managed IPC explicitly requires startActivityForResult(intent, 614).
    private fun decide(accept: Boolean) {
        val id = revision ?: return
        if (support.decide(id, accept)) {
            try {
                launched = true
                startActivityForResult(RustDeskManagement.supportIntent(), REQUEST_CODE)
                support.launched(id, true)
            } catch (_: RuntimeException) {
                support.launched(id, false)
                finish()
            }
        } else finish()
        CheckInWorker.scheduleNow(this)
    }
    @Deprecated("Legacy RustDesk activity contract")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CODE) {
            // Result codes are not screen-sharing evidence. A fresh check-in reads /status.
            CheckInWorker.scheduleNow(this)
            finish()
        }
    }
    companion object { private const val REQUEST_CODE = 614 }
}
