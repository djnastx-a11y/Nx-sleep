package com.nx.sleep

import android.Manifest
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationTest {
    private val perms: GrantPermissionRule = if (Build.VERSION.SDK_INT >= 33)
        GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS) else GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO)
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(perms).around(compose)

    @Before fun skipOnboarding() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as NxSleepApp
        runBlocking { app.settings.update { it.copy(onboardingDone = true) } }
    }

    @Test fun everyTabOpensItsScreen() {
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Démarrer ma nuit").fetchSemanticsNodes().isNotEmpty() }
        val expected = mapOf("analysis" to "Analyse", "library" to "Sons de vos nuits", "history" to "Historique", "settings" to "Paramètres", "home" to "Démarrer ma nuit")
        for ((route, text) in expected) {
            compose.onNodeWithTag("tab_$route").performClick()
            compose.waitForIdle()
            compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
        }
    }

    @Test fun permissionsAreReportedAsGrantedInSettings() {
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Démarrer ma nuit").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("tab_settings").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Accordée").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Paramètres").assertIsDisplayed()
    }
}
