package dev.boomgar.lifetap

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewConfiguration
import dev.boomgar.lifetap.geometry.Pt
import dev.boomgar.lifetap.model.Game
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h916dp-mdpi")
class TableViewTest {
    private var game = Game.create()
    private var panel: Panel? = null
    private val activity by lazy { Robolectric.buildActivity(Activity::class.java).setup().get() }
    private val view by lazy {
        TableView(activity, { game }, { game = it }, { panel = it }).also {
            activity.setContentView(it)
            it.layout(0, 0, 412, 916)
        }
    }

    private fun layout() = TableLayout(game, 412f, 916f)

    private fun at(action: Action, seat: Int = 0) =
        layout().seats[seat].controls.first { it.action == action }.at

    private fun send(action: Int, p: Pt) {
        val time = SystemClock.uptimeMillis()
        val e = MotionEvent.obtain(time, time, action, p.x, p.y, 0)
        view.dispatchTouchEvent(e)
        e.recycle()
    }

    private fun tap(p: Pt) {
        send(MotionEvent.ACTION_DOWN, p)
        send(MotionEvent.ACTION_UP, p)
    }

    private fun hold(point: Pt) {
        send(MotionEvent.ACTION_DOWN, point)
        shadowOf(Looper.getMainLooper())
            .idleFor(ViewConfiguration.getLongPressTimeout() + 10L, TimeUnit.MILLISECONDS)
        send(MotionEvent.ACTION_UP, point)
    }

    private fun drag(from: Pt, to: Pt) {
        send(MotionEvent.ACTION_DOWN, from)
        send(MotionEvent.ACTION_MOVE, to)
        send(MotionEvent.ACTION_UP, to)
    }

    @Test
    fun tapAndHoldRespectEveryOrientationAndKeepZeroPlayable() {
        game = game.setStartingLife(0).start().dismissOpeningRoll()
        for (angle in 0 until 360 step 15) {
            game = game.update(1) { it.copy(rotation = angle, life = 0) }
            val seat = layout().seats.first()
            val above = seat.number + Pt(0f, -24f).rotate(angle.toFloat())
            val below = seat.number + Pt(0f, 24f).rotate(angle.toFloat())
            tap(below)
            assertEquals(-1, game.players.first().life)
            tap(above)
            assertEquals(0, game.players.first().life)
            tap(above)
            assertEquals(1, game.players.first().life)
        }
    }

    @Test
    fun startingLifeDoesNotCapGainsAfterLeavingCommanderMode() {
        game = Game.create(2, startingLife = 60).start().dismissOpeningRoll()
        val crown = at(Action.CROWN)
        val id = game.players.first().commanders.single().id
        tap(crown)
        settle()
        val linked = TableLayout(game, 412f, 916f, damageCommander = id, damageProgress = 1f)
        val up = linked.targets.single { it.action == Action.UP }.at
        tap(linked.targets.single { it.action == Action.DOWN }.at)
        tap(up)
        tap(up)
        assertEquals(60, game.players.last().life)
        assertTrue(game.players.first().commanders.single().damage.isEmpty())
        tap(crown)
        settle()
        val gain = at(Action.UP, 1)
        tap(gain)
        assertEquals(61, game.players.last().life)
        send(MotionEvent.ACTION_DOWN, gain)
        shadowOf(Looper.getMainLooper())
            .idleFor(
                ViewConfiguration.getLongPressTimeout() + 3 * 520L + 10L,
                TimeUnit.MILLISECONDS,
            )
        send(MotionEvent.ACTION_UP, gain)
        assertEquals(101, Game.decode(game.encode()).players.last().life)
        assertEquals(60, game.startingLife)
    }

    @Test
    fun holdAddsTensWithoutAStraySingleAndStopsOnReleaseOrCancel() {
        game = game.start().dismissOpeningRoll()
        val up = at(Action.UP)
        val clock = shadowOf(Looper.getMainLooper())
        send(MotionEvent.ACTION_DOWN, up)
        clock.idleFor(ViewConfiguration.getLongPressTimeout() + 10L, TimeUnit.MILLISECONDS)
        assertEquals(50, game.players.first().life)
        clock.idleFor(530, TimeUnit.MILLISECONDS)
        send(MotionEvent.ACTION_UP, up)
        clock.idleFor(1, TimeUnit.SECONDS)
        assertEquals(60, game.players.first().life)
        view.layout(0, 0, 412, 916)
        val down = at(Action.DOWN)
        send(MotionEvent.ACTION_DOWN, down)
        send(MotionEvent.ACTION_CANCEL, down)
        clock.idleFor(1, TimeUnit.SECONDS)
        assertEquals(60, game.players.first().life)
        view.layout(0, 0, 412, 916)
        send(MotionEvent.ACTION_DOWN, down)
        clock.idleFor(ViewConfiguration.getLongPressTimeout() + 10L, TimeUnit.MILLISECONDS)
        send(MotionEvent.ACTION_UP, down)
        assertEquals(50, game.players.first().life)
    }

