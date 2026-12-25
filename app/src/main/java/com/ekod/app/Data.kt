package com.ekod.app

import android.content.Context
import androidx.room.*
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import java.io.File
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit

fun fold(s: String) = Normalizer.normalize(s, Normalizer.Form.NFC).lowercase(Locale("tr", "TR")).map {
    when (it) { 'ı' -> 'i'; 'ş' -> 's'; 'ğ' -> 'g'; 'ü' -> 'u'; 'ö' -> 'o'; 'ç' -> 'c'; 'â' -> 'a'; 'î' -> 'i'; 'û' -> 'u'; else -> it }
}.joinToString("")

fun codeNorm(s: String): String {
    val c = fold(s).filter { it in 'a'..'z' || it in '0'..'9' }
    return if (c.firstOrNull()?.isDigit() == true) "e$c" else c
}

private val AllergenTrMap = mapOf(
    "milk" to "Süt",
    "lait" to "Süt",
    "nuts" to "Sert kabuklu yemişler (Fındık, badem vb.)",
    "fruits-a-coque" to "Sert kabuklu yemişler (Fındık, badem vb.)",
    "peanuts" to "Yer fıstığı",
    "arachides" to "Yer fıstığı",
    "soybeans" to "Soya fasulyesi",
    "soja" to "Soya",
    "soya" to "Soya",
    "gluten" to "Gluten",
    "wheat" to "Buğday",
    "ble" to "Buğday",
    "eggs" to "Yumurta",
    "egg" to "Yumurta",
    "oeufs" to "Yumurta",
    "fish" to "Balık",
    "poisson" to "Balık",
    "crustaceans" to "Kabuklu deniz ürünleri",
    "molluscs" to "Yumuşakçalar",
    "mustard" to "Hardal",
    "moutarde" to "Hardal",
    "celery" to "Kereviz",
    "celeri" to "Kereviz",
    "sesame-seeds" to "Susam",
    "sesame" to "Susam",
    "sulphur-dioxide-and-sulphites" to "Kükürt dioksit ve sülfitler",
    "sulphites" to "Sülfitler",
    "lupin" to "Acı bakla",
    "pistachio" to "Antep fıstığı",
    "pistachio-nuts" to "Antep fıstığı",
    "hazelnuts" to "Fındık"
)

fun translateAllergens(raw: String): String {
    return raw.split(",", "\n")
        .map { it.trim().removePrefix("en:").removePrefix("tr:").removePrefix("fr:") }
        .filter { it.isNotBlank() }
        .map { token ->
            val key = token.lowercase(Locale.ROOT)
            AllergenTrMap[key] ?: token.replaceFirstChar { ch ->
                if (ch.isLowerCase()) ch.titlecase(Locale("tr", "TR")) else ch.toString()
            }
        }
        .distinct()
        .joinToString(", ")
}

private val ProductTermsTr = listOf(
    "chewing-gum" to "Sakız",
    "chewing gum" to "Sakız",
    "goût mastic" to "Damla Sakızlı",
    "gout mastic" to "Damla Sakızlı",
    "mastic" to "Damla Sakızlı",
    "goût menthe" to "Nane Aromalı",
    "gout menthe" to "Nane Aromalı",
    "sans sucre" to "Şekersiz",
    "sugar free" to "Şekersiz",
    "sugar-free" to "Şekersiz",
    "chocolat au lait" to "Sütlü Çikolata",
    "chocolat noir" to "Bitter Çikolata",
    "biscuits" to "Bisküvi",
    "biscuit" to "Bisküvi",
    "gaufrettes" to "Gofret",
    "bonbons" to "Şekerleme",
    "boisson" to "İçecek",
    "jus de" to "Meyve Suyu",
    "yaourt" to "Yoğurt",
    "fromage" to "Peynir",
    "lait" to "Süt",
    "eau minérale" to "Maden Suyu",
    "chips" to "Cips"
)

