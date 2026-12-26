package com.example.data

import androidx.annotation.DrawableRes
import com.example.R
import java.net.URL
import java.net.HttpURLConnection
import java.net.URLEncoder
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers

data class CuriousFact(
    val id: String,
    val category: String,
    val title: String,
    val summary: String,
    val detail: String,
    val readMinutes: Int,
    @DrawableRes val imageRes: Int,
    val baseLikes: Int,
    val imageUrl: String? = null
)

object CuriousFactsCatalog {
    val categories = listOf("Todos", "Espacio", "Naturaleza", "Ciencia", "Historia")

    val allFacts: List<CuriousFact> = listOf(
        CuriousFact(
            id = "fact_01",
            category = "Espacio",
            title = "En Venus un día dura más que todo su año",
            summary = "El planeta gira tan lento sobre su eje que completa una vuelta alrededor del Sol antes de terminar un solo día.",
            detail = "Una rotación completa de Venus tarda aproximadamente 243 días terrestres, mientras que su órbita alrededor del Sol dura solo 225 días. Además, gira en sentido retrógrado, por lo que allí el Sol sale por el oeste y se pone por el este.",
            readMinutes = 2,
            imageRes = R.drawable.img_fact_space,
            baseLikes = 148
        ),
        CuriousFact(
            id = "fact_02",
            category = "Naturaleza",
            title = "La medusa que puede reiniciar su ciclo de vida",
            summary = "Turritopsis dohrnii es capaz de revertir sus células adultas a un estado juvenil cuando sufre estrés o lesiones.",
            detail = "Conocida como la medusa inmortal, ante cambios bruscos de temperatura o falta de alimento transforma sus tejidos en una masa celular que vuelve a convertirse en pólipo. Es uno de los pocos ejemplos reales de transdiferenciación en la naturaleza.",
            readMinutes = 3,
            imageRes = R.drawable.img_fact_ocean,
            baseLikes = 231
        ),
        CuriousFact(
            id = "fact_03",
            category = "Ciencia",
            title = "La miel encontrada en tumbas antiguas sigue siendo comestible",
            summary = "Su bajísima humedad y pH ácido impiden que bacterias y hongos puedan reproducirse durante milenios.",
            detail = "Los arqueólogos han hallado recipientes sellados con miel de más de 3.000 años en perfecto estado de conservación. Las abejas también añaden una enzima que libera pequeñas trazas de peróxido de hidrógeno, reforzando su protección natural.",
            readMinutes = 2,
            imageRes = R.drawable.img_fact_science,
            baseLikes = 189
        ),
        CuriousFact(
            id = "fact_04",
            category = "Historia",
            title = "La Biblioteca de Alejandría prestaba mapas con fianza",
            summary = "Ptolomeo III pidió prestados los originales de tragedias griegas pagando en oro y devolvió solo copias.",
            detail = "Según los relatos antiguos, el monarca entregó un depósito enorme de plata para obtener manuscritos de Sófocles, Esquilo y Eurípides. Luego decidió conservar los originales para el catálogo real y asumir la pérdida del depósito.",
            readMinutes = 3,
            imageRes = R.drawable.img_fact_history,
            baseLikes = 164
        ),
        CuriousFact(
            id = "fact_05",
            category = "Espacio",
            title = "Hay más estrellas en el universo que granos de arena en la Tierra",
            summary = "Las estimaciones astronómicas apuntan a miles de sextillones de estrellas distribuidas en billones de galaxias.",
            detail = "Aunque las playas y desiertos de nuestro planeta parecen infinitos, el telescopio Hubble y el James Webb han revelado que una sola fracción diminuta del cielo oscuro contiene miles de galaxias completas, cada una con millones de soles.",
            readMinutes = 2,
            imageRes = R.drawable.img_fact_space,
            baseLikes = 312
        ),
        CuriousFact(
            id = "fact_06",
            category = "Naturaleza",
            title = "Los pulpos tienen tres corazones y sangre azul",
            summary = "Dos corazones bombean sangre hacia las branquias y el tercero impulsa el oxígeno al resto de su cuerpo.",
            detail = "El color azul de su sangre proviene de la hemocianina, una proteína basada en cobre que resulta mucho más eficiente que el hierro para transportar oxígeno en aguas frías y con poca concentración gaseosa.",
            readMinutes = 2,
            imageRes = R.drawable.img_fact_ocean,
            baseLikes = 276
        ),
        CuriousFact(
            id = "fact_07",
            category = "Ciencia",
            title = "El sonido viaja cuatro veces más rápido bajo el agua que en el aire",
            summary = "Al estar las moléculas mucho más juntas en estado líquido, las ondas vibratorias se transmiten con menor pérdida.",
            detail = "Mientras en el aire a temperatura ambiente el sonido ronda los 343 metros por segundo, en el océano supera los 1.480 metros por segundo. Gracias a eso, las ballenas jorobadas se escuchan a cientos de kilómetros.",
            readMinutes = 2,
            imageRes = R.drawable.img_fact_science,
            baseLikes = 142
        ),
        CuriousFact(
            id = "fact_08",
            category = "Historia",
            title = "La Universidad de Oxford es más antigua que el Imperio azteca",
            summary = "Existen registros de enseñanza en Oxford desde el año 1096, más de dos siglos antes de la fundación de Tenochtitlan.",
            detail = "El asentamiento mexica de Tenochtitlan se fundó alrededor de 1325, cuando la comunidad académica de Oxford ya llevaba generaciones funcionando y contaba con varios colegios mayores consolidados.",
            readMinutes = 2,
            imageRes = R.drawable.img_fact_history,
            baseLikes = 294
        ),
        CuriousFact(
            id = "fact_09",
            category = "Espacio",
            title = "Las huellas lunares pueden permanecer intactas millones de años",
            summary = "Sin atmósfera, lluvia ni viento en la Luna, casi nada erosiona el polvo fino llamado regolito.",
            detail = "Las marcas dejadas por las misiones Apolo solo se desgastan lentamente por el impacto de micrometeoritos y partículas solares, por lo que seguirán visibles durante muchísimo más tiempo que cualquier monumento terrestre.",
            readMinutes = 2,
            imageRes = R.drawable.img_fact_space,
            baseLikes = 205
        ),
        CuriousFact(
            id = "fact_10",
            category = "Naturaleza",
            title = "Los árboles comparten nutrientes mediante redes subterráneas de hongos",
            summary = "Las micorrizas conectan raíces vecinas y permiten intercambiar carbono, agua y señales químicas de alerta.",
            detail = "En los bosques maduros, los ejemplares más altos y soleados transfieren azúcares a brotes jóvenes que crecen en sombra. Cuando aparece una plaga, las plantas afectadas liberan señales que preparan defensas en árboles cercanos.",
            readMinutes = 3,
            imageRes = R.drawable.img_fact_ocean,
            baseLikes = 259
        ),
        CuriousFact(
            id = "fact_11",
            category = "Ciencia",
            title = "Los plátanos emiten una cantidad diminuta e inofensiva de radiación natural",
            summary = "Contienen potasio-40, un isótopo natural presente también en el cuerpo humano y en muchos alimentos diarios.",
            detail = "La dosis es tan insignificante que los científicos la usan con humor como unidad didáctica: comer decenas de plátanos equivale a una fracción mínima de la radiación ambiental que recibimos al aire libre cada día.",
            readMinutes = 2,
            imageRes = R.drawable.img_fact_science,
            baseLikes = 177
        ),
        CuriousFact(
            id = "fact_12",
            category = "Historia",
            title = "Los antiguos romanos usaban una mezcla de ceniza volcánica para su hormigón",
            summary = "Ese material permitía que los puertos marinos se volvieran más resistentes al contacto con el agua salada.",
            detail = "A diferencia del cemento moderno que se deteriora con el paso de las décadas, el hormigón romano con puzolana formaba cristales minerales con el agua de mar que sellaban pequeñas grietas de forma natural.",
            readMinutes = 3,
            imageRes = R.drawable.img_fact_history,
            baseLikes = 218
        )
    )

