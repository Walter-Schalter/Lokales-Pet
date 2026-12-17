package com.pixelpet.companion.triggers

import com.pixelpet.companion.engine.WeatherCondition
import com.pixelpet.companion.state.AppCategory
import com.pixelpet.companion.state.AppCategoryClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Edge cases for the package-name classifier and the hand-written Open-Meteo parser
 * that the happy-path tests in [TriggersTest] do not cover.
 */
class ClassifierAndParserEdgeCaseTest {

    // ---------------------------------------------------------------- AppCategoryClassifier

    @Test
    fun classifierTreatsNullBlankAndOwnPackageAsGeneral() {
        assertEquals(AppCategory.GENERAL, AppCategoryClassifier.classify(null))
        assertEquals(AppCategory.GENERAL, AppCategoryClassifier.classify(""))
        assertEquals(AppCategory.GENERAL, AppCategoryClassifier.classify("   "))
        assertEquals(AppCategory.GENERAL, AppCategoryClassifier.classify("com.pixelpet.companion"))
        assertEquals(AppCategory.GENERAL, AppCategoryClassifier.classify(" COM.PIXELPET.COMPANION "))
        assertEquals(AppCategory.GENERAL, AppCategoryClassifier.classify("com.example.calculator"))
    }

    @Test
    fun classifierIgnoresCaseAndSurroundingWhitespace() {
        assertEquals(AppCategory.NAVIGATION_MAPS, AppCategoryClassifier.classify("  COM.WAZE  "))
        assertEquals(AppCategory.MESSENGER, AppCategoryClassifier.classify("Org.Telegram.Messenger"))
        assertEquals(AppCategory.BROWSER_OR_READER, AppCategoryClassifier.classify("ORG.MOZILLA.FIREFOX"))
    }

    @Test
    fun classifierDetectsCameraAppsByListAndSuffix() {
        assertEquals(AppCategory.CAMERA_APP, AppCategoryClassifier.classify("com.sec.android.app.camera"))
        assertEquals(AppCategory.CAMERA_APP, AppCategoryClassifier.classify("net.sourceforge.opencamera"))
        assertEquals(AppCategory.CAMERA_APP, AppCategoryClassifier.classify("com.vendor.unknown.camera"))
        // ".camera" must be the suffix, not just somewhere in the name
        assertEquals(AppCategory.GENERAL, AppCategoryClassifier.classify("com.vendor.camerakit"))
    }

    @Test
    fun classifierMatchesKeywordsForUnlistedPackages() {
        assertEquals(AppCategory.BROWSER_OR_READER, AppCategoryClassifier.classify("com.vivaldi.browser"))
        assertEquals(AppCategory.PORTRAIT_VIDEO, AppCategoryClassifier.classify("com.example.shorts.player"))
        assertEquals(AppCategory.NAVIGATION_MAPS, AppCategoryClassifier.classify("de.example.navigation"))
        assertEquals(AppCategory.SYSTEM_SETTINGS, AppCategoryClassifier.classify("com.oem.settings.extra"))
        assertEquals(AppCategory.SHOPPING_BANKING, AppCategoryClassifier.classify("de.sparkasse.app"))
        assertEquals(AppCategory.CALENDAR_CLOCK, AppCategoryClassifier.classify("com.example.alarm"))
        assertEquals(AppCategory.FITNESS_GYM, AppCategoryClassifier.classify("com.example.workout"))
        assertEquals(AppCategory.MESSENGER, AppCategoryClassifier.classify("org.example.signal"))
    }

    @Test
    fun classifierPriorityPrefersEarlierCategories() {
        // Camera wins over every keyword category
        assertEquals(AppCategory.CAMERA_APP, AppCategoryClassifier.classify("com.shop.camera"))
        // Reader/browser is checked before video, shopping and messenger keywords
        assertEquals(AppCategory.BROWSER_OR_READER, AppCategoryClassifier.classify("com.shop.browser"))
        assertEquals(AppCategory.BROWSER_OR_READER, AppCategoryClassifier.classify("com.messenger.reader"))
        // Exact reader entry beats the "insta" video keyword
        assertEquals(AppCategory.BROWSER_OR_READER, AppCategoryClassifier.classify("com.instapaper.android"))
        // Maps is checked before fitness ("tracker")
        assertEquals(AppCategory.NAVIGATION_MAPS, AppCategoryClassifier.classify("com.maps.tracker"))
    }

    @Test
    fun convenienceHelpersMatchClassify() {
        assertTrue(AppCategoryClassifier.isReaderOrBrowser("com.android.chrome"))
        assertFalse(AppCategoryClassifier.isReaderOrBrowser("com.whatsapp"))
        assertTrue(AppCategoryClassifier.isPortraitVideoApp("com.zhiliaoapp.musically"))
        assertFalse(AppCategoryClassifier.isPortraitVideoApp(null))
    }

    // ---------------------------------------------------------------- WeatherClassifier

