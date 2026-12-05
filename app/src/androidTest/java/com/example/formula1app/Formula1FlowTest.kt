package com.example.formula1app

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.formula1app.data.AppState
import com.example.formula1app.data.Formula1Database
import com.example.formula1app.data.StandingsRepository
import com.example.formula1app.data.StandingsStorage
import com.example.formula1app.data.StandingsViewModel
import com.example.formula1app.data.UserProfile
import com.example.formula1app.data.UserSettingsStorage
import com.example.formula1app.network.ConstructorDto
import com.example.formula1app.network.DriverDto
import com.example.formula1app.network.DriverStandingDto
import com.example.formula1app.network.JolpicaApi
import com.example.formula1app.network.JolpicaStandingsResponse
import com.example.formula1app.network.SeasonStandingsDto
import com.example.formula1app.network.StandingsPageDto
import com.example.formula1app.network.StandingsTableDto
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.HttpException
import retrofit2.Response

@RunWith(AndroidJUnit4::class)
class Formula1FlowTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val storageName = "f1-flow-${UUID.randomUUID()}"
    private val appearanceJob = SupervisorJob()
    private val api = TestJolpicaApi()
    private lateinit var application: Application
    private lateinit var directory: File
    private lateinit var database: Formula1Database
    private lateinit var settings: UserSettingsStorage
    private lateinit var backups: StandingsStorage
    private var session by mutableStateOf<AppSession?>(null)

    @Before
    fun prepareApp() {
        val activity = compose.activity
        application = activity.application
        directory = File(application.cacheDir, storageName).also { check(it.mkdir()) }
        database = Room.databaseBuilder(application, Formula1Database::class.java, storageName).build()
        val preferences = application.getSharedPreferences(storageName, Context.MODE_PRIVATE)
        val appearance = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + appearanceJob),
            produceFile = { File(directory, "appearance.preferences_pb") }
        )
        settings = UserSettingsStorage(preferences, appearance)
        backups = StandingsStorage(directory)
        runBlocking { settings.setDarkTheme(false) }

        compose.setContent {
            session?.let { current ->
                key(current) {
                    Formula1App(current.state, current.standings, activity, onExit = {})
                }
            }
        }
    }

    @After
    fun cleanUp() {
        compose.runOnIdle {
            session?.viewModels?.clear()
            session = null
        }
        compose.waitForIdle()
        runBlocking { appearanceJob.cancelAndJoin() }
        if (::database.isInitialized) database.close()
        if (::application.isInitialized) {
            application.deleteDatabase(storageName)
            application.deleteSharedPreferences(storageName)
        }
        if (::directory.isInitialized) directory.deleteRecursively()
    }

    @Test
    fun registersSignsInAndPersistsAppearanceSettings() {
        api.result = ApiResult.SUCCESS
        openStart()
        signIn()
        awaitText(R.string.error_registration_required).assertIsDisplayed()

        clickFormButton(R.string.registration_action)
        awaitText(R.string.registration_title).performScrollTo().assertIsDisplayed()
        input("registration_email", EMAIL)
        input("registration_login", LOGIN)
        input("registration_password", PASSWORD)
        input("registration_confirmation", PASSWORD)
        clickFormButton(R.string.register_action)

        awaitText(R.string.login_action)
        compose.onNodeWithTag("start_login").assertTextContains(LOGIN)
        signIn()
        awaitText(R.string.standings_title).assertIsDisplayed()

        node(R.string.settings_action).performClick()
        awaitText(R.string.appearance_title)
        val themeSwitch = compose.onNodeWithTag("settings_dark_theme")
        themeSwitch.performScrollTo().assertIsOff().performClick()
        compose.waitUntil(TIMEOUT_MILLIS) { session?.state?.darkTheme == true }
        themeSwitch.assertIsOn()
        clickFormButton(R.string.language_english)
        awaitText(R.string.language_title, "en")

        openStart("en")
        signIn("en")
        awaitText(R.string.standings_title, "en").assertIsDisplayed()
        node(R.string.settings_action, "en").performClick()
        awaitText(R.string.language_title, "en")
        themeSwitch.performScrollTo().assertIsOn()
    }

    @Test
    fun showsNetworkErrorsThenReadsSavedStandingsOffline() {
        runBlocking { settings.saveProfile(UserProfile(email = EMAIL, login = LOGIN), PASSWORD) }
        openStart()
        signIn()
        awaitText(R.string.standings_no_internet).assertIsDisplayed()
        compose.onNodeWithText(DRIVER_NAME).assertDoesNotExist()
        assertEquals(1, api.requests.get())

        api.result = ApiResult.SERVER_ERROR
        node(R.string.standings_retry).performClick()
        awaitText(R.string.standings_load_failed).assertIsDisplayed()
        assertEquals(2, api.requests.get())

        api.result = ApiResult.SUCCESS
        node(R.string.standings_retry).performClick()
        awaitText(DRIVER_NAME).assertIsDisplayed()
        assertEquals(3, api.requests.get())

        api.result = ApiResult.OFFLINE
        openStart()
        signIn()
        awaitText(R.string.standings_saved_notice).assertIsDisplayed()
        awaitText(DRIVER_NAME).assertIsDisplayed()
        node(R.string.standings_no_internet).assertDoesNotExist()
        assertEquals(3, api.requests.get())
    }

    private fun openStart(language: String = "ru") {
        compose.runOnIdle {
            session?.viewModels?.clear()
            val viewModels = ViewModelStore()
            val factory = viewModelFactory {
                initializer {
                    StandingsViewModel(
                        application = application,
                        repositoryProvider = { StandingsRepository(database, api) },
                        storage = backups,
                        hasValidatedInternet = { api.result != ApiResult.OFFLINE },
                        writeExport = { false }
                    )
                }
            }
            val standings = ViewModelProvider.create(viewModels, factory)[StandingsViewModel::class]
            session = AppSession(AppState(settings, backups), standings, viewModels)
        }
        awaitText(R.string.login_action, language).performScrollTo().assertIsDisplayed()
    }

    private fun signIn(language: String = "ru") {
        input("start_login", LOGIN)
        input("start_password", PASSWORD)
        clickFormButton(R.string.login_action, language)
    }

    private fun input(tag: String, value: String) {
        compose.onNodeWithTag(tag).performScrollTo().performTextReplacement(value)
    }

    private fun clickFormButton(resource: Int, language: String = "ru") {
        node(resource, language).performScrollTo().performClick()
    }

    private fun node(resource: Int, language: String = "ru") =
        compose.onNodeWithText(text(resource, language))

    private fun awaitText(resource: Int, language: String = "ru") =
        awaitText(text(resource, language))

    private fun awaitText(value: String): SemanticsNodeInteraction {
        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodesWithText(value).fetchSemanticsNodes().size == 1
        }
        return compose.onNodeWithText(value)
    }

    private fun text(resource: Int, language: String): String {
        val configuration = Configuration(application.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(language))
        }
        return application.createConfigurationContext(configuration).getString(resource)
    }

    private data class AppSession(
        val state: AppState,
        val standings: StandingsViewModel,
        val viewModels: ViewModelStore
    )

    private enum class ApiResult { OFFLINE, SERVER_ERROR, SUCCESS }

    private class TestJolpicaApi : JolpicaApi {
        @Volatile
        var result = ApiResult.OFFLINE
        val requests = AtomicInteger()

        override suspend fun getDriverStandings(limit: Int, offset: Int): JolpicaStandingsResponse {
            requests.incrementAndGet()
            return when (result) {
                ApiResult.OFFLINE -> throw IOException("Simulated offline connection")
                ApiResult.SERVER_ERROR -> throw HttpException(
                    Response.error<JolpicaStandingsResponse>(503, "Unavailable".toResponseBody())
                )
                ApiResult.SUCCESS -> successResponse(limit, offset)
            }
        }

        private fun successResponse(limit: Int, offset: Int): JolpicaStandingsResponse {
            val driver = DriverStandingDto(
                position = "1",
                points = "25",
                driver = DriverDto("norris", "Lando", "Norris"),
                constructors = listOf(ConstructorDto("mclaren", "McLaren"))
            )
            val standings = SeasonStandingsDto("2026", "1", listOf(driver))
            return JolpicaStandingsResponse(
                StandingsPageDto(
                    limit = limit.toString(),
                    offset = offset.toString(),
                    total = "1",
                    standingsTable = StandingsTableDto(listOf(standings))
                )
            )
        }
    }

    private companion object {
        const val LOGIN = "f1_driver"
        const val EMAIL = "driver@example.com"
        const val PASSWORD = "LapTime42"
        const val DRIVER_NAME = "Lando Norris"
        const val TIMEOUT_MILLIS = 15_000L
    }
}