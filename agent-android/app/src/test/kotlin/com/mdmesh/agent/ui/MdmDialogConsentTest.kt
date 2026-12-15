package com.mdmesh.agent.ui

import android.widget.Button
import android.app.Application
import com.mdmesh.agent.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MdmDialogConsentTest {
    @Test fun `confirmation and lifecycle dismissal never invoke the consent cancellation`() {
        val activity = DialogHost.activity()
        val slot = DialogSlot("consent")
        var accepted = 0
        var declined = 0
        fun dialog() = MdmDialog.create(activity, MdmDialog.Spec("Support", "Accept", cancel = "Decline")) {
            accepted++
            it.dismiss()
        }.also { it.setOnCancel { declined++ } }
        slot.show("consent", dialog())
        slot.dismiss()
        DialogHost.idle()
        assertEquals(0, declined)
        slot.show("consent", dialog())
        DialogHost.showing().findViewById<Button>(R.id.mdm_dialog_confirm).performClick()
        DialogHost.idle()
        assertEquals(1, accepted)
        assertEquals(0, declined)
        slot.show("consent", dialog())
        DialogHost.showing().cancel()
        DialogHost.idle()
        assertEquals(1, declined)
        activity.finish()
    }
}
