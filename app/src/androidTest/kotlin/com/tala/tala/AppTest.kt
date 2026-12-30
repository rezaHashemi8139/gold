package com.tala.tala

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tala.tala.ui.App
import com.tala.tala.ui.SettingsPage
import com.tala.tala.ui.TalaTheme
import java.io.IOException
import java.util.GregorianCalendar
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Clears the app's saved settings on the phone it runs on. */
@RunWith(AndroidJUnit4::class)
class AppTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var calls = 0

    @Before
    fun clearSettings() {
        runBlocking { context.store.edit { it.clear() } }
    }

    /** Opens the app; each load gives the next of [dollars], null = a failed request. */
    private fun openApp(vararg dollars: Double? = arrayOf(271160.0), meltedGold: Double? = null) {
        rule.setContent {
            App(
                loadPrices = {
                    val dollar = dollars[calls.coerceAtMost(dollars.size - 1)]
                    calls++
                    if (dollar == null) throw IOException("no internet")
                    Prices(3535.0, dollar, 23165400.0, 30900000.0, meltedGold)
                },
            )
        }
        rule.waitForIdle()
    }

    private fun text(text: String, substring: Boolean = false) =
        rule.onNodeWithText(text, substring = substring)

    private fun assertGone(text: String) = text(text, substring = true).assertDoesNotExist()

    private fun openMenu() {
        rule.onNodeWithContentDescription("باز کردن منو پیمایش").performClick()
        rule.waitForIdle()
    }

    private fun saved(name: String) = runBlocking { context.store.read(stringPreferencesKey(name)) }

    @Test
    fun showsAllPricesInPersian() {
        openApp()
        for (
        value in listOf(
            "۳٬۵۳۵٫۰۰", "۲۷۱٬۱۶۰", "۲۳٬۱۶۵٬۴۰۰", "۲۳٬۱۱۳٬۵۸۸", "۳۰٬۹۰۰٬۰۰۰", "۳۰٬۸۱۸٬۱۱۷",
            "حباب مثبت ۰٫۲۲٪\n۵۱٬۸۱۲ تومان", "حباب مثبت ۰٫۲۷٪\n۸۱٬۸۸۳ تومان",
        )
        ) {
            text(value).assertExists()
        }
        text("آخرین به‌روزرسانی", substring = true).assertExists()
        assertGone("طلای آب‌شده نقدی")
    }

    @Test
    fun twoTilesPerRowFirstOnTheRight() {
        openApp(271160.0, meltedGold = 101661000.0)
        fun bounds(t: String) = text(t).getUnclippedBoundsInRoot()
        val rows = listOf(
            "انس طلا" to "دلار آمریکا",
            "طلای ۱۸ عیار" to "طلای ۲۴ عیار",
            "قیمت واقعی ۱۸ عیار" to "قیمت واقعی ۲۴ عیار",
        )
        for ((right, left) in rows) {
            assertEquals(bounds(right).top, bounds(left).top)
            assertTrue(bounds(right).left > bounds(left).left)
        }
        val melted = bounds("طلای آب‌شده نقدی").top
        assertTrue(melted > bounds("طلای ۱۸ عیار").top && melted < bounds("قیمت واقعی ۱۸ عیار").top)
    }

    @Test
    fun refreshesEvery30Seconds() {
        openApp(100000.0, 200000.0)
        text("۱۰۰٬۰۰۰").assertExists()
        rule.mainClock.advanceTimeBy(29_000)
        assertEquals(1, calls)
        rule.mainClock.advanceTimeBy(1_100)
        rule.waitForIdle()
        assertEquals(2, calls)
        text("۲۰۰٬۰۰۰").assertExists()
    }

    @Test
    fun pullingDownRefreshes() {
        openApp(100000.0, 200000.0)
        rule.onRoot().performTouchInput { swipeDown(startY = height * 0.3f, endY = height * 0.9f) }
        rule.waitForIdle()
        assertEquals(2, calls)
        text("۲۰۰٬۰۰۰").assertExists()
    }

    @Test
    fun keepsOldPricesWhenARefreshFails() {
        openApp(100000.0, null)
        rule.mainClock.advanceTimeBy(30_100)
        rule.waitForIdle()
        text("۱۰۰٬۰۰۰").assertExists()
        text("به‌روزرسانی ناموفق", substring = true).assertExists()
    }

    @Test
    fun errorPageCanRetry() {
        openApp(null, 100000.0)
        text("دریافت قیمت‌ها ممکن نشد").assertExists()
        text("تلاش مجدد").performClick()
        rule.waitForIdle()
        text("۱۰۰٬۰۰۰").assertExists()
    }

    @Test
    fun stopsInBackgroundAndRefreshesOnReturn() {
        openApp(100000.0, 200000.0)
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        rule.mainClock.advanceTimeBy(300_000)
        assertEquals(1, calls)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.waitForIdle()
        assertEquals(2, calls)
    }

    private fun field(label: String) = rule.onNode(hasSetTextAction() and hasText(label))

    @Test
    fun calculatorTotalsRemembersAndResets() {
        openApp()
        openMenu()
        text("ماشین حساب طلا").performClick()
        rule.waitForIdle()
        text("قیمت تابلو را وارد کنید").assertIsDisplayed()

        field("قیمت تابلو").performTextInput("10000000")
        field("وزن").performTextInput("2")
        field("اجرت").performTextInput("20")
        field("سود").performTextInput("7")
        field("مالیات").performTextInput("10")
        for (
        result in listOf(
            "۲۰٬۰۰۰٬۰۰۰ تومان", "۴٬۰۰۰٬۰۰۰ تومان", "۱٬۶۸۰٬۰۰۰ تومان", "۵۶۸٬۰۰۰ تومان", "۲۶٬۲۴۸٬۰۰۰",
        )
        ) {
            text(result).assertExists()
        }

        // Leaving and coming back keeps the inputs.
        rule.onNodeWithContentDescription("برگشتن").performClick()
        rule.waitForIdle()
        text("انس طلا").assertIsDisplayed()
        assertEquals("۱۰٬۰۰۰٬۰۰۰", saved("calc_board_price"))
        openMenu()
        text("ماشین حساب طلا").performClick()
        rule.waitUntil { rule.onAllNodes(hasText("۲۶٬۲۴۸٬۰۰۰")).fetchSemanticsNodes().isNotEmpty() }

        text("پاک کردن فرم").performScrollTo().performClick()
        rule.waitForIdle()
        text("قیمت تابلو را وارد کنید").assertExists()
        rule.waitUntil { saved("calc_board_price") == null }
    }

    @Test
    fun themeChoiceIsSaved() {
        openApp()
        openMenu()
        text("تیره").performClick()
        rule.waitUntil { saved("theme_mode") == "dark" }
        text("سیستم").performClick() // the menu stays open
        rule.waitUntil { saved("theme_mode") == "system" }
        text("نسخه ۱.۰.۰  ·  توسعه‌دهنده: رضا هاشمی").assertIsDisplayed()
    }

    @Test
    fun backClosesTheMenuFirst() {
        openApp()
        openMenu()
        text("حالت نمایش").assertIsDisplayed()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        text("حالت نمایش").assertDoesNotExist()
        text("انس طلا").assertIsDisplayed()
    }

    @Test
    fun settingsAreSavedAndReschedule() {
        var reschedules = 0
        rule.setContent {
            TalaTheme(dark = false) {
                SettingsPage(
                    onMenu = {},
                    onBack = {},
                    reschedule = { reschedules++ },
                    now = { GregorianCalendar(2026, 10, 23, 13, 20).timeInMillis },
                )
            }
        }
        rule.waitUntil { rule.onAllNodes(hasText("هر ساعت")).fetchSemanticsNodes().isNotEmpty() }
        text("هر ساعت").assertIsSelected()

        text("هر ۲ ساعت").performScrollTo().performClick()
        rule.waitUntil { reschedules == 1 }
        text("اعلان بعدی: ساعت ۱۴:۰۰", substring = true).assertExists()
        assertEquals("every2Hours", saved("notification_interval"))
        assertEquals(
            GregorianCalendar(2026, 10, 23, 14, 0).timeInMillis,
            runBlocking { context.store.read(longPreferencesKey("notification_anchor")) },
        )

        text("خاموش").performScrollTo().performClick()
        text("خاموش").performClick() // already selected: no-op
        rule.waitUntil { reschedules == 2 }
        assertGone("اعلان بعدی")

        rule.onNode(SemanticsMatcher("switch row") { hasText("هشدار حباب منفی").matches(it) })
            .performScrollTo().performClick()
        rule.waitUntil { reschedules == 3 }
        assertEquals(
            false,
            runBlocking { context.store.read(booleanPreferencesKey("negative_bubble_alert_enabled")) },
        )
    }
}
