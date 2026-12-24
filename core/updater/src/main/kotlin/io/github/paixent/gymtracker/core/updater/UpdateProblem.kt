package io.github.paixent.gymtracker.core.updater

import androidx.annotation.StringRes

/** Alles, was bei einem Update schiefgehen kann, mit dem Text für den Bildschirm. */
enum class UpdateProblem(@StringRes val text: Int) {
    NO_CONNECTION(R.string.updater_no_connection),
    UNTRUSTED_ADDRESS(R.string.updater_untrusted_address),
    DOWNLOAD_UNAVAILABLE(R.string.updater_download_unavailable),
    DOWNLOAD_INTERRUPTED(R.string.updater_download_interrupted),
    STORAGE_FULL(R.string.updater_storage_full),
    WRONG_CHECKSUM(R.string.updater_wrong_checksum),
    UNREADABLE_APK(R.string.updater_unreadable_apk),
    WRONG_PACKAGE(R.string.updater_wrong_package),
    NOT_NEWER(R.string.updater_not_newer),
    WRONG_VERSION(R.string.updater_wrong_version),
    WRONG_SIGNATURE(R.string.updater_wrong_signature),
    INSTALL_CANCELLED(R.string.updater_install_cancelled),
    INSTALL_BLOCKED(R.string.updater_install_blocked),
    DEVELOPER_NOT_VERIFIED(R.string.updater_developer_not_verified),
    VERIFICATION_OFFLINE(R.string.updater_verification_offline),
    INSTALL_SIGNATURE(R.string.updater_install_signature),
    INSTALL_INVALID(R.string.updater_install_invalid),
    INSTALL_INCOMPATIBLE(R.string.updater_install_incompatible),
    INSTALL_TIMEOUT(R.string.updater_install_timeout),
    INSTALL_FAILED(R.string.updater_install_failed),
}