fun translateProductNameFallback(rawName: String): String {
    val result = rawName.trim()
    val lower = result.lowercase(Locale.ROOT)
    if ("chewing-gum" in lower || "chewing gum" in lower) {
        val brandPart = result
            .replace(Regex("""(?i)chewing[- ]gum"""), "")
            .replace(Regex("""(?i)go[uû]t\s+mastic"""), "")
            .replace(Regex("""(?i)sans\s+sucre"""), "")
            .trim()
        val flavor = if ("mastic" in lower) "Damla Sakızlı " else ""
        val sugar = if ("sans sucre" in lower || "sugar free" in lower) "Şekersiz " else ""
        return if (brandPart.isNotBlank()) "$brandPart - $sugar${flavor}Sakız" else "$sugar${flavor}Sakız"
    }
    for ((foreign, tr) in ProductTermsTr) {
        if (lower == foreign) return tr
    }
    return result
}

private val IngredientPhrasesTr = listOf(
    Regex("""(?i)\bskimmed\s+milk\s+powder\b""") to "yağsız süt tozu",
    Regex("""(?i)\bwhole\s+milk\s+powder\b""") to "tam yağlı süt tozu",
    Regex("""(?i)\bmilk\s+powder\b""") to "süt tozu",
    Regex("""(?i)\bwhey\s+powder\b""") to "peynir altı suyu tozu",
    Regex("""(?i)\bpistachio\s+paste\b""") to "antep fıstığı ezmesi",
    Regex("""(?i)\bhazelnut\s+paste\b""") to "fındık ezmesi",
    Regex("""(?i)\bsunflower\s+oil\b""") to "ayçiçek yağı",
    Regex("""(?i)\bpalm\s+oil\b""") to "palm yağı",
    Regex("""(?i)\bcottonseed\s+oil\b""") to "pamuk yağı",
    Regex("""(?i)\bvegetable\s+oil\b""") to "bitkisel yağ",
    Regex("""(?i)\bsoy\s+lecithin\b""") to "soya lesitini",
    Regex("""(?i)\bsunflower\s+lecithin\b""") to "ayçiçek lesitini",
    Regex("""(?i)\bnatural\s+flavo[u]?r(ing)?\b""") to "doğal aroma verici",
    Regex("""(?i)\bartificial\s+flavo[u]?r(ing)?\b""") to "yapay aroma verici",
    Regex("""(?i)\bflavo[u]?r(ing)?\b""") to "aroma verici",
    Regex("""(?i)\bemulsifier\b""") to "emülgatör",
    Regex("""(?i)\bpistachio(s)?\b""") to "antep fıstığı",
    Regex("""(?i)\bhazelnut(s)?\b""") to "fındık",
    Regex("""(?i)\balmond(s)?\b""") to "badem",
    Regex("""(?i)\bpeanut(s)?\b""") to "yer fıstığı",
    Regex("""(?i)\bwalnut(s)?\b""") to "ceviz",
    Regex("""(?i)\bcashew(s)?\b""") to "kaju",
    Regex("""(?i)\bsugar\b""") to "şeker",
    Regex("""(?i)\bsalt\b""") to "tuz",
    Regex("""(?i)\bvanilla\b""") to "vanilin",
    Regex("""(?i)\bcocoa\s+powder\b""") to "kakao tozu",
    Regex("""(?i)\bcocoa\s+butter\b""") to "kakao yağı",
    Regex("""(?i)\bcocoa\b""") to "kakao",
    Regex("""(?i)\bwater\b""") to "su"
)

fun translateIngredientsIfEnglish(raw: String): String {
    val clean = raw.replace("_", "").trim()
    if (clean.isBlank()) return ""
    var out = clean
    IngredientPhrasesTr.forEach { (pattern, tr) ->
        out = out.replace(pattern, tr)
    }
    return out.replaceFirstChar { ch ->
        if (ch.isLowerCase()) ch.titlecase(Locale("tr", "TR")) else ch.toString()
    }
}

