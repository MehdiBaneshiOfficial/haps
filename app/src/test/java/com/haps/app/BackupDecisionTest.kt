package com.haps.app

import com.haps.app.online.BackupDecision
import com.haps.app.online.backupDecision
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupDecisionTest {
    @Test fun reinstallRestoresBeforeUploadingEvenWhenDirty() {
        assertEquals(BackupDecision.DOWNLOAD, backupDecision(9, 0, 0, 4, empty = true, dirty = true))
    }

    @Test fun anotherAccountCannotUploadLocalData() {
        assertEquals(BackupDecision.OTHER_ACCOUNT, backupDecision(0, 2, 4, 5, empty = false, dirty = true))
    }

    @Test fun newerServerRevisionAndUnsavedLocalEditsRequireAChoice() {
        assertEquals(BackupDecision.CONFLICT, backupDecision(9, 8, 4, 4, empty = false, dirty = true))
        assertEquals(BackupDecision.DOWNLOAD, backupDecision(9, 8, 4, 4, empty = false, dirty = false))
    }

    @Test fun matchingRevisionUploadsOnlyDirtyLocalContent() {
        assertEquals(BackupDecision.UPLOAD, backupDecision(8, 8, 4, 4, empty = false, dirty = true))
        assertEquals(BackupDecision.CURRENT, backupDecision(8, 8, 4, 4, empty = true, dirty = true))
    }
}
