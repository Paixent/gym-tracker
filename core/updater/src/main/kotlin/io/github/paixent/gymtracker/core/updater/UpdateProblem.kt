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
}
