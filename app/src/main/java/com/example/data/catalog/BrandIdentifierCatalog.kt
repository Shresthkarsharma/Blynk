package com.example.data.catalog

import com.example.data.model.DeviceFormFactor

data class BrandMatchResult(
    val brand: String,
    val modelTag: String,
    val formFactor: DeviceFormFactor,
    val supportsDualBuds: Boolean,
    val suggestedAccentArgb: Long,
    val isExactCatalogMatch: Boolean
)

data class BrandCatalogEntry(
    val brand: String,
    val keywords: List<String>,
    val ouiPrefixes: List<String> = emptyList(),
    val defaultFormFactor: DeviceFormFactor,
    val defaultAccentArgb: Long,
    val modelHints: Map<String, DeviceFormFactor> = emptyMap()
)

object BrandIdentifierCatalog {

    val catalog: List<BrandCatalogEntry> = listOf(
        BrandCatalogEntry(
            brand = "Apple",
            keywords = listOf("airpods", "airpod"),
            ouiPrefixes = listOf("28:11:A5", "3C:22:FB", "40:B3:95", "70:3C:69", "F0:B3:EC"),
            defaultFormFactor = DeviceFormFactor.STEM_BUDS,
            defaultAccentArgb = 0xFFCBD5E1,
            modelHints = mapOf("max" to DeviceFormFactor.OVER_EAR)
        ),
        BrandCatalogEntry(
            brand = "Sony",
            keywords = listOf("sony", "wh-1000", "wf-1000", "wh-ch", "wf-c", "linkbuds", "ult wear", "inzone"),
            ouiPrefixes = listOf("00:1D:BA", "38:18:4C", "70:26:05", "94:DB:56", "AC:80:0A", "CC:98:8B"),
            defaultFormFactor = DeviceFormFactor.OVER_EAR,
            defaultAccentArgb = 0xFF22D3EE,
            modelHints = mapOf(
                "wf-" to DeviceFormFactor.COMPACT_BUDS,
                "linkbuds" to DeviceFormFactor.COMPACT_BUDS,
                "inzone" to DeviceFormFactor.GAMING_HEADSET
            )
        ),
        BrandCatalogEntry(
            brand = "Samsung",
            keywords = listOf("galaxy buds", "buds2", "buds3", "buds pro", "buds fe", "buds live", "akg"),
            ouiPrefixes = listOf("24:4B:03", "4C:66:41", "78:40:E4", "B0:45:15"),
            defaultFormFactor = DeviceFormFactor.COMPACT_BUDS,
            defaultAccentArgb = 0xFFA78BFA,
            modelHints = mapOf(
                "buds3" to DeviceFormFactor.STEM_BUDS,
                "akg" to DeviceFormFactor.OVER_EAR
            )
        ),
        BrandCatalogEntry(
            brand = "Bose",
            keywords = listOf("bose", "quietcomfort", "qc45", "qc35", "qc ultra", "nc 700", "soundsport", "ultra open"),
            ouiPrefixes = listOf("04:52:C7", "2C:41:A1", "4C:87:5D", "60:AB:D2", "C8:7B:23"),
            defaultFormFactor = DeviceFormFactor.OVER_EAR,
            defaultAccentArgb = 0xFF22D3EE,
            modelHints = mapOf(
                "earbuds" to DeviceFormFactor.COMPACT_BUDS,
                "ultra open" to DeviceFormFactor.OPEN_EAR,
                "soundsport" to DeviceFormFactor.NECKBAND
            )
        ),
        BrandCatalogEntry(
            brand = "Beats",
            keywords = listOf("beats", "studio pro", "studio3", "solo4", "solo3", "powerbeats", "fit pro", "studio buds"),
            ouiPrefixes = listOf("04:F1:3E", "78:7B:8A"),
            defaultFormFactor = DeviceFormFactor.OVER_EAR,
            defaultAccentArgb = 0xFFFB7185,
            modelHints = mapOf(
                "buds" to DeviceFormFactor.COMPACT_BUDS,
                "fit pro" to DeviceFormFactor.COMPACT_BUDS,
                "solo" to DeviceFormFactor.ON_EAR,
                "powerbeats" to DeviceFormFactor.OPEN_EAR,
                "flex" to DeviceFormFactor.NECKBAND
            )
        ),
        BrandCatalogEntry(
            brand = "Nothing",
            keywords = listOf("nothing", "ear (1)", "ear (2)", "ear (a)", "ear (open)", "cmf buds", "cmf neckband"),
            defaultFormFactor = DeviceFormFactor.STEM_BUDS,
            defaultAccentArgb = 0xFFFB7185,
            modelHints = mapOf(
                "open" to DeviceFormFactor.OPEN_EAR,
                "neckband" to DeviceFormFactor.NECKBAND
            )
        ),
        BrandCatalogEntry(
            brand = "Sennheiser",
            keywords = listOf("sennheiser", "momentum", "accentum", "hd 450", "hd 350", "cx plus", "ie "),
            ouiPrefixes = listOf("00:1B:66", "80:C3:BA"),
            defaultFormFactor = DeviceFormFactor.OVER_EAR,
            defaultAccentArgb = 0xFF22D3EE,
            modelHints = mapOf(
                "true wireless" to DeviceFormFactor.COMPACT_BUDS,
                "tw" to DeviceFormFactor.COMPACT_BUDS,
                "cx" to DeviceFormFactor.COMPACT_BUDS
            )
        ),
        BrandCatalogEntry(
            brand = "Google",
            keywords = listOf("pixel buds", "pixel bud"),
            ouiPrefixes = listOf("3C:5A:B4", "F4:F5:D8"),
            defaultFormFactor = DeviceFormFactor.COMPACT_BUDS,
            defaultAccentArgb = 0xFF10E58A
        ),
        BrandCatalogEntry(
            brand = "JBL",
            keywords = listOf("jbl", "tour pro", "tour one", "live pro", "tune beam", "tune flex", "quantum", "endurance"),
            ouiPrefixes = listOf("00:42:79", "54:B7:E5", "78:53:33", "B8:F6:53"),
            defaultFormFactor = DeviceFormFactor.OVER_EAR,
            defaultAccentArgb = 0xFFFBBF24,
            modelHints = mapOf(
                "beam" to DeviceFormFactor.STEM_BUDS,
                "flex" to DeviceFormFactor.STEM_BUDS,
                "tour pro" to DeviceFormFactor.STEM_BUDS,
                "buds" to DeviceFormFactor.COMPACT_BUDS,
                "quantum" to DeviceFormFactor.GAMING_HEADSET
            )
        ),
        BrandCatalogEntry(
            brand = "OnePlus",
            keywords = listOf("oneplus", "nord buds", "bullets wireless"),
            defaultFormFactor = DeviceFormFactor.STEM_BUDS,
            defaultAccentArgb = 0xFFFB7185,
            modelHints = mapOf("bullets" to DeviceFormFactor.NECKBAND)
        ),
        BrandCatalogEntry(
            brand = "Marshall",
            keywords = listOf("marshall", "major iv", "major v", "monitor ii", "motif ii", "minor iv"),
            defaultFormFactor = DeviceFormFactor.ON_EAR,
            defaultAccentArgb = 0xFFFBBF24,
            modelHints = mapOf(
                "monitor" to DeviceFormFactor.OVER_EAR,
                "motif" to DeviceFormFactor.STEM_BUDS,
                "minor" to DeviceFormFactor.STEM_BUDS
            )
        ),
        BrandCatalogEntry(
            brand = "Soundcore",
            keywords = listOf("soundcore", "anker", "liberty 4", "space one", "space q45", "life q30", "aerofit", "p40i"),
            ouiPrefixes = listOf("E8:EE:CC"),
            defaultFormFactor = DeviceFormFactor.STEM_BUDS,
            defaultAccentArgb = 0xFF22D3EE,
            modelHints = mapOf(
                "space" to DeviceFormFactor.OVER_EAR,
                "life q" to DeviceFormFactor.OVER_EAR,
                "aerofit" to DeviceFormFactor.OPEN_EAR
            )
        ),
        BrandCatalogEntry(
            brand = "Bang & Olufsen",
            keywords = listOf("beoplay", "b&o", "bang & olufsen", "beocom", "h95", "hx", "ex"),
            defaultFormFactor = DeviceFormFactor.OVER_EAR,
            defaultAccentArgb = 0xFFFBBF24,
            modelHints = mapOf("ex" to DeviceFormFactor.STEM_BUDS, "eq" to DeviceFormFactor.COMPACT_BUDS)
        ),
        BrandCatalogEntry(
            brand = "Bowers & Wilkins",
            keywords = listOf("bowers", "b&w", "px8", "px7", "pi7", "pi8", "pi5"),
            defaultFormFactor = DeviceFormFactor.OVER_EAR,
            defaultAccentArgb = 0xFFCBD5E1,
            modelHints = mapOf("pi" to DeviceFormFactor.COMPACT_BUDS)
        ),
        BrandCatalogEntry(
            brand = "Jabra",
            keywords = listOf("jabra", "elite 10", "elite 8", "elite 7", "elite 4", "evolve"),
            ouiPrefixes = listOf("00:07:A4", "1C:48:F9", "50:C2:ED", "74:5C:4B"),
            defaultFormFactor = DeviceFormFactor.COMPACT_BUDS,
            defaultAccentArgb = 0xFFA3E635,
            modelHints = mapOf("evolve" to DeviceFormFactor.ON_EAR)
        ),
        BrandCatalogEntry(
            brand = "Sonos",
            keywords = listOf("sonos ace", "sonos"),
            defaultFormFactor = DeviceFormFactor.OVER_EAR,
            defaultAccentArgb = 0xFFCBD5E1
        ),
        BrandCatalogEntry(
            brand = "Skullcandy",
            keywords = listOf("skullcandy", "crusher", "hesh", "rail", "dime", "indy", "mod"),
            defaultFormFactor = DeviceFormFactor.OVER_EAR,
            defaultAccentArgb = 0xFFA3E635,
            modelHints = mapOf(
                "rail" to DeviceFormFactor.STEM_BUDS,
                "indy" to DeviceFormFactor.STEM_BUDS,
                "dime" to DeviceFormFactor.COMPACT_BUDS
            )
        ),
        BrandCatalogEntry(
            brand = "Audio-Technica",
            keywords = listOf("audio-technica", "ath-m50", "ath-twx", "ath-cks", "ath-s"),
            defaultFormFactor = DeviceFormFactor.OVER_EAR,
            defaultAccentArgb = 0xFF22D3EE,
            modelHints = mapOf("twx" to DeviceFormFactor.COMPACT_BUDS, "cks" to DeviceFormFactor.COMPACT_BUDS)
        ),
        BrandCatalogEntry(
            brand = "Shure",
            keywords = listOf("shure", "aonic"),
            defaultFormFactor = DeviceFormFactor.OVER_EAR,
            defaultAccentArgb = 0xFF10E58A,
            modelHints = mapOf("free" to DeviceFormFactor.COMPACT_BUDS)
        ),
        BrandCatalogEntry(
            brand = "Huawei",
            keywords = listOf("huawei", "freebuds", "freeclip", "freelace"),
            defaultFormFactor = DeviceFormFactor.STEM_BUDS,
            defaultAccentArgb = 0xFFFB7185,
            modelHints = mapOf(
                "freeclip" to DeviceFormFactor.OPEN_EAR,
                "freelace" to DeviceFormFactor.NECKBAND,
                "studio" to DeviceFormFactor.OVER_EAR
            )
        ),
        BrandCatalogEntry(
            brand = "Xiaomi",
            keywords = listOf("xiaomi", "redmi buds", "poco pods", "mi true"),
            defaultFormFactor = DeviceFormFactor.STEM_BUDS,
            defaultAccentArgb = 0xFFFBBF24
        ),
        BrandCatalogEntry(
            brand = "Oppo",
            keywords = listOf("oppo", "enco"),
            defaultFormFactor = DeviceFormFactor.STEM_BUDS,
            defaultAccentArgb = 0xFF10E58A
        ),
        BrandCatalogEntry(
            brand = "Realme",
            keywords = listOf("realme", "buds air", "buds t"),
            defaultFormFactor = DeviceFormFactor.STEM_BUDS,
            defaultAccentArgb = 0xFFA3E635,
            modelHints = mapOf("wireless" to DeviceFormFactor.NECKBAND)
        ),
        BrandCatalogEntry(
            brand = "Technics",
            keywords = listOf("technics", "eah-az", "eah-a800"),
            defaultFormFactor = DeviceFormFactor.COMPACT_BUDS,
            defaultAccentArgb = 0xFFCBD5E1,
            modelHints = mapOf("a800" to DeviceFormFactor.OVER_EAR)
        ),
        BrandCatalogEntry(
            brand = "Devialet",
            keywords = listOf("devialet", "gemini"),
            defaultFormFactor = DeviceFormFactor.COMPACT_BUDS,
            defaultAccentArgb = 0xFFFBBF24
        ),
        BrandCatalogEntry(
            brand = "Focal",
            keywords = listOf("focal", "bathys"),
            defaultFormFactor = DeviceFormFactor.OVER_EAR,
            defaultAccentArgb = 0xFFFBBF24
        ),
        BrandCatalogEntry(
            brand = "Shokz",
            keywords = listOf("shokz", "openrun", "openfit", "opencomm", "aftershokz"),
            defaultFormFactor = DeviceFormFactor.OPEN_EAR,
            defaultAccentArgb = 0xFF10E58A
        ),
        BrandCatalogEntry(
            brand = "Razer",
            keywords = listOf("razer", "barracuda", "hammerhead", "kraken", "blackshark", "opus"),
            defaultFormFactor = DeviceFormFactor.GAMING_HEADSET,
            defaultAccentArgb = 0xFF10E58A,
            modelHints = mapOf("hammerhead" to DeviceFormFactor.STEM_BUDS)
        ),
        BrandCatalogEntry(
            brand = "SteelSeries",
            keywords = listOf("steelseries", "arctis", "tusq"),
            defaultFormFactor = DeviceFormFactor.GAMING_HEADSET,
            defaultAccentArgb = 0xFFFBBF24
        ),
        BrandCatalogEntry(
            brand = "HyperX",
            keywords = listOf("hyperx", "cloud", "cirro"),
            defaultFormFactor = DeviceFormFactor.GAMING_HEADSET,
            defaultAccentArgb = 0xFFFB7185,
            modelHints = mapOf("cirro" to DeviceFormFactor.COMPACT_BUDS)
        ),
        BrandCatalogEntry(
            brand = "Corsair",
            keywords = listOf("corsair", "virtuoso", "hs80", "hs65", "void"),
            defaultFormFactor = DeviceFormFactor.GAMING_HEADSET,
            defaultAccentArgb = 0xFFA3E635
        ),
        BrandCatalogEntry(
            brand = "Logitech G",
            keywords = listOf("logitech", "g pro x", "g733", "g435", "astro a"),
            defaultFormFactor = DeviceFormFactor.GAMING_HEADSET,
            defaultAccentArgb = 0xFF22D3EE
        ),
        BrandCatalogEntry(
            brand = "Moondrop",
            keywords = listOf("moondrop", "space travel", "golden ages", "edge", "robin"),
            defaultFormFactor = DeviceFormFactor.STEM_BUDS,
            defaultAccentArgb = 0xFFF472B6,
            modelHints = mapOf("edge" to DeviceFormFactor.OVER_EAR)
        ),
        BrandCatalogEntry(
            brand = "Edifier",
            keywords = listOf("edifier", "neobuds", "wh950", "w820", "stax spirit"),
            defaultFormFactor = DeviceFormFactor.OVER_EAR,
            defaultAccentArgb = 0xFFA78BFA,
            modelHints = mapOf("neobuds" to DeviceFormFactor.STEM_BUDS)
        ),
        BrandCatalogEntry(
            brand = "EarFun",
            keywords = listOf("earfun", "air pro", "free pro", "wave pro"),
            defaultFormFactor = DeviceFormFactor.STEM_BUDS,
            defaultAccentArgb = 0xFF22D3EE,
            modelHints = mapOf("wave" to DeviceFormFactor.OVER_EAR)
        ),
        BrandCatalogEntry(
            brand = "boAt",
            keywords = listOf("boat", "airdopes", "rockerz", "nirvana"),
            defaultFormFactor = DeviceFormFactor.STEM_BUDS,
            defaultAccentArgb = 0xFFFB7185,
            modelHints = mapOf(
                "rockerz 2" to DeviceFormFactor.NECKBAND,
                "rockerz 4" to DeviceFormFactor.ON_EAR,
                "rockerz 5" to DeviceFormFactor.OVER_EAR
            )
        ),
        BrandCatalogEntry(
            brand = "Nothing / CMF",
            keywords = listOf("cmf by nothing", "cmf"),
            defaultFormFactor = DeviceFormFactor.STEM_BUDS,
            defaultAccentArgb = 0xFFFBBF24
        ),
        BrandCatalogEntry(
            brand = "Cambridge Audio",
            keywords = listOf("cambridge", "melomania"),
            defaultFormFactor = DeviceFormFactor.COMPACT_BUDS,
            defaultAccentArgb = 0xFF22D3EE,
            modelHints = mapOf("p100" to DeviceFormFactor.OVER_EAR)
        ),
        BrandCatalogEntry(
            brand = "Master & Dynamic",
            keywords = listOf("master & dynamic", "mw75", "mw09", "mw08", "mh40"),
            defaultFormFactor = DeviceFormFactor.OVER_EAR,
            defaultAccentArgb = 0xFFCBD5E1,
            modelHints = mapOf("mw0" to DeviceFormFactor.COMPACT_BUDS)
        ),
        BrandCatalogEntry(
            brand = "Tozo",
            keywords = listOf("tozo", "nc9", "t10", "golden x1", "ht2"),
            defaultFormFactor = DeviceFormFactor.COMPACT_BUDS,
            defaultAccentArgb = 0xFF22D3EE,
            modelHints = mapOf("ht2" to DeviceFormFactor.OVER_EAR)
        )
    )