@Entity(tableName = "e_codes")
data class ECodeEntity(
    @PrimaryKey val kod: String, val codeNorm: String, val ad: String, val kaynak: String,
    val kisaVade: String, val uzunVade: String, val alerji: String, val blockId: String,
    val searchText: String, val islev: String, val mevzuat: String, val dosya: String
) {
    fun aliases(): List<String> {
        val m = Regex("""(.+?)\(([ivx]+)\)-\(([ivx]+)\)""").matchEntire(fold(kod).replace(" ", ""))
            ?: return listOf(codeNorm)
        val (base, a, b) = m.destructured
        return listOf(codeNorm, codeNorm(base), codeNorm(base + a), codeNorm(base + b))
    }
    val number get() = Regex("""\d+""").find(kod)?.value?.toInt() ?: 0
}

@Entity(tableName = "barcode_products")
data class BarcodeProductEntity(
    @PrimaryKey val barkod: String, val ad: String, val marka: String,
    val alerjen: String, val eslesme: String, val cekilme: Long,
    val icindekiler: String, val besin: String, val izler: String
)

@Entity(tableName = "barcode_overrides")
data class BarcodeOverrideEntity(
    @PrimaryKey val barkod: String,
    val ad: String,
    val icindekiler: String,
    val alerjen: String = "",
    val guncellenme: Long
)

@Entity(tableName = "blocks")
data class BlockEntity(@PrimaryKey val id: String, val title: String, val aralik: String, val note: String, val sira: Int)

@Entity(tableName = "meta")
data class Meta(@PrimaryKey val id: Int, val version: Int)