    fun factById(id: String?): CuriousFact =
        id?.let { onlineFacts[it] } ?: allFacts.firstOrNull { it.id == id } ?: allFacts.first()

    // Datos traídos de internet mientras la app está abierta
    private val onlineFacts = java.util.concurrent.ConcurrentHashMap<String, CuriousFact>()

    const val USER_AGENT = "DatoDia/1.0 (https://github.com/jesus823/datosCuriosos)"

    private val images = mapOf(
        "Espacio" to R.drawable.img_fact_space,
        "Naturaleza" to R.drawable.img_fact_ocean,
        "Ciencia" to R.drawable.img_fact_science,
        "Historia" to R.drawable.img_fact_history
    )

    // En cada consulta se elige un tema al azar dentro de la categoría
    private val topics = mapOf(
        "Espacio" to listOf("galaxia", "exoplaneta", "asteroide", "nebulosa", "cometa astronomía", "sonda espacial", "luna planeta"),
        "Naturaleza" to listOf("especie mamífero", "especie ave", "especie pez", "especie insecto", "planta flor", "volcán", "parque nacional"),
        "Ciencia" to listOf("elemento químico", "mineral", "física fenómeno", "biología célula", "invento", "matemáticas teorema"),
        "Historia" to listOf("imperio antiguo", "civilización arqueología", "batalla siglo", "faraón", "castillo medieval", "monumento histórico")
    )