    @Test
    fun weatherClassifierBoundaries() {
        // Thunderstorm and snow take precedence over strong wind
        assertEquals(WeatherCondition.THUNDERSTORM, WeatherClassifier.classify(99, 80f))
        assertEquals(WeatherCondition.SNOW, WeatherClassifier.classify(77, 80f))
        // Rain code ranges are inclusive on both ends
        assertEquals(WeatherCondition.RAIN, WeatherClassifier.classify(67, 0f))
        assertEquals(WeatherCondition.RAIN, WeatherClassifier.classify(82, 0f))
        assertEquals(WeatherCondition.NEUTRAL, WeatherClassifier.classify(68, 0f))
        assertEquals(WeatherCondition.NEUTRAL, WeatherClassifier.classify(50, 0f))
        // Wind threshold is 30 km/h inclusive
        assertEquals(WeatherCondition.NEUTRAL, WeatherClassifier.classify(3, 29.9f))
        assertEquals(WeatherCondition.STRONG_WIND, WeatherClassifier.classify(3, 30f))
        // Strong wind beats clear sky
        assertEquals(WeatherCondition.STRONG_WIND, WeatherClassifier.classify(0, 45f))
        assertEquals(WeatherCondition.NEUTRAL, WeatherClassifier.classify(2, 5f))
    }

    // ---------------------------------------------------------------- OpenMeteoParser

    @Test
    fun forecastParserSkipsCurrentUnitsBlock() {
        // Real Open-Meteo responses put "current_units" (with string values) before "current"
        val json = """
            {"latitude":52.52,"longitude":13.41,"generationtime_ms":0.03,
             "current_units":{"time":"iso8601","weather_code":"wmo code","wind_speed_10m":"km/h"},
             "current":{"time":"2026-12-17T09:00","interval":900,"weather_code":3,"wind_speed_10m":31.5}}
        """.trimIndent()
        val reading = OpenMeteoParser.parseForecastResponse(json)
        assertNotNull(reading)
        assertEquals(3, reading!!.weatherCode)
        assertEquals(31.5f, reading.windSpeedKmh, 0.01f)
    }

    @Test
    fun forecastParserDefaultsMissingWindAndRejectsMissingCode() {
        val noWind = OpenMeteoParser.parseForecastResponse("""{"current":{"weather_code":0}}""")
        assertNotNull(noWind)
        assertEquals(0f, noWind!!.windSpeedKmh, 0.0001f)

        assertNull(OpenMeteoParser.parseForecastResponse("""{"current":{"wind_speed_10m":4.0}}"""))
        assertNull(OpenMeteoParser.parseForecastResponse("""{"current":"oops"}"""))
        assertNull(OpenMeteoParser.parseForecastResponse(""))
    }

    @Test
    fun geocodingParserHandlesNegativeCoordinatesAndMissingCountry() {
        val json = """{"results":[{"name":"Buenos Aires","latitude":-34.6131,"longitude":-58.3772}]}"""
        val geo = OpenMeteoParser.parseGeocodingResponse(json)
        assertNotNull(geo)
        assertEquals(-34.6131, geo!!.latitude, 0.0001)
        assertEquals(-58.3772, geo.longitude, 0.0001)
        assertNull(geo.country)
        assertEquals("Buenos Aires", geo.displayLabel())
    }

    @Test
    fun geocodingParserTakesFirstResultAndUnescapesStrings() {
        val json = """
            {"results":[
              {"name":"Stadt \"Mitte\" {Nord}","latitude":1.5,"longitude":2.5,"country":"Deutschl\u00e4nd"},
              {"name":"Second","latitude":9.0,"longitude":9.0,"country":"X"}
            ]}
        """.trimIndent()
        val geo = OpenMeteoParser.parseGeocodingResponse(json)
        assertNotNull(geo)
        assertEquals("Stadt \"Mitte\" {Nord}", geo!!.name)
        assertEquals("Deutschländ", geo.country)
        assertEquals(1.5, geo.latitude, 0.0001)
        assertEquals("Stadt \"Mitte\" {Nord} (Deutschländ)", geo.displayLabel())
    }

    @Test
    fun geocodingParserReturnsNullForEmptyOrIncompleteResults() {
        assertNull(OpenMeteoParser.parseGeocodingResponse("""{"results":[]}"""))
        assertNull(OpenMeteoParser.parseGeocodingResponse("""{"generationtime_ms":0.5}"""))
        assertNull(OpenMeteoParser.parseGeocodingResponse("""{"error":true,"reason":"bad"}"""))
        assertNull(OpenMeteoParser.parseGeocodingResponse("""{"results":[{"name":"NoCoords"}]}"""))
        assertNull(OpenMeteoParser.parseGeocodingResponse("""{"results":[{"latitude":1,"longitude":2}]}"""))
        // Truncated payload must not throw
        assertNull(OpenMeteoParser.parseGeocodingResponse("""{"results":[{"name":"Cut","latitude":1"""))
    }
}
