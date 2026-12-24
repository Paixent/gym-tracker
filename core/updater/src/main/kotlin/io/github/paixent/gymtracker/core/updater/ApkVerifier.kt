package io.github.paixent.gymtracker.core.updater

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

internal interface ApkVerifier {
    /** Liefert `null`, wenn die Datei installiert werden darf. Sonst ist sie danach gelöscht. */
    suspend fun verify(file: File, release: Release): UpdateProblem?
}

/**
 * Prüft das Paket, bevor Android es zu sehen bekommt. Android prüft das meiste davon noch einmal, meldet Fehler aber
 * erst nach der Sicherung und ohne verständlichen Grund.
 */
internal class PackageApkVerifier(private val context: Context) : ApkVerifier {
    override suspend fun verify(file: File, release: Release): UpdateProblem? = withContext(Dispatchers.IO) {
        findProblem(file, release).also { if (it != null) file.delete() }
    }

    private fun findProblem(file: File, release: Release): UpdateProblem? {
        val packages = context.packageManager
        val installed = packages.getPackageInfo(context.packageName, SIGNATURE_FLAGS)
        val update = packages.getPackageArchiveInfo(file.path, SIGNATURE_FLAGS) ?: return UpdateProblem.UNREADABLE_APK
        val updateCode = PackageInfoCompat.getLongVersionCode(update)
        return when {
            update.packageName != context.packageName -> UpdateProblem.WRONG_PACKAGE
            updateCode <= PackageInfoCompat.getLongVersionCode(installed) -> UpdateProblem.NOT_NEWER
            updateCode != release.version.code.toLong() -> UpdateProblem.WRONG_VERSION
            update.signers().isEmpty() || update.signers() != installed.signers() -> UpdateProblem.WRONG_SIGNATURE
            else -> null
        }
    }

    @Suppress("DEPRECATION")
    private fun PackageInfo.signers(): Set<Signature> {
        val signers = if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners ?: signatures else signatures
        return signers.orEmpty().toSet()
    }

    private companion object {
        /** Android 9 liest die Zertifikate einer APK-Datei nur mit dem alten Flag. */
        @Suppress("DEPRECATION")
        val SIGNATURE_FLAGS = PackageManager.GET_SIGNATURES or
            if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else 0
    }
}