    @Test
    fun fastDragOnMinusDoesNotDeleteASeatWithoutAnIntermediateFrame() {
        game = Game.create(4)
        val minus = layout().dividers.first { it.action == Action.REMOVE && it.ray == 2 }
        send(MotionEvent.ACTION_DOWN, minus.at)
        send(MotionEvent.ACTION_UP, Pt(380f, 558f))
        assertEquals(4, game.players.size)
        assertEquals(30f, game.angles[2])
    }

    @Test
    fun rotateAndResizeThenDealCommanderDamage() {
        game = Game.create(2)
        val pivot = layout().seats.first().number
        val rotate = at(Action.ROTATE)
        drag(rotate, pivot + (rotate - pivot).rotate(32f))
        assertEquals(210, game.players.first().rotation)
        val ray = layout().dividers.first { it.ray == 0 }
        drag(ray.at, Pt(206f, 50f))
        assertEquals(listOf(270f, 90f), game.angles)
        assertEquals(2, game.players.size)
        tap(layout().hub.at)
        assertTrue(game.playing)
        shadowOf(Looper.getMainLooper()).idleFor(5, TimeUnit.SECONDS)
        view.layout(0, 0, 412, 916)
        tap(layout().hub.at) // dismiss the opening result
        val crown = at(Action.CROWN)
        val commander = game.players.first().commanders.single().id
        tap(crown)
        settle()
        val linked = TableLayout(game, 412f, 916f, damageCommander = commander, damageProgress = 1f)
        val recipient = linked.seats.last()
        assertEquals(210f, recipient.rotation)
        tap(recipient.number + Pt(0f, 36f).rotate(210f))
        assertNull(panel)
        assertEquals(39, game.players.last().life)
        assertEquals(mapOf(2 to 1), game.players.first().commanders.single().damage)
        tap(crown)
        settle()
        tap(at(Action.UP, 1))
        assertEquals(40, game.players.last().life)
        assertEquals(mapOf(2 to 1), game.players.first().commanders.single().damage)
    }

    @Test
    fun distantTapsAndHoldsFollowTheDealerUntilTheyTapTheirOwnSlice() {
        game = Game.create(2).update(1) { it.copy(rotation = 90) }.start().dismissOpeningRoll()
        tap(at(Action.CROWN))
        settle()

        // Both points are below the recipient's upright total and well outside the pill.
        // Facing the dealer, left deals damage and right corrects it.
        val left = Pt(40f, 830f)
        val right = Pt(372f, 830f)
        send(MotionEvent.ACTION_DOWN, left)
        shadowOf(Looper.getMainLooper())
            .idleFor(ViewConfiguration.getLongPressTimeout() + 10L, TimeUnit.MILLISECONDS)
        send(MotionEvent.ACTION_UP, left)
        assertEquals(30, game.players.last().life)
        assertEquals(mapOf(2 to 10), game.players.first().commanders.single().damage)

        tap(right)
        assertEquals(31, game.players.last().life)
        assertEquals(mapOf(2 to 9), game.players.first().commanders.single().damage)

        tap(Pt(40f, 80f))
        settle()
        tap(right)
        assertEquals(30, game.players.last().life)
        assertEquals(mapOf(2 to 9), game.players.first().commanders.single().damage)
    }

    @Test
    fun sharedSeatStopsAtFourAndReenablesPlusWhenACommanderIsRemoved() {
        game = Game.create(2)
        fun canAdd(): Boolean {
            val table = layout()
            val plus = table.seat(1).controls.single { it.action == Action.MORE }
            val node =
                requireNotNull(
                    view.accessibilityNodeProvider.createAccessibilityNodeInfo(
                        plus.virtualId(table.targets.indexOf(plus))
                    )
                )
            assertEquals(node.isEnabled, node.isClickable)
            return node.isEnabled
        }
        repeat(3) {
            assertTrue(canAdd())
            tap(at(Action.MORE))
        }
        val full = game
        assertEquals(listOf(4, 1), full.players.map { it.commanders.size })
        assertFalse(canAdd())
        tap(at(Action.MORE))
        tap(at(Action.COMMANDERS))
        assertEquals(full, game)
        assertNull(panel)
        tap(at(Action.LESS))
        assertEquals(full.players.first().commanders.take(3), game.players.first().commanders)
        assertTrue(canAdd())
        tap(at(Action.MORE))
        assertEquals(4, game.players.first().commanders.size)
    }