    fun identify(deviceName: String, macAddress: String? = null): BrandMatchResult {
        val normalizedName = deviceName.trim().lowercase()

        val matchedEntry = catalog.firstOrNull { entry ->
            entry.keywords.any { keyword -> normalizedName.contains(keyword) }
        }

        if (matchedEntry != null) {
            val resolvedFormFactor = matchedEntry.modelHints.entries
                .firstOrNull { (hint, _) -> normalizedName.contains(hint) }
                ?.value
                ?: inferFormFactorFromGenericName(normalizedName)
                ?: matchedEntry.defaultFormFactor

            val modelTag = deviceName.trim()
                .replace(matchedEntry.brand, "", ignoreCase = true)
                .trim()
                .ifBlank { resolvedFormFactor.displayName }

            return BrandMatchResult(
                brand = matchedEntry.brand,
                modelTag = modelTag,
                formFactor = resolvedFormFactor,
                supportsDualBuds = resolvedFormFactor.supportsDualBudsByDefault,
                suggestedAccentArgb = matchedEntry.defaultAccentArgb,
                isExactCatalogMatch = true
            )
        }

        val inferredFormFactor = inferFormFactorFromGenericName(normalizedName)
            ?: DeviceFormFactor.OVER_EAR
        val inferredBrand = deviceName.trim()
            .split(" ", "-", "_")
            .firstOrNull { it.length >= 2 }
            ?.replaceFirstChar { it.uppercase() }
            ?: "Audio Device"

        return BrandMatchResult(
            brand = inferredBrand,
            modelTag = inferredFormFactor.displayName,
            formFactor = inferredFormFactor,
            supportsDualBuds = inferredFormFactor.supportsDualBudsByDefault,
            suggestedAccentArgb = 0xFF9D6CFF,
            isExactCatalogMatch = false
        )
    }

    private fun inferFormFactorFromGenericName(lower: String): DeviceFormFactor? = when {
        listOf("gaming", "arctis", "kraken", "cloud", "headset").any { lower.contains(it) } ->
            DeviceFormFactor.GAMING_HEADSET
        listOf("open", "clip", "bone", "shokz").any { lower.contains(it) } ->
            DeviceFormFactor.OPEN_EAR
        listOf("neckband", "bullets", "flex", "sport band", "collar").any { lower.contains(it) } ->
            DeviceFormFactor.NECKBAND
        listOf("on-ear", "solo", "major", "mono", "earpiece").any { lower.contains(it) } ->
            DeviceFormFactor.ON_EAR
        listOf("headphone", "studio", "over-ear", "anc", "max", "wh-", "speaker", "soundbar", "boom").any { lower.contains(it) } ->
            DeviceFormFactor.OVER_EAR
        listOf("airpod", "pods", "stem", "beam", "pro buds", "freebuds").any { lower.contains(it) } ->
            DeviceFormFactor.STEM_BUDS
        listOf("bud", "tws", "earphone", "in-ear", "dot").any { lower.contains(it) } ->
            DeviceFormFactor.COMPACT_BUDS
        else -> null
    }
}