    /** Varios artículos al azar de Wikipedia en español, cada uno con su foto. */
    suspend fun onlineBatch(category: String): List<CuriousFact> = coroutineScope {
        val wanted = if (category in topics) listOf(category) else topics.keys.toList()
        val perCategory = if (wanted.size == 1) 20 else 6
        wanted.map { async(Dispatchers.IO) { search(it, perCategory) } }
            .awaitAll()
            .flatten()
            .distinctBy { it.id }
            .shuffled()
    }

    private fun search(category: String, limit: Int): List<CuriousFact> = try {
        val topic = URLEncoder.encode(topics.getValue(category).random(), "UTF-8")
        val connection = URL(
            "https://es.wikipedia.org/w/api.php?action=query&format=json&formatversion=2" +
                "&generator=search&gsrsearch=$topic&gsrsort=random&gsrlimit=$limit" +
                "&prop=extracts%7Cpageimages&exintro=1&explaintext=1&exlimit=$limit" +
                "&piprop=thumbnail&pithumbsize=960"
        ).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            connection.useCaches = false
            connection.setRequestProperty("User-Agent", USER_AGENT)
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val pages = json.optJSONObject("query")?.optJSONArray("pages")
            (0 until (pages?.length() ?: 0)).mapNotNull { i ->
                val page = pages!!.getJSONObject(i)
                val text = page.optString("extract").trim()
                val image = page.optJSONObject("thumbnail")?.optString("source").orEmpty()
                // Solo artículos con foto y con texto suficiente
                if (text.length < 200 || image.isBlank()) return@mapNotNull null
                CuriousFact(
                    id = "wk_${page.getLong("pageid")}",
                    category = category,
                    title = page.getString("title"),
                    summary = text.take(160).substringBeforeLast(' ') + "…",
                    detail = "${text.take(1500)}${if (text.length > 1500) "…" else ""}\n\nFuente: Wikipedia (CC BY-SA)",
                    readMinutes = 1,
                    imageRes = images.getValue(category),
                    baseLikes = (100..400).random(),
                    imageUrl = image
                ).also { onlineFacts[it.id] = it }
            }
        } finally {
            connection.disconnect()
        }
    } catch (e: Exception) {
        emptyList()
    }

    private val featuredPool = java.util.concurrent.ConcurrentLinkedQueue<CuriousFact>()

    /** Dato destacado. Sin internet usa los datos guardados. */
    suspend fun onlineFact(): CuriousFact {
        if (featuredPool.isEmpty()) featuredPool.addAll(onlineBatch(topics.keys.random()))
        return featuredPool.poll() ?: randomFact()
    }

    // Baraja: no repite ningún dato hasta haberlos mostrado todos
    private val pendingFacts = ArrayDeque<CuriousFact>()

    @Synchronized
    fun randomFact(excludingId: String? = null): CuriousFact {
        if (pendingFacts.isEmpty()) pendingFacts.addAll(allFacts.shuffled())
        val index = pendingFacts.indexOfFirst { it.id != excludingId }
        return pendingFacts.removeAt(if (index >= 0) index else 0)
    }
}