    @Test
    fun partnersAreBothOnTheBoardAndDamageStaysSeparate() {
        game = Game.create(3).addCommander(1).start().dismissOpeningRoll()
        val owner = game.players.first()
        val crowns = layout().seat(1).controls.filter { it.action == Action.CROWN }
        assertEquals(owner.commanders.map { it.id }, crowns.map { it.commander })
        tap(crowns.last().at)
        settle()
        val partner = owner.commanders.last().id
        val linked =
            TableLayout(
                game,
                412f,
                916f,
                damageCommander = partner,
                damageProgress = 1f,
            )
        assertEquals(partner, linked.damageSource?.commander)
        assertTrue(linked.seats.all { it.rotation == owner.rotation.toFloat() })
        assertTrue(linked.targets.none { it.action == Action.HUB })
        assertTrue(linked.targets.none { it.action == Action.COUNTERS })
        fun control(id: Int, action: Action) =
            linked.seat(id).controls.single { it.action == action }.at
        val down = control(2, Action.DOWN)
        send(MotionEvent.ACTION_DOWN, down)
        shadowOf(Looper.getMainLooper())
            .idleFor(ViewConfiguration.getLongPressTimeout() + 10L, TimeUnit.MILLISECONDS)
        send(MotionEvent.ACTION_UP, down)
        tap(control(2, Action.UP))
        tap(control(3, Action.DOWN))
        assertEquals(listOf(40, 31, 39), game.players.map { it.life })
        assertEquals(mapOf(2 to 9, 3 to 1), game.players.first().commanders.last().damage)
        assertTrue(game.players.first().commanders.first().damage.isEmpty())
        tap(linked.seats.first().number)
        settle()
        assertNull(panel)
        assertEquals(owner.rotation, game.players.first().rotation)
    }

    @Test
    fun readoutsPassTapsToTheWholeSliceOnlyWhileDealingDamage() {
        game = Game.create(2).addCommander(1).start().dismissOpeningRoll()
        val id = game.players.first().commanders.last().id
        val crown = layout().targets.single { it.action == Action.CROWN && it.commander == id }
        tap(crown.at)
        settle()
        val linked = TableLayout(game, 412f, 916f, damageCommander = id, damageProgress = 1f)
        repeat(3) { tap(linked.targets.single { it.action == Action.DOWN }.at) }
        // The damage badge and the former counter position are both on the correction side.
        tap(linked.targets.single { it.action == Action.DAMAGE_TOTAL }.at)
        tap(linked.normalSeats.last().controls.single { it.action == Action.COUNTERS }.at)
        assertEquals(39, game.players.last().life)
        assertEquals(mapOf(2 to 1), game.players.first().commanders.last().damage)
        assertNull(panel)
        val dealt = game
        fun checkReadout(table: TableLayout) {
            val total = table.targets.single { it.action == Action.DAMAGE_TOTAL }
            val node =
                requireNotNull(
                    view.accessibilityNodeProvider.createAccessibilityNodeInfo(
                        total.virtualId(table.targets.indexOf(total))
                    )
                )
            assertEquals(table.damageSource == null, node.isClickable)
            assertTrue(node.contentDescription.contains("1 damage from"))
            assertTrue(node.contentDescription.contains("commander 2"))
        }
        checkReadout(linked)
        tap(linked.normalSeats.first().controls.single { it.action == Action.COUNTERS }.at)
        settle()
        checkReadout(layout())
        tap(at(Action.DAMAGE_TOTAL, 1))
        settle()
        val ring = counterRing(CounterMenu(2, commander = id))
        tap(ring.targets.single { it.action == Action.COUNTER_UP }.at)
        assertEquals(dealt.setDamage(id, 2, 2), game)
        tap(ring.board.center)
        settle()
        tap(at(Action.UP, 1))
        assertEquals(dealt.setDamage(id, 2, 2).adjustLife(2, 1), game)
        assertNull(panel)
    }

    @Test
    fun directDamageCorrectionUsesTheRecipientRingAndChangesOnlyTheChosenPartner() {
        val setup = pixelTable().addCommander(1)
        val (first, partner) = setup.players.first().commanders
        game =
            setup
                .start()
                .dismissOpeningRoll()
                .adjustCommanderLife(first.id, 3, -4)
                .adjustCommanderLife(partner.id, 3, -2)
                .adjustCommanderLife(partner.id, 2, -6)
                .adjustCounter(3, "Poison", 5)
        val dealt = game
        val flag =
            layout().seat(3).controls.single {
                it.action == Action.DAMAGE_TOTAL && it.commander == partner.id
            }
        val ring = counterRing(CounterMenu(3, commander = partner.id))
        val up = ring.targets.single { it.action == Action.COUNTER_UP }
        val down = ring.targets.single { it.action == Action.COUNTER_DOWN }
        val ordinary = counterRing(CounterMenu(3, key = "Poison"))
        assertEquals(ordinary.targets.single { it.action == Action.COUNTER_UP }.at, up.at)
        assertEquals(ordinary.targets.single { it.action == Action.COUNTER_DOWN }.at, down.at)
        val offset = Pt(flag.extension, 0f).rotate(flag.angle)
        // Either end opens the same editor, including the inverted partner crown.
        tap(flag.at - offset)
        settle()
        val node =
            requireNotNull(
                view.accessibilityNodeProvider.createAccessibilityNodeInfo(
                    up.virtualId(ring.targets.indexOf(up))
                )
            )
        assertTrue(node.isLongClickable)
        assertTrue(node.contentDescription.contains("commander 2"))
        assertTrue(node.contentDescription.contains("Life stays unchanged"))
        hold(up.at)
        assertEquals(dealt.setDamage(partner.id, 3, 12), game)
        tap(down.at)
        assertEquals(dealt.setDamage(partner.id, 3, 11), game)
        tap(ring.board.center)
        settle()
        tap(flag.at + offset)
        settle()
        hold(down.at)
        assertEquals(dealt.setDamage(partner.id, 3, 1), game)
        hold(down.at)
        settle()
        val cleared = dealt.setDamage(partner.id, 3, 0)
        assertEquals(cleared, Game.decode(game.encode()))
        assertFalse(
            layout().seat(3).controls.any {
                it.action == Action.DAMAGE_TOTAL && it.commander == partner.id
            }
        )
        // Crossing zero removes this flag and dismisses the wheel.
        tap(at(Action.UP, 2))
        assertEquals(cleared.adjustLife(3, 1), game)
        assertNull(panel)
    }

