package sukun.minimalist.app.launcher.com.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FontOpticalScaleTest {

    @Test
    fun interAndJakartaUseBaselineOpticalScale() {
        assertEquals(1.00f, Prefs.opticalScaleForFont("inter"), 0.0001f)
        assertEquals(1.00f, Prefs.opticalScaleForFont("jakarta"), 0.0001f)
        assertEquals(1.00f, Prefs.opticalScaleForFont("unknown"), 0.0001f)
    }

    @Test
    fun smallerXHeightFontsReceiveUpwardCompensation() {
        assertTrue(Prefs.opticalScaleForFont("outfit") > Prefs.opticalScaleForFont("lora"))
        assertTrue(Prefs.opticalScaleForFont("lora") > Prefs.opticalScaleForFont("system"))
        assertTrue(Prefs.opticalScaleForFont("system") > Prefs.opticalScaleForFont("inter"))
    }

    @Test
    fun effectiveFontScaleMultipliesUserScaleAndClamps() {
        assertEquals(1.15f, Prefs.effectiveFontScale(1.15f, "inter"), 0.0001f)
        assertEquals(1.15f * 1.10f, Prefs.effectiveFontScale(1.15f, "outfit"), 0.0001f)
        assertEquals(2.2f, Prefs.effectiveFontScale(2.0f, "outfit"), 0.0001f)
        assertEquals(0.5f, Prefs.effectiveFontScale(0.3f, "inter"), 0.0001f)
    }
}
