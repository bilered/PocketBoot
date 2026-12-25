package com.pocketboot.app

import org.junit.Assert.assertEquals
import org.junit.Test

class EngineUpdateButtonStateTest {

    @Test
    fun resolveEngineUpdateState_handlesAllFourStates() {
        assertEquals(
            EngineUpdateUiState.MISSING,
            ShellUtils.resolveEngineUpdateState(
                installedReady = false,
                installedVersion = "",
                latestRemoteVersion = "1.1.05"
            )
        )
        assertEquals(
            EngineUpdateUiState.CHECK_NEEDED,
            ShellUtils.resolveEngineUpdateState(
                installedReady = true,
                installedVersion = "1.1.05",
                latestRemoteVersion = ""
            )
        )
        assertEquals(
            EngineUpdateUiState.UPDATE_AVAILABLE,
            ShellUtils.resolveEngineUpdateState(
                installedReady = true,
                installedVersion = "1.1.04",
                latestRemoteVersion = "1.1.05"
            )
        )
        assertEquals(
            EngineUpdateUiState.UP_TO_DATE,
            ShellUtils.resolveEngineUpdateState(
                installedReady = true,
                installedVersion = "1.1.05",
                latestRemoteVersion = "1.1.05"
            )
        )
        assertEquals(
            EngineUpdateUiState.UP_TO_DATE,
            ShellUtils.resolveEngineUpdateState(
                installedReady = true,
                installedVersion = "1.1.06",
                latestRemoteVersion = "1.1.05"
            )
        )
    }
}
