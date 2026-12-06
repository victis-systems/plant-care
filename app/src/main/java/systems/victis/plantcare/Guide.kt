package systems.victis.plantcare

import java.text.Normalizer

/**
 * A built-in guide to common houseplants, so a new plant starts with a sensible schedule instead of a
 * blank form. The numbers are starting points for a typical home; the app learns from the person's own
 * watering and suggests changes. Written for this app; no outside database, nothing downloaded.
 *
 * [pets]: true = not known to be poisonous to cats and dogs, false = poisonous to cats and dogs,
 * null = depends on the exact kind.
 */
data class Species(
    val id: String,
    val name: String,
    val also: String,
    val summer: Int,
    val winter: Int,
    val light: Light,
    val humid: Boolean,
    val feed: Int,
    val pets: Boolean?,
    val tip: String,
)

object Guide {
    private fun s(id: String, name: String, also: String, summer: Int, winter: Int, light: Light, humid: Boolean, feed: Int, pets: Boolean?, tip: String) =
        Species(id, name, also, summer, winter, light, humid, feed, pets, tip)

    private val L = Light.LOW
    private val M = Light.MEDIUM
    private val B = Light.BRIGHT
    private val S = Light.SUN

    val all: List<Species> = listOf(
        s("aglaonema", "Chinese evergreen", "Aglaonema", 8, 12, L, false, 30, false, "Let the top third of the soil dry before watering. Keep it away from cold drafts."),
        s("aloe", "Aloe vera", "Aloe", 14, 28, S, false, 60, false, "Water deeply, then let the soil dry right through. Too much water rots it."),
        s("alocasia", "Elephant ear", "Alocasia", 6, 10, B, true, 30, false, "Likes steady moisture and humid air. It may drop leaves in winter and grow back in spring."),
        s("anthurium", "Anthurium", "Flamingo flower", 7, 11, B, true, 30, false, "Water when the top inch is dry. Flowers last longer out of direct sun."),
        s("areca", "Areca palm", "Dypsis lutescens, butterfly palm", 6, 10, B, true, 30, true, "Keep the soil lightly moist but never soggy. Brown tips mean dry air or hard water."),
        s("african-violet", "African violet", "Saintpaulia", 5, 8, M, false, 21, true, "Water from below or at the soil, not on the leaves. Room-temperature water only."),
        s("asparagus-fern", "Asparagus fern", "Asparagus setaceus", 5, 8, M, true, 30, false, "Keep it evenly moist. Yellow needles usually mean too dry or too dark."),
        s("begonia", "Begonia", "Rex begonia, angel wing", 6, 9, M, true, 21, false, "Let the top inch dry between waterings and keep water off the leaves."),
        s("bird-of-paradise", "Bird of paradise", "Strelitzia reginae", 7, 12, S, false, 21, false, "Wants lots of light. Water when the top two inches are dry."),
        s("birds-nest-fern", "Bird's nest fern", "Asplenium nidus", 5, 8, M, true, 30, true, "Water around the soil, not into the centre of the rosette, so it doesn't rot."),
        s("boston-fern", "Boston fern", "Nephrolepis exaltata", 3, 5, M, true, 30, true, "Never let it dry out completely. It loves a steamy bathroom."),
        s("bromeliad", "Bromeliad", "Guzmania, urn plant", 7, 14, B, true, 60, true, "Keep a little water in the central cup and change it every week or two."),
        s("cactus", "Cactus", "Cacti", 14, 35, S, false, 60, null, "Water only when the soil is bone dry. Barely water at all in winter."),
        s("calathea", "Calathea", "Goeppertia, rattlesnake plant", 5, 8, M, true, 30, true, "Keep the soil slightly moist. Curling leaves mean it's thirsty; crispy edges mean dry air."),
        s("cast-iron", "Cast iron plant", "Aspidistra elatior", 10, 16, L, false, 60, true, "Very forgiving. Let the top half of the soil dry out."),
        s("christmas-cactus", "Christmas cactus", "Schlumbergera, holiday cactus", 7, 12, B, false, 30, true, "Unlike desert cacti it likes regular water. Long cool nights in autumn bring flowers."),
        s("croton", "Croton", "Codiaeum variegatum", 5, 8, S, true, 30, false, "Needs bright light to keep its colours. Keep the soil lightly moist."),
        s("dieffenbachia", "Dumb cane", "Dieffenbachia", 7, 10, M, false, 30, false, "Water when the top inch is dry. Its sap irritates skin, so wear gloves when trimming."),
        s("dracaena", "Dragon tree", "Dracaena marginata", 10, 16, M, false, 30, false, "Let the top half dry. Brown tips can come from tap water; try filtered or rain water."),
        s("echeveria", "Echeveria", "Succulent rosette", 14, 28, S, false, 60, true, "Soak and dry: water fully, then wait until the soil is completely dry."),
        s("english-ivy", "English ivy", "Hedera helix", 6, 10, M, false, 30, false, "Likes cool rooms and evenly moist soil. Mist now and then against spider mites."),
        s("fiddle-leaf", "Fiddle leaf fig", "Ficus lyrata", 8, 12, B, false, 30, false, "Hates being moved. Water when the top two inches are dry."),
        s("fittonia", "Nerve plant", "Fittonia", 4, 6, M, true, 30, true, "Faints dramatically when dry and perks up after a drink. Keep it out of direct sun."),
        s("haworthia", "Haworthia", "Zebra plant succulent", 14, 28, B, false, 60, true, "Water when the soil is fully dry. Fine on a bright windowsill."),
        s("heartleaf-philodendron", "Heartleaf philodendron", "Philodendron hederaceum", 7, 12, M, false, 30, false, "Let the top inch dry. Pinch the vine tips to keep it full."),
        s("hoya", "Wax plant", "Hoya carnosa", 10, 16, B, false, 30, true, "Let it dry between waterings. Don't cut off old flower stalks; it flowers from them again."),
        s("jade", "Jade plant", "Crassula ovata, money plant", 14, 28, S, false, 60, false, "Water when the soil is dry. Wrinkled leaves mean thirsty, soft leaves mean too wet."),
        s("kalanchoe", "Kalanchoe", "Flaming Katy", 14, 21, S, false, 30, false, "Treat it like a succulent: water well, then let it dry."),
        s("maranta", "Prayer plant", "Maranta leuconeura", 5, 8, M, true, 30, true, "Its leaves fold up at night. Keep the soil lightly moist; filtered water helps."),
        s("monstera", "Monstera", "Monstera deliciosa, Swiss cheese plant", 7, 12, B, false, 30, false, "Water when the top two inches are dry. Give it a pole to climb."),
        s("monstera-adansonii", "Swiss cheese vine", "Monstera adansonii", 6, 10, B, true, 30, false, "Likes more humidity than its big cousin. Let the top inch dry."),
        s("money-tree", "Money tree", "Pachira aquatica", 9, 14, B, false, 30, true, "Water when the top half of the soil is dry. Turn it often so it grows straight."),
        s("orchid", "Moth orchid", "Phalaenopsis", 7, 12, B, true, 30, true, "Water when the roots turn silvery. Let it drain fully; never leave it standing in water."),
        s("parlor-palm", "Parlor palm", "Chamaedorea elegans", 7, 12, L, false, 30, true, "Copes with low light. Let the top inch dry between waterings."),
        s("peace-lily", "Peace lily", "Spathiphyllum", 6, 10, L, true, 30, false, "Droops when it's thirsty and stands up again within hours of a drink."),
        s("peperomia", "Baby rubber plant", "Peperomia obtusifolia", 10, 16, M, false, 30, true, "Thick leaves hold water, so let the soil dry halfway."),
        s("pilea", "Chinese money plant", "Pilea peperomioides", 7, 12, B, false, 30, true, "Turn it every week; it leans towards the light. Pups at the base can be potted up."),
        s("polka-dot", "Polka dot plant", "Hypoestes", 4, 7, B, true, 21, true, "Keep it moist and pinch the tips to stop it getting leggy."),
        s("ponytail-palm", "Ponytail palm", "Beaucarnea recurvata", 14, 28, S, false, 60, true, "Stores water in its trunk. Water only when the soil is dry."),
        s("pothos", "Pothos", "Epipremnum aureum, devil's ivy", 7, 12, M, false, 30, false, "Let the top inch or two dry. Droopy leaves mean it needs water."),
        s("rosemary", "Rosemary", "Salvia rosmarinus", 7, 12, S, false, 30, true, "Needs a sunny window. Let the top inch dry, but don't let it dry out fully."),
        s("basil", "Basil", "Sweet basil", 2, 3, S, false, 21, true, "Thirsty and sun-loving. Pick from the top to keep it bushy."),
        s("rubber-plant", "Rubber plant", "Ficus elastica", 9, 14, B, false, 30, false, "Water when the top two inches are dry. Wipe the big leaves to keep them shiny."),
        s("snake-plant", "Snake plant", "Dracaena trifasciata, Sansevieria", 14, 30, L, false, 60, false, "Hard to kill except by overwatering. Let it dry right through."),
        s("spider-plant", "Spider plant", "Chlorophytum comosum", 7, 12, M, false, 30, true, "Let the top inch dry. Baby plants on runners root easily in water."),
        s("string-of-pearls", "String of pearls", "Senecio rowleyanus, Curio", 14, 24, B, false, 60, false, "Water when the pearls look slightly wrinkled. Shallow pot, gritty soil."),
        s("syngonium", "Arrowhead plant", "Syngonium podophyllum", 6, 10, M, false, 30, false, "Keep the soil lightly moist. Trim it to keep it bushy."),
        s("tradescantia", "Inch plant", "Tradescantia zebrina, wandering dude", 6, 10, B, false, 30, false, "Let the top inch dry. Cuttings root in a glass of water within days."),
        s("zz-plant", "ZZ plant", "Zamioculcas zamiifolia", 14, 28, L, false, 60, false, "Stores water in thick roots. Water only when the soil is completely dry."),
    ).sortedBy { it.name.lowercase() }

    private val byId: Map<String, Species> = all.associateBy { it.id }

    fun byId(id: String): Species? = byId[id]

    private fun fold(t: String): String =
        Normalizer.normalize(t, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase().replace('\'', ' ').trim()

    /** Plants whose name or other names contain every word of [query]. Empty query lists everything. */
    fun search(query: String): List<Species> {
        val words = fold(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return all
        val hits = all.filter { sp -> val hay = fold(sp.name + " " + sp.also); words.all { hay.contains(it) } }
        val q = fold(query)
        return hits.sortedBy { if (fold(it.name).startsWith(q)) 0 else 1 }
    }

    fun petsLine(pets: Boolean?): String = when (pets) {
        true -> "Not known to be poisonous to cats or dogs"
        false -> "Poisonous to cats and dogs if chewed"
        null -> "Some kinds are poisonous to pets; check yours"
    }
}