@Dao interface EDao {
    @Query("SELECT * FROM e_codes") suspend fun codes(): List<ECodeEntity>
    @Query("SELECT * FROM blocks ORDER BY sira") suspend fun blocks(): List<BlockEntity>
    @Query("SELECT version FROM meta WHERE id=0") suspend fun version(): Int?
    @Query("SELECT * FROM barcode_products WHERE barkod=:b") suspend fun product(b: String): BarcodeProductEntity?
    @Query("SELECT * FROM barcode_overrides") suspend fun overrides(): List<BarcodeOverrideEntity>
    @Query("SELECT * FROM barcode_overrides WHERE barkod=:b") suspend fun override(b: String): BarcodeOverrideEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putCodes(x: List<ECodeEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putBlocks(x: List<BlockEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putMeta(x: Meta)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putProduct(x: BarcodeProductEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun putProductsIfAbsent(x: List<BarcodeProductEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putOverride(x: BarcodeOverrideEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putOverrides(x: List<BarcodeOverrideEntity>)
    @Query("DELETE FROM barcode_overrides WHERE barkod=:b") suspend fun deleteOverride(b: String)
    @Query("DELETE FROM e_codes") suspend fun clearCodes()
    @Query("DELETE FROM blocks") suspend fun clearBlocks()
    @Query("DELETE FROM barcode_products") suspend fun clearProducts()
}

@Database(
    entities = [ECodeEntity::class, BarcodeProductEntity::class, BarcodeOverrideEntity::class, BlockEntity::class, Meta::class],
    version = 8,
    exportSchema = false
)
abstract class Db : RoomDatabase() { abstract fun dao(): EDao }

private data class Manifest(val schema_version: Int, val blocks: List<ManifestBlock>)
private data class ManifestBlock(val id: String, val file: String, val range: String, val title: String)
private data class BlockFile(val not: String, val kodlar: List<Code>)
private data class Code(
    val kod: String, val ad: String, val kaynak: String, val kisa_vade: String,
    val uzun_vade: String, val alerji_kanserojenlik: String, val islev: String?, val mevzuat: String?, val dosya: String?
)

data class OffProduct(
    val product_name: String?,
    val product_name_tr: String?,
    val product_name_en: String?,
    val generic_name_tr: String?,
    val generic_name: String?,
    val brands: String?,
    val allergens: String?,
    val allergens_from_ingredients: String?,
    val additives_tags: List<String>?,
    val ingredients_text_tr: String?,
    val ingredients_text: String?,
    val ingredients_text_en: String?,
    val allergens_hierarchy: List<String>?,
    val allergens_tags: List<String>?,
    val traces_tags: List<String>?,
    val nutriments: Map<String, Any?>?
)
data class OffResponse(val status: Int?, val product: OffProduct?)
interface OffApi {
    @GET("api/v2/product/{code}?lc=tr&cc=tr&fields=product_name,product_name_tr,product_name_en,generic_name_tr,generic_name,brands,allergens,allergens_from_ingredients,allergens_hierarchy,allergens_tags,traces_tags,additives_tags,ingredients_text_tr,ingredients_text,ingredients_text_en,nutriments")
    suspend fun product(@Path("code") code: String): OffResponse
}

const val UNVERIFIED = "dogrulanmadi"
fun match(tag: String, all: List<ECodeEntity>): Pair<String, List<ECodeEntity>> {
    val n = codeNorm(tag.substringAfter(':'))
    all.filter { n in it.aliases() }.let { if (it.isNotEmpty()) return "tam" to it }
    val base = Regex("""(e\d{3,4}[a-hj-uwyz]?)[ivx]+""").matchEntire(n)?.groupValues?.get(1) ?: n
    var hit = all.filter { base in it.aliases() }
    if (hit.isEmpty()) {
        val main = Regex("""e\d+""").find(n)?.value
        hit = all.filter { Regex("""e\d+""").find(it.codeNorm)?.value == main }
    }
    return (if (hit.isEmpty()) UNVERIFIED else "ana") to hit
}

val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("DELETE FROM barcode_products")
        listOf("icindekiler", "besin", "izler").forEach {
            db.execSQL("ALTER TABLE barcode_products ADD COLUMN $it TEXT NOT NULL DEFAULT ''")
        }
    }
}

val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("DELETE FROM barcode_products")
    }
}

val MIGRATION_6_7 = object : androidx.room.migration.Migration(6, 7) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `barcode_overrides` (`barkod` TEXT NOT NULL, `ad` TEXT NOT NULL, `icindekiler` TEXT NOT NULL, `guncellenme` INTEGER NOT NULL, PRIMARY KEY(`barkod`))"
        )
    }
}

val MIGRATION_7_8 = object : androidx.room.migration.Migration(7, 8) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `barcode_overrides_new` (`barkod` TEXT NOT NULL, `ad` TEXT NOT NULL, `icindekiler` TEXT NOT NULL, `alerjen` TEXT NOT NULL DEFAULT '', `guncellenme` INTEGER NOT NULL, PRIMARY KEY(`barkod`))"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO `barcode_overrides_new` (`barkod`, `ad`, `icindekiler`, `alerjen`, `guncellenme`) SELECT `barkod`, `ad`, `icindekiler`, '', `guncellenme` FROM `barcode_overrides`"
        )
        db.execSQL("DROP TABLE `barcode_overrides`")
        db.execSQL("ALTER TABLE `barcode_overrides_new` RENAME TO `barcode_overrides`")
    }
}

private fun firstText(vararg s: String?) = s.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()

private fun formatNutriments(n: Map<String, Any?>?): String {
    fun num(k: String) = n?.get(k)?.toString()?.replace(',', '.')?.toDoubleOrNull()
    val df = DecimalFormat("0.##", DecimalFormatSymbols(Locale("tr", "TR")))
    val energy = listOfNotNull(
        num("energy-kcal_100g")?.let { "${df.format(it)} kcal" },
        (num("energy-kj_100g") ?: num("energy_100g"))?.let { "${df.format(it)} kJ" }
    ).joinToString(" / ")
    val rows = listOf(
        "Yağ" to "fat",
        "Doymuş yağ" to "saturated-fat",
        "Karbonhidrat" to "carbohydrates",
        "Şekerler" to "sugars",
        "Lif" to "fiber",
        "Protein" to "proteins",
        "Tuz" to "salt"
    ).mapNotNull { (label, key) -> num("${key}_100g")?.let { "$label: ${df.format(it)} g" } }
    return (listOfNotNull(energy.takeIf { it.isNotEmpty() }?.let { "Enerji: $it" }) + rows).joinToString("\n")
}

