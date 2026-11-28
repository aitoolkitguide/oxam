package com.example

import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import androidx.test.core.app.ApplicationProvider
import com.example.platform.app_discovery.InstalledAppDiscoveryManager
import com.example.security.OxamSecureStore
import com.example.service.OxamShieldRepository
import com.example.viewmodel.OxamViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OxamAppDiscoveryAndSelectionTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        OxamSecureStore(app).saveProtectedApps(emptyList())
        InstalledAppDiscoveryManager.clearIconCache()
    }

    @Test
    fun discoveryExcludesSelfAndSystemSettingsAndDeduplicatesPackages() {
        val pm = Shadows.shadowOf(app.packageManager)
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

        val socialApp = buildResolveInfo("com.social.demo", "Demo Social", isSystem = false)
        val socialDup = buildResolveInfo("com.social.demo", "Demo Social", isSystem = false)
        val selfApp = buildResolveInfo(app.packageName, "Oxam", isSystem = false)
        val settingsApp = buildResolveInfo("com.android.settings", "Settings", isSystem = true)
        val videoApp = buildResolveInfo("com.video.demo", "Demo Video", isSystem = false)

        pm.addResolveInfoForIntent(launcherIntent, socialApp)
        pm.addResolveInfoForIntent(launcherIntent, socialDup)
        pm.addResolveInfoForIntent(launcherIntent, selfApp)
        pm.addResolveInfoForIntent(launcherIntent, settingsApp)
        pm.addResolveInfoForIntent(launcherIntent, videoApp)

        val discovered = InstalledAppDiscoveryManager.discoverLaunchableApps(
            context = app,
            existingPackages = setOf("com.video.demo")
        )

        val packages = discovered.map { it.packageName }
        assertFalse(app.packageName in packages)
        assertFalse("com.android.settings" in packages)
        assertEquals(2, discovered.size)
        assertEquals(1, packages.count { it == "com.social.demo" })
        assertTrue(discovered.first { it.packageName == "com.video.demo" }.alreadyAdded)
        assertFalse(discovered.first { it.packageName == "com.social.demo" }.alreadyAdded)
    }

    @Test
    fun viewModelMultiSelectionAddsPersistsAndPreventsDuplicates() {
        val pm = Shadows.shadowOf(app.packageManager)
        val pkgA = "com.example.alpha"
        val pkgB = "com.example.beta"
        installLaunchablePackage(pm, pkgA, "Alpha App")
        installLaunchablePackage(pm, pkgB, "Beta App")

        val viewModel = OxamViewModel(app)
        // Simulate discovery list directly via PackageManager
        val discovered = InstalledAppDiscoveryManager.discoverLaunchableApps(app, emptySet())
        assertTrue(discovered.any { it.packageName == pkgA })
        assertTrue(discovered.any { it.packageName == pkgB })

        viewModel.loadInstalledApps()
        val deadline = System.currentTimeMillis() + 3_000L
        while (viewModel.uiState.value.appDiscoveryState != com.example.model.AppDiscoveryState.READY &&
            System.currentTimeMillis() < deadline
        ) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(25)
        }
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        viewModel.toggleDiscoveryPackage(pkgA)
        viewModel.toggleDiscoveryPackage(pkgB)
        assertEquals(setOf(pkgA, pkgB), viewModel.uiState.value.selectedDiscoveryPackages)

        val added = viewModel.confirmAddSelectedApps()
        assertTrue(added)
        assertEquals(2, viewModel.uiState.value.protectedApps.size)
        assertTrue(viewModel.uiState.value.selectedDiscoveryPackages.isEmpty())

        // Duplicate selection blocked
        viewModel.toggleDiscoveryPackage(pkgA)
        assertFalse(pkgA in viewModel.uiState.value.selectedDiscoveryPackages)

        // Remove app cleanly when session IDLE
        viewModel.removeProtectedApp(pkgA)
        assertEquals(1, viewModel.uiState.value.protectedApps.size)
        assertEquals(pkgB, viewModel.uiState.value.protectedApps.first().packageName)
        assertEquals(setOf(pkgB), OxamShieldRepository.config.value.selectedPackages)
    }

    private fun installLaunchablePackage(
        shadowPm: org.robolectric.shadows.ShadowPackageManager,
        pkg: String,
        label: String
    ) {
        val pkgInfo = android.content.pm.PackageInfo().apply {
            packageName = pkg
            applicationInfo = ApplicationInfo().apply {
                packageName = pkg
                name = label
                nonLocalizedLabel = label
            }
        }
        shadowPm.installPackage(pkgInfo)
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg)
        val info = buildResolveInfo(pkg, label, isSystem = false)
        shadowPm.addResolveInfoForIntent(launchIntent, info)
        shadowPm.addResolveInfoForIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), info)
    }

    private fun buildResolveInfo(pkg: String, label: String, isSystem: Boolean): ResolveInfo {
        val appInfo = ApplicationInfo().apply {
            packageName = pkg
            nonLocalizedLabel = label
            flags = if (isSystem) ApplicationInfo.FLAG_SYSTEM else 0
        }
        val activityInfo = ActivityInfo().apply {
            packageName = pkg
            name = "$pkg.MainActivity"
            applicationInfo = appInfo
            nonLocalizedLabel = label
        }
        return ResolveInfo().apply {
            this.activityInfo = activityInfo
            this.nonLocalizedLabel = label
        }
    }
}
