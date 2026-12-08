package systems.victis.plantcare

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.json.JSONObject

/** Delete protection: kept plants come back by id, photos with them, and nothing is doubled. */
class DeletesTest {
    private val fern = Plant("p1", "Fern", "Kitchen", photo = "p1-1.jpg", every = mapOf(Care.values().last() to 30))
    private val cactus = Plant("p2", "Cactus", "Hall")

    /** Keeps through the real save format, the way Recently deleted holds it. */
    private fun kept(l: List<Plant>) = Codec.decode(Codec.encode(l))

    @Test fun aDeletedPlantComesBackWithItsPhotoName() {
        val back = Deletes.mergeBack(listOf(cactus), kept(listOf(fern)), false)
        assertEquals(listOf("p2", "p1"), back.map { it.id })
        assertEquals(fern, back[1])
    }

    @Test fun bringingBackTwiceDoesNothingMore() {
        assertEquals(listOf(cactus, fern), Deletes.mergeBack(listOf(cactus, fern), kept(listOf(fern)), false))
    }

    @Test fun everythingBeforeARestoreComesBackWholeOnAnEmptyPhone() {
        assertEquals(listOf(fern, cactus), Deletes.mergeBack(emptyList(), kept(listOf(fern, cactus)), true))
    }

    @Test fun theSamePlantFromABackupGetsItsPhotoBack() {
        // A restore from a backup file brings the same plants without photos.
        val restored = listOf(fern.copy(photo = null, note = "from the backup"), Plant("p9", "Palm", ""))
        val back = Deletes.mergeBack(restored, kept(listOf(fern, cactus)), true)
        assertEquals(listOf("p1", "p9", "p2"), back.map { it.id })
        assertEquals("p1-1.jpg", back[0].photo)
        assertEquals("from the backup", back[0].note)
        assertNull(back[1].photo)
    }

    @Test fun aPhotoAndATripAreKeptAsPlainJson() {
        val o = JSONObject(Deletes.photoJson(fern, "p1-1.jpg"))
        assertEquals("p1", o.getString("plant")); assertEquals("p1-1.jpg", o.getString("photo"))
        val t = JSONObject(Deletes.tripJson(20000, null))
        assertEquals(20000L, t.getLong("from")); assertEquals(true, t.isNull("to"))
    }
}