private val AllergenWords = listOf(
    "Antep fıstığı" to "antep fisti|pistachio", "Yer fıstığı" to "yer fisti|peanut",
    "Fındık" to "findi[kg]|hazelnut", "Ceviz" to "(?<!hindistan )(?<!muskat )cevi[zd]|walnut",
    "Badem" to "badem|almond", "Kaju" to "kaju|cashew",
    "Süt" to "sut(u|lu)?\\b|peynir ?alti|laktoz|milk\\b", "Soya" to "soya|soy\\b",
    "Gluten" to "gluten|bugday|arpa\\b|cavdar|yulaf|wheat", "Yumurta" to "yumurta|eggs?\\b", "Susam" to "susam|sesame"
).map { (name, pattern) -> name to Regex("""\b($pattern)""") }

fun allergensInText(text: String): Pair<List<String>, List<String>> {
    val parts = text.split(Regex("""[.;!\n]+""")).map(::fold)
        .filterNot { Regex("""icermez|yoktur|\bfree\b""").containsMatchIn(it) }
    val (traces, main) = parts.partition { Regex("""eser|icerebilir|may contain|trace""").containsMatchIn(it) }
    fun find(list: List<String>) = AllergenWords.filter { (_, r) -> list.any(r::containsMatchIn) }.map { it.first }
    return find(main) to find(traces)
}

fun allergenSummary(p: BarcodeProductEntity): String {
    val (inText, traceText) = allergensInText(p.icindekiler)
    val traces = (p.izler.split(", ").filter { it.isNotBlank() } + traceText).distinct()
    val lines = listOfNotNull(
        p.alerjen.takeIf { it.isNotBlank() }?.let { "Kayıtlı alerjen: $it" },
        inText.takeIf { it.isNotEmpty() }?.let { "İçindekiler metninde: ${it.joinToString(", ")}" },
        traces.takeIf { it.isNotEmpty() }?.let { "Eser miktarda içerebilir: ${it.joinToString(", ")}" }
    )
    return if (lines.isEmpty()) "" else "Dikkat: ambalajdaki alerjen uyarısını esas alın.\n" + lines.joinToString("\n")
}

data class AdditiveCard(val item: ECodeEntity, val labels: List<String>, val exact: Boolean)
data class AdditiveResult(val cards: List<AdditiveCard>, val ambiguous: List<Pair<String, List<ECodeEntity>>>, val unverified: List<String>)

fun groupAdditives(eslesme: String, all: List<ECodeEntity>): AdditiveResult {
    fun main(s: String) = Regex("""e\d+""").find(codeNorm(s))?.value
    val found = eslesme.lines().filter { it.isNotBlank() }.map { line ->
        val tag = line.substringBefore('|')
        tag.substringAfter(':').uppercase(Locale.ROOT) to match(tag, all)
    }
    val cards = LinkedHashMap<String, AdditiveCard>()
    fun put(e: ECodeEntity, label: String, exact: Boolean) {
        val old = cards[e.kod]
        cards[e.kod] = AdditiveCard(e, (old?.labels.orEmpty() + label).distinct(), exact || old?.exact == true)
    }
    found.filter { it.second.first == "tam" }.forEach { (label, m) -> m.second.forEach { put(it, label, true) } }
    val ambiguous = mutableListOf<Pair<String, List<ECodeEntity>>>()
    val unverified = mutableListOf<String>()
    found.filter { it.second.first != "tam" }.forEach { (label, m) ->
        val same = cards.values.filter { main(it.item.kod) == main(label) }.map { it.item }
        when {
            same.isNotEmpty() -> same.forEach { put(it, label, false) }
            m.second.isEmpty() -> unverified += label
            m.second.size == 1 -> put(m.second.first(), label, false)
            else -> ambiguous += label to m.second
        }
    }
    return AdditiveResult(cards.values.toList(), ambiguous, unverified.distinct())
}