    @Test
    fun holdingACrownStillOpensItsTaxAndCorrectionEditor() {
        game = Game.create(2).start().dismissOpeningRoll()
        val crown = at(Action.CROWN)
        send(MotionEvent.ACTION_DOWN, crown)
        shadowOf(Looper.getMainLooper())
            .idleFor(ViewConfiguration.getLongPressTimeout() + 20L, TimeUnit.MILLISECONDS)
        send(MotionEvent.ACTION_UP, crown)
        assertEquals(Panel.CommanderInfo(1, game.players.first().commanders.single().id), panel)
    }

    @Test
    fun twoFingersCanChangeDifferentSeatsIndependently() {
        game = game.start().dismissOpeningRoll()
        val points = listOf(at(Action.UP, 0), at(Action.DOWN, 1))
        val now = SystemClock.uptimeMillis()
        fun event(action: Int, count: Int) {
            val properties =
                Array(count) { i ->
                    MotionEvent.PointerProperties().apply {
                        id = i
                        toolType = MotionEvent.TOOL_TYPE_FINGER
                    }
                }
            val coords =
                Array(count) { i ->
                    MotionEvent.PointerCoords().apply {
                        x = points[i].x
                        y = points[i].y
                        pressure = 1f
                        size = 1f
                    }
                }
            val e =
                MotionEvent.obtain(
                    now,
                    now,
                    action,
                    count,
                    properties,
                    coords,
                    0,
                    0,
                    1f,
                    1f,
                    0,
                    0,
                    0,
                    0,
                )
            view.dispatchTouchEvent(e)
            e.recycle()
        }
        val second = 1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
        event(MotionEvent.ACTION_DOWN, 1)
        event(MotionEvent.ACTION_POINTER_DOWN or second, 2)
        event(MotionEvent.ACTION_POINTER_UP or second, 2)
        event(MotionEvent.ACTION_UP, 1)
        assertEquals(listOf(41, 39, 40, 40), game.players.map { it.life })
    }

    @Test
    fun everySetupSeatHasPermanentSharedPresets() {
        game = pixelTable()
        tap(at(Action.PRESET_DOWN, 0))
        tap(layout().seats[1].number)
        tap(Pt(36f, 60f))
        tap(at(Action.PRESET_DOWN, 1))
        assertEquals(listOf(25, 25, 25), game.players.map { it.life })
        tap(at(Action.PRESET_UP, 2))
        assertEquals(listOf(30, 30, 30), game.players.map { it.life })
        assertNull(panel)
    }

    private fun settle() {
        shadowOf(Looper.getMainLooper()).idleFor(650, TimeUnit.MILLISECONDS)
        view.layout(0, 0, 412, 916)
    }

    private fun counterRing(menu: CounterMenu) =
        TableLayout(
            game,
            412f,
            916f,
            outer = Action.COUNTERS,
            outerProgress = 1f,
            counterMenu = menu,
        )

    private fun pick(seat: Int, key: String) {
        tap(at(Action.COUNTERS, seat))
        settle()
        assertNull(panel)
        val picker = counterRing(CounterMenu(game.players[seat].id))
        tap(picker.targets.single { it.action == Action.COUNTER_PICK && it.key == key }.at)
        settle()
    }

    @Test
    fun setupPickerAddsOneAtATimeAndKeepsBothCountersInTheStartingLayout() {
        game = pixelTable()
        pick(1, "Poison")
        assertEquals(mapOf("Poison" to 1), game.players[1].counters)
        pick(1, "Energy")
        pick(1, "Poison")
        val expected = mapOf("Poison" to 2, "Energy" to 1)
        assertEquals(expected, game.players[1].counters)
        assertTrue(game.players[0].counters.isEmpty())
        assertFalse(game.playing)
        val flags = layout().seat(2).controls.filter { it.action == Action.COUNTER_VALUE }
        assertEquals(expected.keys, flags.map { it.key }.toSet())
        tap(layout().hub.at)
        assertTrue(game.showOpeningRoll)
        assertEquals(expected, Game.decode(game.encode()).edit().players[1].counters)
    }

    @Test
    fun counterFlagAdjustsByOneOrTenAndClosesAtZeroWithoutChangingLife() {
        game = pixelTable().start().dismissOpeningRoll()
        val initial = game
        pick(2, "Poison")
        tap(at(Action.COUNTER_VALUE, 2))
        settle()
        val ring = counterRing(CounterMenu(3, key = "Poison"))
        val up = ring.targets.single { it.action == Action.COUNTER_UP }.at
        val down = ring.targets.single { it.action == Action.COUNTER_DOWN }.at
        tap(up)
        assertEquals(2, game.players[2].counters["Poison"])
        hold(up)
        assertEquals(12, game.players[2].counters["Poison"])
        hold(down)
        tap(down)
        assertEquals(1, game.players[2].counters["Poison"])
        tap(down)
        settle()
        assertEquals(initial, game)
        assertNull(panel)
        tap(at(Action.UP, 2))
        assertEquals(initial.adjustLife(3, 1), game)
    }

