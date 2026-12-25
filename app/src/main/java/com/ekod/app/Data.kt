package com.ekod.app

import android.content.Context
import androidx.room.*
import com.google.gson.Gson
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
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
    "lupin" to "Acı bakla"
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
            .replace(Regex("(?i)chewing[- ]gum"), "")
            .replace(Regex("(?i)go[uû]t\\s+mastic"), "")
            .replace(Regex("(?i)sans\\s+sucre"), "")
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

@Entity(tableName = "e_codes")
data class ECodeEntity(@PrimaryKey val kod: String, val codeNorm: String, val ad: String, val kaynak: String,
    val kisaVade: String, val uzunVade: String, val alerji: String, val blockId: String, val searchText: String, val islev: String, val mevzuat: String, val dosya: String) {
    fun aliases(): List<String> {
        val m = Regex("(.+?)\\(([ivx]+)\\)-\\(([ivx]+)\\)").matchEntire(fold(kod).replace(" ", ""))
            ?: return listOf(codeNorm)
        val (base, a, b) = m.destructured
        return listOf(codeNorm, codeNorm(base), codeNorm(base + a), codeNorm(base + b))
    }
    val number get() = Regex("\\d+").find(kod)?.value?.toInt() ?: 0
}
@Entity(tableName = "barcode_products")
data class BarcodeProductEntity(@PrimaryKey val barkod: String, val ad: String, val marka: String,
    val alerjen: String, val eslesme: String, val cekilme: Long)
@Entity(tableName = "blocks")
data class BlockEntity(@PrimaryKey val id: String, val title: String, val aralik: String, val note: String, val sira: Int)
@Entity(tableName = "meta")
data class Meta(@PrimaryKey val id: Int, val version: Int)

@Dao interface EDao {
    @Query("SELECT * FROM e_codes") suspend fun codes(): List<ECodeEntity>
    @Query("SELECT * FROM blocks ORDER BY sira") suspend fun blocks(): List<BlockEntity>
    @Query("SELECT version FROM meta WHERE id=0") suspend fun version(): Int?
    @Query("SELECT * FROM barcode_products WHERE barkod=:b") suspend fun product(b: String): BarcodeProductEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putCodes(x: List<ECodeEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putBlocks(x: List<BlockEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putMeta(x: Meta)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putProduct(x: BarcodeProductEntity)
    @Query("DELETE FROM e_codes") suspend fun clearCodes()
    @Query("DELETE FROM blocks") suspend fun clearBlocks()
    @Query("DELETE FROM barcode_products") suspend fun clearProducts()
}
@Database(entities = [ECodeEntity::class, BarcodeProductEntity::class, BlockEntity::class, Meta::class], version = 4, exportSchema = false)
abstract class Db : RoomDatabase() { abstract fun dao(): EDao }

private data class Manifest(val schema_version: Int, val blocks: List<ManifestBlock>)
private data class ManifestBlock(val id: String, val file: String, val range: String, val title: String)
private data class BlockFile(val not: String, val kodlar: List<Code>)
private data class Code(val kod: String, val ad: String, val kaynak: String, val kisa_vade: String,
    val uzun_vade: String, val alerji_kanserojenlik: String, val islev: String?, val mevzuat: String?, val dosya: String?)

data class OffProduct(
    val product_name: String?,
    val product_name_tr: String?,
    val product_name_en: String?,
    val generic_name_tr: String?,
    val generic_name: String?,
    val brands: String?,
    val allergens: String?,
    val allergens_from_ingredients: String?,
    val additives_tags: List<String>?
)
data class OffResponse(val status: Int?, val product: OffProduct?)
interface OffApi {
    @GET("api/v2/product/{code}?lc=tr&cc=tr&fields=product_name,product_name_tr,product_name_en,generic_name_tr,generic_name,brands,allergens,allergens_from_ingredients,additives_tags")
    suspend fun product(@Path("code") code: String): OffResponse
}

const val UNVERIFIED = "dogrulanmadi"
fun match(tag: String, all: List<ECodeEntity>): Pair<String, List<ECodeEntity>> {
    val n = codeNorm(tag.substringAfter(':'))
    all.filter { n in it.aliases() }.let { if (it.isNotEmpty()) return "tam" to it }
    val base = Regex("(e\\d{3,4}[a-hj-uwyz]?)[ivx]+").matchEntire(n)?.groupValues?.get(1) ?: n
    var hit = all.filter { base in it.aliases() }
    if (hit.isEmpty()) {
        val main = Regex("e\\d+").find(n)?.value
        hit = all.filter { Regex("e\\d+").find(it.codeNorm)?.value == main }
    }
    return (if (hit.isEmpty()) UNVERIFIED else "ana") to hit
}

class Repo(private val ctx: Context) {
    private val db = Room.databaseBuilder(ctx, Db::class.java, "ekod.db").fallbackToDestructiveMigration().build()
    val dao = db.dao()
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
        if (dao.version() == m.schema_version) return
        val blocks = mutableListOf<BlockEntity>()
        val codes = m.blocks.flatMapIndexed { i, b ->
            val f = asset<BlockFile>(b.file)
            blocks += BlockEntity(b.id, b.title, b.range, f.not, i)
            f.kodlar.map {
                ECodeEntity(it.kod, codeNorm(it.kod), it.ad, it.kaynak, it.kisa_vade, it.uzun_vade, it.alerji_kanserojenlik, b.id,
                    islev = it.islev.orEmpty(), mevzuat = it.mevzuat.orEmpty(), dosya = it.dosya.orEmpty(), searchText =
                    fold("${it.kod} ${it.ad} ${it.kaynak} ${it.kisa_vade} ${it.uzun_vade} ${it.alerji_kanserojenlik} ${it.islev.orEmpty()} ${it.mevzuat.orEmpty()}"))
            }
        }
        db.withTransaction {
            dao.clearCodes(); dao.clearBlocks(); dao.clearProducts()
            dao.putBlocks(blocks); dao.putCodes(codes); dao.putMeta(Meta(0, m.schema_version))
        }
    }

    suspend fun lookup(barcode: String, all: List<ECodeEntity>): BarcodeProductEntity? {
        dao.product(barcode)?.let { cached ->
            val translatedAllergens = translateAllergens(cached.alerjen)
            val translatedName = translateProductNameFallback(cached.ad)
            if (translatedAllergens != cached.alerjen || translatedName != cached.ad) {
                return cached.copy(ad = translatedName, alerjen = translatedAllergens).also { dao.putProduct(it) }
            }
            return cached
        }
        val r = try { api.product(barcode) } catch (e: HttpException) { if (e.code() == 404) return null else throw e }
        val p = r.product?.takeIf { r.status != 0 } ?: return null
        val matches = p.additives_tags.orEmpty().joinToString("\n") { tag ->
            val (status, hit) = match(tag, all)
            "$tag|$status|${hit.joinToString(";") { it.kod }}"
        }
        val rawAllergens = listOfNotNull(p.allergens, p.allergens_from_ingredients).filter { it.isNotBlank() }.joinToString(",")
        val allergens = translateAllergens(rawAllergens)

        val rawName = listOfNotNull(
            p.product_name_tr,
            p.generic_name_tr,
            p.product_name,
            p.product_name_en,
            p.generic_name
        ).map { it.trim() }.firstOrNull { it.isNotBlank() }.orEmpty()

        val resolvedName = translateProductNameFallback(rawName)

        return BarcodeProductEntity(barcode, resolvedName,
            p.brands.orEmpty(), allergens, matches, System.currentTimeMillis()).also { dao.putProduct(it) }
    }
}
