package tc.app

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.play.SufferingMode
import tc.engine.play.WrapMode
import tc.engine.sim.Personality

/** APP-112, APP-125: Options in groups (folding in portrait, two panes in landscape), the Developer group, and Reset putting every setting back. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class OptionsTest {
    @get:Rule val rule = createComposeRule()
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Before fun fresh() { Settings.resetAll(ctx); OptionGroups.reset() }
    @After fun clean() { Settings.resetAll(ctx); OptionGroups.reset(); Avatars.forTest = null }

    /** Every setting [Settings] exposes, by getter name (the two constant lists left out). */
    private fun snapshot(): Map<String, Any?> = Settings::class.java.declaredMethods
        .filter { it.parameterCount == 0 && it.name.startsWith("get") && !java.lang.reflect.Modifier.isStatic(it.modifiers) && it.name !in setOf("getEND_PAUSES", "getLANGUAGES") }
        .associate { it.name to it.invoke(Settings) }

    @Test fun resetPutsEverySettingBack() {
        val defaults = snapshot()
        assertTrue("mapAnalysis is a setting", "getMapAnalysis" in defaults)
        assertEquals(false, Settings.mapAnalysis)
        assertEquals("APP-281: off at first", false, Settings.diceTools)
        Settings.setLanguage("es"); Settings.setPace(0.5); Settings.setEndPause(2000); Settings.setAskBlessing(false); Settings.setChargeWrap(WrapMode.NEVER)
        Settings.setSuffering(SufferingMode.SIN); Settings.setShowTimings(true); Settings.setMapAnalysis(true); Settings.setDiceTools(true); Settings.setDiceAnimation(false); Settings.setAskEvade(false)
        Settings.setAskBloodFrenzy(false); Settings.setAskBloodOnTests(false); Settings.setConfirmLeave(false); Settings.setCameraFollow(false); Settings.setMarkerPips(true)
        Settings.setEffectIcons(2); Settings.setShowUnavailableKit(false); Settings.setSeeThrough(0); Settings.setTerrainByHeight(false); Settings.setFollowShot(2); Settings.setShowCover(false); Settings.setShowAllAuras(true)
        Settings.setKeepAwake(false); Settings.setBatterySaver(true); Settings.setImmersive(false); Settings.setLandscape(true); Settings.setStyle(Personality.AGGRESSIVE); Settings.setDucats(900)
        Settings.setSimGames(1000); Settings.setQuickDucats(800); Settings.setSideColor("teal"); Settings.setAvatar("court/desecrated-saint"); Settings.setSkipCurtain(true); Settings.setUnitSound(3); Settings.setUiSound(0)
        val changed = snapshot()
        // a new setting that this test does not change shows here: add its setter above
        assertEquals("settings this test leaves at their default", emptyList<String>(), defaults.keys.filter { defaults[it] == changed[it] })
        Settings.load(ctx)
        assertEquals("saved, so a restart keeps them", changed, snapshot())
        Settings.resetAll(ctx)
        assertEquals(defaults, snapshot())
    }

    /** APP-125: portrait keeps the folding groups, one open at a time: opening one closes the other. */
    @Test @Config(qualifiers = "w411dp-h891dp") fun portraitOpensOneGroupAtATime() {
        rule.setContent { TcTheme { OptionsScreen {} } }
        assertTrue(OptionGroups.isOpen("language"))
        rule.onNodeWithTag("options.choice.language").assertExists()
        rule.onAllNodesWithText("Ask before spending Blessing Markers").assertCountEquals(0)
        rule.onNodeWithTag("options.group.developer").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Show timings").assertExists()
        rule.onNodeWithText("Dice tools in a match").assertExists()
        rule.onAllNodesWithTag("options.choice.language").assertCountEquals(0)
        rule.onNodeWithTag("options.group.prompts").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Ask before spending Blessing Markers").assertExists()
        rule.onAllNodesWithText("Show timings").assertCountEquals(0)
        assertTrue(OptionGroups.isOpen("prompts") && !OptionGroups.isOpen("developer") && !OptionGroups.isOpen("language"))
        // a tap on the open group's header closes it
        rule.onNodeWithTag("options.group.prompts").performClick()
        rule.waitForIdle()
        assertEquals(null, OptionGroups.current)
    }

    /** APP-125: landscape shows the group names on the left and the chosen group's rows on the right; a choice is a drop-down that saves. */
    @Test @Config(qualifiers = "w891dp-h411dp-land") fun landscapeShowsTheChosenGroupBesideTheNames() {
        rule.setContent { TcTheme { OptionsScreen {} } }
        for (id in listOf("language", "prompts", "view", "pace", "display", "defaults", "saved", "developer", "about")) rule.onNodeWithTag("options.group.$id").assertIsDisplayed()
        val names = rule.onNodeWithTag("options.group.pace").fetchSemanticsNode().boundsInRoot
        rule.onNodeWithTag("options.group.pace").performClick()
        rule.waitForIdle()
        val rows = rule.onNodeWithTag("options.rows").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("rows $rows right of the names $names", rows.left >= names.right)
        rule.onNodeWithTag("options.choice.speed").performClick()
        rule.onNodeWithText("Fast").performClick()
        rule.waitForIdle()
        assertEquals(0.5, Settings.pace, 0.0)
        // a tap on the open tab keeps it open
        rule.onNodeWithTag("options.group.pace").performClick()
        assertTrue(OptionGroups.isOpen("pace"))
    }

    /** APP-244: the two volumes are saved, and picking one plays a sample at it. */
    @Test @Config(qualifiers = "w891dp-h411dp-land") fun aVolumeIsSavedAndHeard() {
        val out = FakeSounds(); Sounds.out = out; Sounds.fresh()
        try {
            rule.setContent { TcTheme { OptionsScreen {} } }
            rule.onNodeWithTag("options.group.pace").performClick()
            rule.waitForIdle()
            rule.onNodeWithTag("options.choice.unitSound").performScrollTo().performClick()
            rule.onNodeWithText("High").performClick()
            rule.waitForIdle()
            assertEquals(3, Settings.unitSound); assertEquals(2, Settings.uiSound)
            assertEquals(1f, out.played.single { it.cue == "slash" }.volume)
            Settings.setUiSound(0); Settings.load(ctx)
            assertEquals(3 to 0, Settings.unitSound to Settings.uiSound)
        } finally { Sounds.out = null }
    }

    /** APP-206: Options > Display > Battery saver is off until it is switched on, and is saved. */
    @Test fun batterySaverShowsAndSaves() {
        rule.setContent { TcTheme { OptionsScreen {} } }
        assertEquals(false, Settings.batterySaver)
        rule.onNodeWithTag("options.group.display").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Battery saver").assertExists()
        Settings.setBatterySaver(true)
        Settings.load(ctx)
        assertEquals(true, Settings.batterySaver)
        Settings.resetAll(ctx)
        assertEquals(false, Settings.batterySaver)
    }

    @Test fun yourColourRowShowsAndSaves() {
        rule.setContent { TcTheme { OptionsScreen {} } }
        rule.onNodeWithTag("options.group.view").performScrollTo().performClick()
        rule.onNodeWithTag("sideColor.teal").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals("teal", Settings.sideColor)
        assertEquals(SideColors.of("orange").color, SideColors.theirs)
        rule.onNodeWithTag("sideColor.opponent").assertExists()
        Settings.resetAll(ctx)
        assertEquals("blue", Settings.sideColor)
    }

    /** APP-135: Options > Your avatar shows the current pick, "Change" opens the picker and a figure picked there is saved; "Your leader" goes back to none. */
    @Test fun yourAvatarRowShowsAndSaves() {
        rule.setContent { TcTheme { OptionsScreen {} } }
        rule.onNodeWithTag("options.group.view").performScrollTo().performClick()
        assertEquals(null, Settings.avatar)
        Avatars.forTest = listOf(Avatar("court", "desecrated-saint"), Avatar("sultanate", "janissary"))
        rule.onNodeWithTag("avatar.change").performScrollTo().performClick()
        rule.waitForIdle()
        val first = Avatars.all(ctx).first { it.folder == Avatars.factions(Avatars.all(ctx)).first() }
        rule.onNodeWithTag("avatar." + first.key).performClick()
        rule.waitForIdle()
        assertEquals(first.key, Settings.avatar)
        rule.onNodeWithTag("avatar.current").assertExists()
        rule.onNodeWithTag("avatar.change").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("avatar.leader").performClick()
        rule.waitForIdle()
        assertEquals(null, Settings.avatar)
        Settings.setAvatar(first.key)
        Settings.resetAll(ctx)
        assertEquals(null, Settings.avatar)
    }
}
