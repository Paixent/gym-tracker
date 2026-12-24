package io.github.paixent.gymtracker.core.updater

import android.app.Application
import android.content.pm.PackageInfo
import android.content.pm.Signature
import android.content.pm.SigningInfo
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import java.io.File

/** Android 8 liest Zertifikate über einen anderen Weg als Android 9 und neuer. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [26, 36])
class PackageApkVerifierTest {
    @get:Rule val temporary = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val release = Release(AppVersion(1, 2, 0), "", "https://github.com/a.apk", 3, "0".repeat(64))
    private lateinit var file: File

    @Before
    fun setUp() {
        file = temporary.newFile("gym-tracker-1.2.0.apk").apply { writeText("apk") }
        val installed = shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName)
        installed.fill(versionCode = 1_001_000, OUR_CERTIFICATE)
    }

    private fun PackageInfo.fill(versionCode: Long, vararg certificates: String) {
        val signers = certificates.map(::Signature).toTypedArray()
        if (Build.VERSION.SDK_INT >= 28) {
            longVersionCode = versionCode
            signingInfo = Shadow.newInstanceOf(SigningInfo::class.java).also { shadowOf(it).setSignatures(signers) }
        } else {
            @Suppress("DEPRECATION")
            this.versionCode = versionCode.toInt()
            @Suppress("DEPRECATION")
            signatures = signers
        }
    }

    private fun verify(
        packageName: String = context.packageName,
        versionCode: Long = 1_002_000,
        vararg certificates: String = arrayOf(OUR_CERTIFICATE),
    ): UpdateProblem? {
        val archive = PackageInfo().apply {
            this.packageName = packageName
            fill(versionCode, *certificates)
        }
        shadowOf(context.packageManager).setPackageArchiveInfo(file.path, archive)
        return runBlocking { PackageApkVerifier(context).verify(file, release) }
    }

    private fun assertRefused(expected: UpdateProblem, actual: UpdateProblem?) {
        assertEquals(expected, actual)
        assertTrue("Datei gelöscht", !file.exists())
    }

    @Test
    fun `our newer app is accepted and kept`() {
        assertNull(verify())
        assertTrue(file.exists())
    }

    @Test
    fun `unreadable file is refused`() {
        val problem = runBlocking { PackageApkVerifier(context).verify(file, release) }
        assertRefused(UpdateProblem.UNREADABLE_APK, problem)
    }

    @Test
    fun `other package is refused`() {
        assertRefused(UpdateProblem.WRONG_PACKAGE, verify(packageName = context.packageName + ".debug"))
    }

    @Test
    fun `same version is refused`() {
        assertRefused(UpdateProblem.NOT_NEWER, verify(versionCode = 1_001_000))
    }

    @Test
    fun `downgrade is refused`() {
        assertRefused(UpdateProblem.NOT_NEWER, verify(versionCode = 1_000_999))
    }

    @Test
    fun `version other than announced is refused`() {
        assertRefused(UpdateProblem.WRONG_VERSION, verify(versionCode = 1_003_000))
    }

    @Test
    fun `foreign certificate is refused`() {
        assertRefused(UpdateProblem.WRONG_SIGNATURE, verify(certificates = arrayOf(FOREIGN_CERTIFICATE)))
    }

    @Test
    fun `additional certificate is refused`() {
        assertRefused(
            UpdateProblem.WRONG_SIGNATURE,
            verify(certificates = arrayOf(OUR_CERTIFICATE, FOREIGN_CERTIFICATE)),
        )
    }

    @Test
    fun `missing signature is refused`() {
        assertRefused(UpdateProblem.WRONG_SIGNATURE, verify(certificates = arrayOf()))
    }

    @Test
    fun `missing signatures on both sides do not count as equal`() {
        shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName).fill(1_001_000)
        assertRefused(UpdateProblem.WRONG_SIGNATURE, verify(certificates = arrayOf()))
    }

    private companion object {
        const val OUR_CERTIFICATE = "a1b2c3"
        const val FOREIGN_CERTIFICATE = "d4e5f6"
    }
}
