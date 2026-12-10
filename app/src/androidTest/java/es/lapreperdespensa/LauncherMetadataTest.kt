package es.lapreperdespensa

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LauncherMetadataTest {
    @Test fun launcherHasRequestedNameAndIcon() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val packageManager = context.packageManager
        val intent = packageManager.getLaunchIntentForPackage(context.packageName)
        assertNotNull(intent)
        val activity = packageManager.getActivityInfo(intent!!.component!!, 0)
        assertEquals("La Preperdespensa", activity.loadLabel(packageManager).toString())
        assertNotNull(activity.loadIcon(packageManager))
    }
}