    @Test
    fun tappingOutsideTheCounterRingClosesItWithoutChangingLife() {
        game = pixelTable().start().dismissOpeningRoll()
        val initial = game
        tap(at(Action.COUNTERS))
        settle()
        val outside = Pt(45f, 70f)
        tap(outside)
        settle()
        assertEquals(initial, game)
        assertNull(panel)
        tap(at(Action.DOWN))
        assertEquals(initial.adjustLife(1, -1), game)
    }

    @Test
    fun customCounterUsesTheRotatedRingsWithoutOpeningADialog() {
        game = pixelTable()
        tap(at(Action.COUNTERS))
        settle()
        val picker = counterRing(CounterMenu(1))
        tap(picker.targets.single { it.action == Action.COUNTER_CUSTOM }.at)
        settle()
        var draft = CounterName()
        fun ring() = counterRing(CounterMenu(1, name = draft))
        for (choice in listOf("ABC", "A", "123", "2")) {
            tap(ring().targets.single { it.action == Action.COUNTER_CHAR && it.key == choice }.at)
            settle()
            draft = draft.select(choice)
        }
        assertTrue(game.players.first().counters.isEmpty())
        tap(ring().targets.single { it.action == Action.COUNTER_SAVE }.at)
        settle()
        assertEquals(mapOf("A2" to 1), game.players.first().counters)
        assertNull(panel)
    }

    private fun wheel(branch: Action? = null) =
        TableLayout(
            game,
            412f,
            916f,
            menuProgress = 1f,
            outer = branch,
            outerProgress = if (branch == null) 0f else 1f,
        )

    private fun choose(action: Action) {
        tap(wheel().menuButtons.single { it.action == action }.at)
        settle()
    }

    @Test
    fun setupGearSkipsTheFirstRollAndRestartReturnsDirectlyToPlay() {
        game = Game.create(2)
        val picker = wheel(Action.THEMES)
        val gear = picker.menuButtons.single { it.action == Action.PREFERENCES }
        val first = wheel(Action.PREFERENCES).outerButtons.single { it.action == Action.TOGGLE_FIRST_ROLL }
        hold(picker.hub.at)
        settle()
        tap(gear.at)
        settle()
        tap(first.at)
        assertEquals(TablePreferences(rollForFirst = false), view.preferences)
        assertFalse(game.playing)
        tap(picker.hub.at)
        settle()
        tap(picker.outerButtons.last().at)
        assertEquals(LifeTapTheme.themes.last(), view.theme)
        tap(picker.hub.at)
        settle()
        tap(layout().hub.at)
        assertTrue(game.playing)
        assertNull(game.openingWinnerId)
        tap(at(Action.DOWN))
        assertEquals(39, game.players.first().life)

        fun restart() {
            tap(layout().hub.at)
            settle()
            choose(Action.RESTART)
            tap(wheel(Action.RESTART).outerButtons.single { it.action == Action.CONFIRM }.at)
        }
        restart()
        assertEquals(40, game.players.first().life)
        assertFalse(game.showOpeningRoll)
        assertTrue(game.openingRoll.isEmpty())
        tap(at(Action.DOWN))
        assertEquals(39, game.players.first().life)
        tap(layout().hub.at)
        settle()
        choose(Action.PREFERENCES)
        tap(first.at)
        tap(Pt(40f, 70f))
        settle()
        restart()
        assertTrue(game.showOpeningRoll)
        assertNotNull(game.openingWinnerId)
    }

    @Test
    fun preferenceSwitchesShareTalkBackAndTouchStateAndKeepTheWheelOpen() {
        game = Game.create(2).start().dismissOpeningRoll().adjustLife(1, -7)
        val initial = game
        val ring = wheel(Action.PREFERENCES)
        val rotation = ring.outerButtons.single { it.action == Action.TOGGLE_ROTATION }
        val roll = ring.outerButtons.single { it.action == Action.TOGGLE_FIRST_ROLL }
        fun node(t: Target) = requireNotNull(
            view.accessibilityNodeProvider.createAccessibilityNodeInfo(t.virtualId(ring.targets.indexOf(t)))
        )
        tap(ring.hub.at)
        settle()
        choose(Action.PREFERENCES)
        for (t in ring.outerButtons) {
            assertTrue(node(t).isCheckable)
            assertTrue(node(t).isChecked)
            assertTrue(node(t).isClickable)
        }
        choose(Action.RESTART)
        drag(rotation.at, roll.at)
        assertEquals(TablePreferences(), view.preferences)
        tap(rotation.at)
        assertFalse(node(rotation).isChecked)
        assertTrue(node(roll).isChecked)
        assertTrue(view.accessibilityNodeProvider.performAction(
            roll.virtualId(ring.targets.indexOf(roll)),
            android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK,
            null,
        ))
        assertFalse(node(roll).isChecked)
        tap(roll.at)
        assertEquals(TablePreferences(rotateCommanderTotals = false), view.preferences)
        tap(Pt(40f, 70f))
        settle()
        assertNull(panel)
        assertEquals(initial, game)

        // The upper player faces down. The lower player's own minus side still deals damage.
        tap(at(Action.CROWN))
        settle()
        tap(Pt(206f, 840f))
        assertEquals(39, game.players.last().life)
        assertEquals(mapOf(2 to 1), game.players.first().commanders.single().damage)
    }

