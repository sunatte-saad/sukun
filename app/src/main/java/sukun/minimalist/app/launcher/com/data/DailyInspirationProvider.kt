package sukun.minimalist.app.launcher.com.data

import android.content.Context
import org.json.JSONArray
import java.util.Calendar

/**
 * Offline library of 600+ verified Qur'an verses & Qur'anic Duas and 600+ motivational & wisdom quotes.
 * Loaded lazily from bundled JSON assets and rotated deterministically once per calendar day
 * (with optional manual shuffle offset).
 */
object DailyInspirationProvider {

    const val MODE_OFF = "off"
    const val MODE_QURAN = "quran"
    const val MODE_QUOTE = "quote"
    const val MODE_BOTH = "both"

    data class Entry(
        val text: String,
        val reference: String,
        val isQuran: Boolean,
    )

    @Volatile
    private var cachedQuran: List<Entry>? = null

    @Volatile
    private var cachedQuotes: List<Entry>? = null

    private val fallbackQuran = listOf(
        Entry("Verily, in the remembrance of Allah do hearts find rest.", "Ar-Ra'd 13:28", true),
        Entry("Indeed, with hardship comes ease.", "Ash-Sharh 94:6", true),
        Entry("Our Lord, give us in this world that which is good and in the Hereafter that which is good and protect us from the punishment of the Fire.", "Al-Baqarah 2:201", true),
        Entry("My Lord, increase me in knowledge.", "Taha 20:114", true),
    )

    private val fallbackQuotes = listOf(
        Entry("You have power over your mind — not outside events. Realize this, and you will find strength.", "Marcus Aurelius", false),
        Entry("How we spend our days is, of course, how we spend our lives.", "Annie Dillard", false),
        Entry("Silence is a source of great strength.", "Lao Tzu", false),
        Entry("Do less, with greater presence.", "Sukun", false),
    )

    private fun loadPool(context: Context, assetName: String, isQuran: Boolean, fallback: List<Entry>): List<Entry> {
        return try {
            val raw = context.assets.open(assetName).bufferedReader(Charsets.UTF_8).use { it.readText() }
            val arr = JSONArray(raw)
            val list = ArrayList<Entry>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val text = obj.optString("t").trim()
                val ref = obj.optString("r").trim()
                if (text.isNotEmpty()) {
                    list.add(Entry(text = text, reference = ref, isQuran = isQuran))
                }
            }
            if (list.isNotEmpty()) list else fallback
        } catch (_: Exception) {
            fallback
        }
    }

    private fun quranPool(context: Context): List<Entry> =
        cachedQuran ?: synchronized(this) {
            cachedQuran ?: loadPool(context, "quran_verses.json", true, fallbackQuran).also { cachedQuran = it }
        }

    private fun quotePool(context: Context): List<Entry> =
        cachedQuotes ?: synchronized(this) {
            cachedQuotes ?: loadPool(context, "wisdom_quotes.json", false, fallbackQuotes).also { cachedQuotes = it }
        }

    fun getTodayEntry(context: Context, mode: String, shuffleOffset: Int = 0): Entry? {
        if (mode == MODE_OFF) return null
        val cal = Calendar.getInstance()
        val daySeed = cal.get(Calendar.YEAR) * 366 + cal.get(Calendar.DAY_OF_YEAR) + shuffleOffset
        val pool = when (mode) {
            MODE_QURAN -> quranPool(context)
            MODE_QUOTE -> quotePool(context)
            MODE_BOTH -> {
                if (Math.floorMod(daySeed, 2) == 0) quranPool(context) else quotePool(context)
            }
            else -> return null
        }
        if (pool.isEmpty()) return null
        val index = Math.floorMod(daySeed, pool.size)
        return pool[index]
    }
}