fun applyOverride(product: BarcodeProductEntity, ov: BarcodeOverrideEntity?): BarcodeProductEntity {
    if (ov == null) return product
    return product.copy(
        ad = ov.ad.trim().ifBlank { product.ad },
        icindekiler = ov.icindekiler.trim().ifBlank { product.icindekiler },
        alerjen = ov.alerjen.trim().ifBlank { product.alerjen }
    )
}

class Repo(private val ctx: Context) {
    private val db = Room.databaseBuilder(ctx, Db::class.java, "ekod.db")
        .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
        .fallbackToDestructiveMigration()
        .build()
    val dao = db.dao()
    private val gson = Gson()
    private val autoBackupFile: File get() = File(ctx.filesDir, "ekod_overrides.json")

    private val api = Retrofit.Builder().baseUrl("https://tr.openfoodfacts.org/")
        .client(OkHttpClient.Builder().callTimeout(6, TimeUnit.SECONDS).addInterceptor {
            it.proceed(it.request().newBuilder()
                .header("User-Agent", "EKodRehberi/1.0 (Android)")
                .header("Accept-Language", "tr-TR,tr;q=0.9,en;q=0.8")
                .build())
        }.build())
        .addConverterFactory(GsonConverterFactory.create()).build().create(OffApi::class.java)

    private inline fun <reified T> asset(name: String): T =
        ctx.assets.open("e_codes/$name").reader(Charsets.UTF_8).use { Gson().fromJson(it, T::class.java) }

    suspend fun importIfNeeded() {
        val m = asset<Manifest>("manifest.json")
        val currentVersion = dao.version()
        if (currentVersion == m.schema_version) {
            if (dao.overrides().isEmpty() && autoBackupFile.exists()) {
                runCatching { importOverridesJson(autoBackupFile.readText(Charsets.UTF_8)) }
            }
            return
        }
        if (dao.overrides().isNotEmpty() && !autoBackupFile.exists()) {
            runCatching { exportOverridesJson() }
        }
        val blocks = mutableListOf<BlockEntity>()
        val codes = m.blocks.flatMapIndexed { i, b ->
            val f = asset<BlockFile>(b.file)
            blocks += BlockEntity(b.id, b.title, b.range, f.not, i)
            f.kodlar.map {
                ECodeEntity(
                    it.kod, codeNorm(it.kod), it.ad, it.kaynak, it.kisa_vade, it.uzun_vade, it.alerji_kanserojenlik, b.id,
                    islev = it.islev.orEmpty(), mevzuat = it.mevzuat.orEmpty(), dosya = it.dosya.orEmpty(),
                    searchText = fold("${it.kod} ${it.ad} ${it.kaynak} ${it.kisa_vade} ${it.uzun_vade} ${it.alerji_kanserojenlik} ${it.islev.orEmpty()} ${it.mevzuat.orEmpty()}")
                )
            }
        }
        val seededProducts = readSeedProducts()
        db.withTransaction {
            dao.clearCodes(); dao.clearBlocks()
            dao.putBlocks(blocks); dao.putCodes(codes); dao.putMeta(Meta(0, m.schema_version))
            if (seededProducts.isNotEmpty()) {
                dao.putProductsIfAbsent(seededProducts)
            }
        }
    }

