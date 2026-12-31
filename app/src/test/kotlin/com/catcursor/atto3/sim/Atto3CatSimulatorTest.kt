package com.catcursor.atto3.sim

import com.catcursor.atto3.model.Atto3Presets
import com.catcursor.atto3.model.CatAnimState
import com.catcursor.atto3.model.CatBreed
import com.catcursor.atto3.model.CatHomeStyle
import com.catcursor.atto3.model.CatSettings
import com.catcursor.atto3.model.EdgeMode
import com.catcursor.atto3.model.LedgeScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class Atto3CatSimulatorTest {

    @Test
    fun homeModeEnablesCardLedges_whileDrivingModeFiltersThemOut() {
        val sim = Atto3CatSimulator(1280f, 660f, density = 1.5f, random = Random(42))
        sim.applySettings(CatSettings(edgeMode = EdgeMode.AUTO))

        sim.setDrivingSafeMode(false)
        val homeIds = sim.activeLedges().map { it.id }.toSet()
        assertTrue(homeIds.contains("maps-top"))
        assertTrue(homeIds.contains("ytmusic-top"))
        assertTrue(homeIds.contains("car-hood"))
        assertTrue(homeIds.contains("floor"))
        assertFalse(homeIds.contains("screen-top"))

        sim.setDrivingSafeMode(true)
        val driveIds = sim.activeLedges().map { it.id }.toSet()
        assertFalse(driveIds.contains("maps-top"))
        assertFalse(driveIds.contains("ytmusic-top"))
        assertTrue(driveIds.contains("screen-top"))
        assertTrue(driveIds.contains("floor"))
    }

    @Test
    fun enteringFullscreenAppForcesCatOffHomeCardOntoFloor() {
        val sim = Atto3CatSimulator(1280f, 660f, density = 1.5f, random = Random(7))
        sim.applySettings(CatSettings(edgeMode = EdgeMode.AUTO))
        val mapsLedge = Atto3Presets.defaultLandscapeLedges().first { it.id == "maps-top" }
        sim.startJumpTo(mapsLedge.x1Px(1280f) + 80f, mapsLedge.yPx(660f), mapsLedge.id)
        // Finish jump onto Maps card
        repeat(90) { sim.step(0.016f) }
        assertEquals("maps-top", sim.currentLedgeId)

        // User opens Google Maps fullscreen -> UsageStats triggers drivingSafeMode = true
        sim.setDrivingSafeMode(true)
        repeat(100) { sim.step(0.016f) }
        assertEquals("floor", sim.currentLedgeId)
        assertTrue(sim.inDrivingSafeMode)
    }

    @Test
    fun draggingCatNearHomeEntersSleepAndPersistsInAllFiveStyles() {
        val sim = Atto3CatSimulator(1280f, 660f, density = 1.5f, random = Random(99))
        for (style in CatHomeStyle.entries) {
            sim.applySettings(CatSettings(homeEnabled = true, homeStyle = style))
            sim.wakeFromHome(jumpToFloor = false)
            val (bx, by) = sim.homeBedCenterPx()

            sim.onCatDragStart()
            sim.onCatDragMove(bx, by + 12f, deltaX = 8f)
            assertTrue("Should detect drop zone for $style", sim.homeDropReady)
            sim.onCatDragEnd()

            assertTrue("Should enter home $style", sim.inHome)
            assertEquals(CatAnimState.SLEEP, sim.animState)
        }
    }

    @Test
    fun rotationLandscapeToPortraitSelectsPortraitLedgesAndClampsPosition() {
        val sim = Atto3CatSimulator(1280f, 660f, density = 1.5f, random = Random(12))
        assertTrue(sim.isLandscape)

        sim.onViewportResized(720f, 1200f)
        assertFalse(sim.isLandscape)
        assertTrue(sim.catX in 0f..720f)
        assertTrue(sim.catY in 0f..1200f)
        val portIds = sim.activeLedges().map { it.id }
        assertTrue(portIds.contains("p-top-card") || portIds.contains("p-screen-top"))
    }

    @Test
    fun topEdgeAutoDuck_keepsHeadInsideTopFrameDuringWalkAndJump() {
        val sim = Atto3CatSimulator(1280f, 720f, density = 1.5f, random = Random(3))
        sim.applySettings(CatSettings(edgeMode = EdgeMode.HOME_LEDGES, autoDuckTopEdge = true))
        val topLedge = Atto3Presets.defaultLandscapeLedges().first { it.id == "maps-top" }

        sim.startJumpTo(topLedge.x1Px(1280f) + 120f, topLedge.yPx(720f), topLedge.id)
        for (i in 0..80) {
            sim.step(0.016f)
            assertTrue("Cat head clipped above top frame at step $i: headY=${sim.effectiveHeadTopY()}", sim.effectiveHeadTopY() >= -2f)
        }
        assertTrue("Expected cat to auto-duck at top edge, duck=${sim.topDuckAmount}", sim.topDuckAmount > 0.5f)
    }

    @Test
    fun bottomBarSafeGuard_keepsFloorAndDragPerchedAboveAcBar_andAllowsCustomLowering() {
        val sim = Atto3CatSimulator(1280f, 720f, density = 1.5f, random = Random(5))
        sim.applySettings(CatSettings(avoidBottomBar = true, bottomSafeYNorm = 0.895f))

        // Try dragging cat all the way down behind the AC bar when guarded at 89.5%
        sim.onCatDragStart()
        sim.onCatDragMove(600f, 715f, deltaX = 4f)
        sim.onCatDragEnd()
        repeat(60) { sim.step(0.016f) }

        val maxAllowedY = 720f * 0.895f + 1f
        assertTrue("Cat slipped behind bottom AC bar: catY=${sim.catY} vs max=$maxAllowedY", sim.catY <= maxAllowedY)

        // Car owner lowers floor & home down to 98.5% right onto their AC bar lip
        val loweredFloor = Atto3Presets.defaultLandscapeLedges().map {
            if (it.id == "floor") it.copy(yNorm = 0.985f) else it
        }
        sim.applySettings(
            CatSettings(
                avoidBottomBar = true,
                bottomSafeYNorm = 0.985f,
                homeYNorm = 0.985f,
                landscapeLedges = loweredFloor
            )
        )
        assertTrue("Expected floor/cat to lower near 98.5%: catY=${sim.catY}", sim.catY >= 720f * 0.975f)
        assertTrue("Expected Home to lower near 98.5%: homeY=${sim.homeY}", sim.homeY >= 720f * 0.975f)

        sim.rescueCat()
        assertTrue(sim.catY <= 720f * 0.985f + 1f)
    }

    @Test
    fun allTwelveBreedsAndCustomHaveValidSpriteKeysAndLabels() {
        assertTrue(CatBreed.entries.size == 13)
        for (breed in CatBreed.entries) {
            assertTrue(breed.labelTh.isNotBlank())
            assertNotNull(breed.spriteKey)
        }
    }
}
