package com.pocketboot.app

import org.junit.Assert.assertEquals
import org.junit.Test

class BuildRecipeSerializationTest {

    @Test
    fun encodeAndParseBuildRecipes_roundTripsCleanly() {
        val input = listOf(
            BuildRecipe(
                id = "r1",
                name = "Win11 Tech USB",
                schemeName = PartitionScheme.GPT.name,
                bypassRequirements = true,
                bypassMicrosoftAccount = true,
                disableDataCollection = true,
                disableBitLocker = false,
                disableSponsoredApps = true,
                skipWifiSetup = true,
                qolImprovements = true,
                autoMountAfterBuild = true,
                driverPackNames = listOf("Intel-VMD", "Realtek-LAN"),
                winUtilJson = "{\"classicContextMenu\":true}"
            )
        )
        val encoded = AppPrefs.encodeBuildRecipesJson(input).toString()
        val parsed = AppPrefs.parseBuildRecipesJson(encoded)
        assertEquals(1, parsed.size)
        assertEquals("Win11 Tech USB", parsed[0].name)
        assertEquals(listOf("Intel-VMD", "Realtek-LAN"), parsed[0].driverPackNames)
        assertEquals(true, parsed[0].autoMountAfterBuild)
        assertEquals(false, parsed[0].disableBitLocker)
    }
}
