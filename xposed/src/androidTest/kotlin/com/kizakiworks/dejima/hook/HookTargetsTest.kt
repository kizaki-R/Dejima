package com.kizakiworks.dejima.hook

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kizakiworks.dejima.prefs.HookConfig
import dalvik.system.PathClassLoader
import io.github.libxposed.api.XposedInterface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.lang.reflect.Method
import java.lang.reflect.Proxy

/**
 * Looks up every hook target in the real system code of this Android version, without a hook framework. Run with
 * `am instrument --no-hidden-api-checks`.
 */
@RunWith(AndroidJUnit4::class)
class HookTargetsTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val loader = PathClassLoader("/system/framework/services.jar", javaClass.classLoader)
    private val hooked = mutableListOf<Method>()
    private var config = HookConfig()

    /** Records what would be hooked. */
    private val framework = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(XposedInterface::class.java)) { _, method, args ->
        when (method.name) {
            "hook" -> {
                hooked += args[0] as Method
                Proxy.newProxyInstance(javaClass.classLoader, arrayOf(XposedInterface.HookBuilder::class.java)) { self, step, _ ->
                    if (step.name == "intercept") null else self
                }
            }
            "getApiVersion" -> 102
            "getRemotePreferences" -> context.getSharedPreferences("test", 0)
            else -> null
        }
    } as XposedInterface

    private fun install(hook: SystemHook): List<String> {
        hooked.clear()
        val runtime = HookRuntime(framework)
        runtime.accept(config.copy(revision = 1))
        hook.install(runtime, loader)
        val names = hooked.map { "${it.declaringClass.simpleName}.${it.name}/${it.parameterCount}" }
        android.util.Log.i("DejimaTest", "${hook.flag}: $names ${runtime.status(false).notes}")
        return names
    }

    @Test fun broadcastEntryExists() = assertTrue(install(PushWakeHook(Callers())).any { "broadcastIntent" in it })

    @Test fun markerSourceExists() = assertTrue(install(CnMarkerHook()).isNotEmpty())

    @Test fun settingsAndAccessibilityExist() {
        val found = install(SettingsHook(Callers(), { true }, {}, { "" }))
        listOf("Transport.call", "Transport.query", "AccessibilityManagerService.getEnabledAccessibilityServiceList").forEach { wanted ->
            assertTrue("$wanted not in $found", found.any { it.startsWith(wanted) })
        }
    }

    /** The answers we rewrite must still look the way the rules expect. */
    @Test fun settingsAnswersHaveTheExpectedShape() {
        context.contentResolver.query(Uri.parse("content://settings/global/adb_enabled"), null, null, null, null).use { c: Cursor? ->
            assertTrue(c!!.columnNames.toList().containsAll(listOf("name", "value")))
        }
        val list = context.contentResolver.call(Uri.parse("content://settings"), "LIST_global", null, Bundle())
        assertTrue(list!!.getStringArrayList("result_settings_list")!!.any { it.startsWith("adb_enabled=") })
        assertEquals("1", Settings.Global.getString(context.contentResolver, "adb_enabled"))
    }
}
