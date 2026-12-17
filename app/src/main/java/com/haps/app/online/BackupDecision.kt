package com.haps.app.online

internal enum class BackupDecision { DOWNLOAD, UPLOAD, CURRENT, CONFLICT, OTHER_ACCOUNT }

internal fun backupDecision(server: Int, local: Int, owner: Int, account: Int, empty: Boolean, dirty: Boolean): BackupDecision {
    val belongsElsewhere = owner != 0 && owner != account && !empty
    val baseline = if (owner == account) local else 0
    return when {
        empty && server > 0 && (owner != account || local != server) -> BackupDecision.DOWNLOAD
        belongsElsewhere && server == 0 -> BackupDecision.OTHER_ACCOUNT
        belongsElsewhere -> BackupDecision.CONFLICT
        server == baseline -> if (dirty && !empty) BackupDecision.UPLOAD else BackupDecision.CURRENT
        !dirty && owner == account -> BackupDecision.DOWNLOAD
        else -> BackupDecision.CONFLICT
    }
}