    @Test
    fun lastCrownUsesTheBoardConfirmationAndCannotStartTheGame() {
        game = pixelTable().addCommander(2)
        val initial = game
        val ring = TableLayout(game, 412f, 916f, outer = Action.DISABLE, outerProgress = 1f)
        val yes = ring.outerButtons.single { it.action == Action.CONFIRM_DISABLE }.at
        val no = ring.outerButtons.single { it.action == Action.CANCEL }.at
        tap(at(Action.LESS))
        settle()
        assertNull(panel)
        tap(no)
        settle()
        assertEquals(initial, game)
        tap(at(Action.COMMANDERS))
        settle()
        tap(ring.hub.at)
        settle()
        assertEquals(initial, game)
        tap(at(Action.LESS))
        settle()
        drag(yes, no)
        assertEquals(initial, game)
        tap(yes)
        settle()
        assertNull(panel)
        assertEquals(initial.disableCommanders(), game)
        tap(at(Action.MORE))
        assertTrue(game.players.all { it.commanders.size == 1 })
    }

    @Test
    fun restartRequiresASeparateCheckTapAndCancelPreservesTheGame() {
        game = pixelTable().start().dismissOpeningRoll().adjustLife(1, -8)
        val initial = game
        val ring = wheel(Action.RESTART)
        val check = ring.outerButtons.single { it.action == Action.CONFIRM }.at
        val cancel = ring.outerButtons.single { it.action == Action.CANCEL }.at
        tap(ring.hub.at)
        settle()
        choose(Action.RESTART)
        assertNull(panel)
        assertEquals(initial, game)
        choose(Action.PENCIL) // dimmed
        drag(check, cancel)
        assertEquals(initial, game)
        tap(cancel)
        settle()
        assertEquals(initial, game)
        choose(Action.RESTART)
        tap(check)
        assertNull(panel)
        assertTrue(game.playing)
        assertEquals(40, game.players.first().life)
        assertEquals(initial.openingRollNumber + 1, game.openingRollNumber)
    }

    @Test
    fun pencilCancelPreservesTheGameAndConfirmResetsIt() {
        game =
            pixelTable().start().dismissOpeningRoll().adjustLife(2, -4).setCounter(2, "Poison", 2)
        val initial = game
        val ring = wheel(Action.PENCIL)
        tap(ring.hub.at)
        settle()
        choose(Action.PENCIL)
        tap(ring.outerButtons.single { it.action == Action.CANCEL }.at)
        settle()
        assertEquals(initial, game)
        choose(Action.PENCIL)
        tap(ring.outerButtons.single { it.action == Action.EDIT_LAYOUT }.at)
        assertNull(panel)
        assertEquals(initial.edit(), game)
        assertTrue(game.openingRoll.isEmpty())
        assertEquals(pixelTable().players, game.players)
        tap(layout().hub.at)
        assertTrue(game.showOpeningRoll)
        assertEquals(initial.openingRollNumber + 1, game.openingRollNumber)
        shadowOf(Looper.getMainLooper()).idleFor(4, TimeUnit.SECONDS)
        tap(layout().hub.at)
        assertFalse(game.showOpeningRoll)
    }

    @Test
    fun holdingStartPreviewsThemesWithoutStartingAndExposesEachChoiceToTalkBack() {
        val initial = game
        val closed = layout()
        val picker = TableLayout(game, 412f, 916f, outer = Action.THEMES, outerProgress = 1f)
        fun node(table: TableLayout, target: Target) =
            requireNotNull(
                view.accessibilityNodeProvider.createAccessibilityNodeInfo(
                    target.virtualId(table.targets.indexOf(target))
                )
            )
        assertTrue(node(closed, closed.hub).isLongClickable)
        hold(closed.hub.at)
        settle()
        for (sample in LifeTapTheme.themes) {
            val target = picker.outerButtons.single { it.key == sample.id }
            assertEquals(target, picker.hit(target.at))
            assertTrue(node(picker, target).contentDescription.contains(sample.name))
            tap(target.at)
            view.sync(game, false)
            settle()
            assertEquals(sample, view.theme)
            assertEquals(initial, game)
            assertEquals(listOf(target), picker.outerButtons.filter { node(picker, it).isSelected })
            assertNull(panel)
        }
        tap(picker.hub.at)
        settle()
        assertEquals(initial, game)
        tap(closed.hub.at)
        assertTrue(game.showOpeningRoll)
    }