    private fun readSeedProducts(): List<BarcodeProductEntity> {
        val raw = runCatching {
            ctx.assets.open("e_codes/products_seed.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull() ?: return emptyList()
        val type = object : TypeToken<List<BarcodeProductEntity>>() {}.type
        return runCatching {
            gson.fromJson<List<BarcodeProductEntity>?>(raw, type)
                .orEmpty()
                .filter { it.barkod.isNotBlank() }
                .map { it.copy(barkod = it.barkod.trim()) }
        }.getOrDefault(emptyList())
    }

    private suspend fun writeAutoBackup() {
        val json = exportOverridesJson()
        autoBackupFile.writeText(json, Charsets.UTF_8)
    }

    suspend fun saveOverride(barcode: String, ad: String, icindekiler: String, alerjen: String): BarcodeOverrideEntity {
        val cleanBarcode = barcode.trim()
        val entry = BarcodeOverrideEntity(
            barkod = cleanBarcode,
            ad = ad.trim(),
            icindekiler = icindekiler.trim(),
            alerjen = alerjen.trim(),
            guncellenme = System.currentTimeMillis()
        )
        dao.putOverride(entry)
        writeAutoBackup()
        return entry
    }

    suspend fun removeOverride(barcode: String) {
        dao.deleteOverride(barcode.trim())
        writeAutoBackup()
    }

    suspend fun exportOverridesJson(): String = gson.toJson(dao.overrides())

    suspend fun importOverridesJson(json: String): Int {
        val type = object : TypeToken<List<BarcodeOverrideEntity>>() {}.type
        val parsed: List<BarcodeOverrideEntity> = gson.fromJson<List<BarcodeOverrideEntity>?>(json, type)
            .orEmpty()
            .filter { it.barkod.isNotBlank() }
            .map {
                it.copy(
                    barkod = it.barkod.trim(),
                    ad = it.ad.trim(),
                    icindekiler = it.icindekiler.trim(),
                    alerjen = it.alerjen.trim()
                )
            }
        if (parsed.isEmpty()) return 0
        dao.putOverrides(parsed)
        writeAutoBackup()
        return parsed.size
    }

    suspend fun lookup(barcode: String, all: List<ECodeEntity>, forceRefresh: Boolean = false): BarcodeProductEntity? {
        val ov = dao.override(barcode)
        val cached = dao.product(barcode)
        if (cached != null && !forceRefresh) {
            val normalized = cached.copy(
                icindekiler = translateIngredientsIfEnglish(cached.icindekiler),
                besin = cached.besin.lines().joinToString("\n") { it.trimStart() }
            )
            return applyOverride(normalized, ov)
        }
        val r = try { api.product(barcode) } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) {
            if (cached != null) return applyOverride(cached, ov)
            if (e is HttpException && e.code() == 404) {
                return ov?.let {
                    BarcodeProductEntity(barcode, it.ad, "", it.alerjen, "", System.currentTimeMillis(), it.icindekiler, "", "")
                }
            }
            throw e
        }
        val p = r.product?.takeIf { r.status != 0 } ?: return cached?.let { applyOverride(it, ov) }
        val matches = p.additives_tags.orEmpty().distinct().joinToString("\n") { tag ->
            val (status, hit) = match(tag, all)
            "$tag|$status|${hit.joinToString(";") { it.kod }}"
        }
        val allergens = translateAllergens((p.allergens_hierarchy.orEmpty() + p.allergens_tags.orEmpty() +
            listOfNotNull(p.allergens, p.allergens_from_ingredients)).joinToString(","))
        val traces = translateAllergens(p.traces_tags.orEmpty().joinToString(","))
        val name = translateProductNameFallback(firstText(
            p.product_name_tr, p.generic_name_tr, p.product_name, p.product_name_en, p.generic_name
        ))
        val ingredients = translateIngredientsIfEnglish(
            firstText(p.ingredients_text_tr, p.ingredients_text, p.ingredients_text_en)
        )
        val entity = BarcodeProductEntity(
            barcode, name, p.brands.orEmpty(), allergens, matches, System.currentTimeMillis(),
            ingredients, formatNutriments(p.nutriments), traces
        ).also { dao.putProduct(it) }
        return applyOverride(entity, ov)
    }
}