    @Test
    fun diceOnlyShowTheLastResultUntilTheRingCloses() {
        game = pixelTable().start().dismissOpeningRoll()
        val initial = game
        val ring = wheel(Action.DICE)
        tap(ring.hub.at)
        settle()
        choose(Action.DICE)
        fun description(t: Target): String {
            val id = t.virtualId(ring.targets.indexOf(t))
            return requireNotNull(view.accessibilityNodeProvider.createAccessibilityNodeInfo(id))
                .contentDescription
                .toString()
        }
        val d6 = ring.outerButtons.single { it.sides == 6 }
        val d20 = ring.outerButtons.single { it.sides == 20 }
        assertEquals("Roll D6", description(d6))
        tap(d6.at)
        val first = description(d6)
        assertTrue(first.matches(Regex("D6, rolled [1-6][.].*")))
        assertEquals("Roll D20", description(d20))
        tap(d20.at)
        assertEquals("Roll D6", description(d6))
        assertTrue(description(d20).contains("rolled"))
        tap(d6.at)
        assertEquals("Roll D20", description(d20))
        tap(d6.at)
        assertTrue(description(d6).contains("rolled"))
        tap(Pt(40f, 70f))
        settle()
        assertNull(panel)
        assertEquals(initial, game)
        tap(ring.hub.at)
        settle()
        choose(Action.DICE)
        assertEquals("Roll D6", description(d6))
    }

    @Test
    fun rollRevealsTheSavedWinnerAndDoesNotReplayOnResume() {
        val motion = TableMotion(view, game) {}
        game = game.start()
        motion.sync(game)
        val clock = shadowOf(Looper.getMainLooper())
        repeat(8) {
            val frame = requireNotNull(motion.roll)
            assertEquals(game.players.size, frame.values.values.toSet().size)
            clock.idleFor(140, TimeUnit.MILLISECONDS)
        }
        assertEquals(RollFrame(game.openingRoll, game.openingWinnerId), motion.roll)
        clock.idleFor(2, TimeUnit.MINUTES)
        assertEquals(RollFrame(game.openingRoll, game.openingWinnerId), motion.roll)
        game = game.dismissOpeningRoll()
        motion.sync(game)
        assertNull(motion.roll)
        motion.sync(game.edit())
        motion.sync(game.edit().start())
        assertNotNull(motion.roll)
        motion.sync(game.newGame().start())
        assertNotNull(motion.roll)
        motion.reset()
    }

    @Test
    fun tapsDuringTheRollNeverChangeLife() {
        tap(layout().hub.at)
        val started = game
        assertNotNull(started.openingWinnerId)
        val up = at(Action.UP)
        tap(up)
        assertEquals(started, game)
        shadowOf(Looper.getMainLooper()).idleFor(4, TimeUnit.SECONDS)
        view.layout(0, 0, 412, 916)
        send(MotionEvent.ACTION_DOWN, up)
        send(MotionEvent.ACTION_CANCEL, up)
        drag(up, layout().hub.at)
        assertEquals(started, game)
        tap(up)
        assertEquals(started.dismissOpeningRoll(), game)
        tap(up)
        assertEquals(started.dismissOpeningRoll().adjustLife(started.players.first().id, 1), game)
    }

    @Test
    fun minusAlwaysRemovesTheLastSeat() {
        val removed = game.players.last().id
        val expected = game.players.map { it.id } - removed
        tap(layout().dividers.single { it.ray == 2 && it.action == Action.REMOVE }.at)
        assertEquals(expected, game.players.map { it.id })
        assertNull(panel)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun renderReferenceBoards() {
        val dir = File("build/reports/table-preview").apply { mkdirs() }
        val painter = TablePainter()
        fun render(name: String, table: TableLayout, roll: RollFrame? = null) {
            val w = table.board.width.toInt() * 2
            val h = table.board.height.toInt() * 2
            val image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(image)
            canvas.scale(2f, 2f)
            // Match the Pixel's physical corner mask in the full-size board previews.
            val radii = if (table.board.width == 448f) FloatArray(8) { 115f / 2.25f } else null
            if (radii != null) {
                canvas.clipPath(
                    Path().apply {
                        addRoundRect(
                            0f,
                            0f,
                            table.board.width,
                            table.board.height,
                            radii,
                            Path.Direction.CW,
                        )
                    }
                )
            }
            painter.draw(canvas, table, emptyMap(), roll, radii)
            assertNotEquals(image.getPixel(50, 100), image.getPixel(w - 74, h - 142))
            File(dir, "$name.png").outputStream().use {
                image.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            image.recycle()
        }
        for (n in 2..6) for (playing in listOf(false, true)) {
            val sample =
                Game.create(n, startingLife = if (n == 2) 20 else 40, commanders = n != 2)
                    .let { if (n == 3) it.addCommander(3) else it }
                    .let { if (playing && n > 2) it.setCounter(2, "Poison", 3) else it }
                    .copy(playing = playing)
            render("$n-$playing", TableLayout(sample, 412f, 916f))
            if (playing) {
                render("$n-menu", TableLayout(sample, 412f, 916f, menuProgress = 1f))
                render(
                    "$n-dice",
                    TableLayout(
                        sample,
                        412f,
                        916f,
                        menuProgress = 1f,
                        outer = Action.DICE,
                        outerProgress = 1f,
                    ),
                )
            }
        }
        for (n in 2..6) {
            val setup = if (n == 3) pixelTable() else Game.create(n)
            val id = setup.players.first().commanders.first().id
            val sample = setup.start().dismissOpeningRoll().adjustCommanderLife(id, 2, -9)
            render("links-$n-board", TableLayout(sample, 448f, 997f))
            for (step in 1..4) render(
                "links-$n-$step",
                TableLayout(sample, 448f, 997f, damageCommander = id, damageProgress = step / 4f),
            )
        }
        val partners = Game.create(4).addCommander(1).addCommander(3).start().dismissOpeningRoll()
        render("partners-setup", TableLayout(partners.edit(), 448f, 997f))
        val first = partners.players[0].commanders.first().id
        val second = partners.players[0].commanders.last().id
        val sample =
            partners
                .setCounter(2, "Poison", 3)
                .adjustCommanderLife(first, 2, -6)
                .adjustCommanderLife(second, 2, -4)
                .adjustCommanderLife(second, 3, -9)
                .adjustCommanderLife(partners.players[3].commanders.first().id, 2, -2)
        render("partners-board", TableLayout(sample, 448f, 997f))
        render(
            "partners-active",
            TableLayout(sample, 448f, 997f, damageCommander = second, damageProgress = 1f),
        )
        render(
            "partners-menu",
            TableLayout(
                sample,
                448f,
                997f,
                menuProgress = 1f,
                outer = Action.DICE,
                outerProgress = 1f,
            ),
        )
        var busy = Game.create(6)
        for (p in busy.players) busy = busy.addCommander(p.id)
        busy = busy.start().dismissOpeningRoll()
        for (p in busy.players.drop(1)) for (c in p.commanders) busy =
            busy.adjustCommanderLife(c.id, 1, -2)
        render("partners-dense", TableLayout(busy, 448f, 997f))
        fun counterPreview(
            name: String,
            board: Game,
            menu: CounterMenu,
            progress: Float = 1f,
        ) {
            render(
                "counters-$name",
                TableLayout(
                    board,
                    448f,
                    997f,
                    outer = Action.COUNTERS,
                    outerProgress = progress,
                    counterMenu = menu,
                ),
            )
        }
        val crowded =
            busy
                .adjustCounter(1, "Poison", 6)
                .adjustCounter(1, "Energy", 12)
                .adjustCounter(1, "Experience", 4)
        render("counters-dense", TableLayout(crowded, 448f, 997f))
        counterPreview("dense-open", crowded, CounterMenu(1))
        val pixel = pixelTable()
        counterPreview("setup", pixel, CounterMenu(1))
        val withFlags =
            pixel
                .start()
                .dismissOpeningRoll()
                .adjustCounter(3, "Poison", 6)
                .adjustCounter(3, "Energy", 12)
                .adjustCounter(2, "Experience", 2)
                .adjustCommanderLife(pixel.players.first().commanders.single().id, 3, -9)
        render("counters-flags", TableLayout(withFlags, 448f, 997f))
        counterPreview("picker", withFlags, CounterMenu(3))
        counterPreview("name", withFlags, CounterMenu(3, name = CounterName("Mana")))
        val adjust = CounterMenu(3, key = "Poison")
        counterPreview("edit-mid", withFlags, adjust, .5f)
        counterPreview("edit", withFlags, adjust)
        counterPreview("damage-edit", sample, CounterMenu(2, commander = second))
        render("pixel-t-setup", TableLayout(pixel, 448f, 997f))
        render("pixel-t-25", TableLayout(pixel.setStartingLife(25), 448f, 997f))
        render(
            "pixel-t-disable",
            TableLayout(pixel, 448f, 997f, outer = Action.DISABLE, outerProgress = 1f),
        )
        val playing = pixel.start(kotlin.random.Random(9))
        render(
            "pixel-t-setup-preferences",
            TableLayout(
                pixel,
                448f,
                997f,
                outer = Action.PREFERENCES,
                outerProgress = 1f,
                preferences = TablePreferences(rotateCommanderTotals = false, rollForFirst = false),
            ),
        )
        val table = TableLayout(playing, 448f, 997f)
        render("pixel-t-play", table)
        for (branch in listOf(Action.RESTART, Action.PENCIL, Action.DICE, Action.PREFERENCES)) {
            render(
                "pixel-t-${branch.name.lowercase()}",
                TableLayout(playing, 448f, 997f, table, 1f, branch, 1f),
            )
        }
        render(
            "pixel-t-results",
            TableLayout(
                playing,
                448f,
                997f,
                table,
                1f,
                Action.DICE,
                1f,
                DieResult(6, 6),
            ),
        )
        render(
            "pixel-t-expanding",
            TableLayout(playing, 448f, 997f, table, 1f, Action.RESTART, .5f),
        )
        render("pixel-t-roll", table, RollFrame(playing.openingRoll, playing.openingWinnerId))
        for (step in 1..4) render(
            "pixel-t-menu-$step",
            TableLayout(playing, 448f, 997f, menuProgress = step / 4f),
        )
    }
}
