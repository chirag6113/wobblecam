package com.wobblecam.app

import com.wobblecam.app.gl.Glb
import com.wobblecam.app.gl.GlbException
import com.wobblecam.app.gl.GlbPose
import com.wobblecam.app.record.Sounds
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class GlbTest {
    private val folder = File("src/main/assets/characters/mochi")
    private val bytes = File(folder, "model.glb").readBytes()
    private val glb = Glb.parse(bytes)
    private val pack = CharacterPackage.read(JSONObject(File(folder, "character.json").readText()), null) { File(folder, it).inputStream() }

    @Test fun packageNamesRealClips() {
        for (c in listOf(pack.idle, pack.walk, pack.run) + pack.moves.map { it.clip }) assertNotNull(c, pack.clip(glb, c))
        for (m in pack.moves) assertNull(m.label, pack.sound(m)) // sounds have their own buttons
    }

    @Test fun modelStandsAboutOneUnitTall() {
        val b = glb.bounds(GlbPose(glb).apply { update(pack.clip(glb, "Idle"), 0f) })
        assertEquals(0f, b[1], .03f); assertEquals(1f, b[4], .05f); assertEquals(0f, b[0] + b[3], .05f)
    }

    /** Every clip must keep the body together: no exploding vertices, and the ends must meet so loops don't jump. */
    @Test fun clipsStayInShapeAndLoop() {
        for (c in glb.clips) {
            val pose = GlbPose(glb)
            pose.update(c, 0f); val first = pose.world.copyOf()
            repeat(20) {
                pose.update(c, c.seconds / 21)
                val b = glb.bounds(pose)
                assertTrue("${c.name} ${b.toList()}", b.all { it.isFinite() } && b[1] > -.25f && b[4] < 1.9f && b[3] - b[0] < 1.4f)
            }
            val last = GlbPose(glb).apply { update(c, c.seconds * .9999f) }.world
            for (i in first.indices) assertEquals("${c.name} $i", first[i], last[i], .02f)
        }
    }

    @Test fun changingClipFadesInsteadOfJumping() {
        val pose = GlbPose(glb); pose.update(pack.clip(glb, "Idle"), 0f); val before = pose.world.copyOf()
        pose.update(pack.clip(glb, "Wave"), .01f)
        for (i in before.indices) assertEquals(before[i], pose.world[i], .15f)
    }

    /** The same checks for every character that ships with the app. */
    @Test fun everyShippedCharacterWorks() {
        val folders = File("src/main/assets/characters").listFiles()!!.filter { it.isDirectory }
        assertTrue("${folders.size}", folders.size >= 44)
        val shelves = HashSet<Category>()
        for (dir in folders) {
            val p = CharacterPackage.read(JSONObject(File(dir, "character.json").readText()), null) { File(dir, it).inputStream() }
            val g = Glb.parse(p.readModel())
            assertEquals(dir.name, p.id); shelves += p.categories; assertTrue(FILTERS.none { it.id == p.id })
            for (c in listOf(p.idle, p.walk, p.run) + p.moves.map { it.clip }) assertNotNull("${p.id} $c", p.clip(g, c))
            for (c in g.clips) {
                val pose = GlbPose(g); pose.update(c, 0f); val first = pose.world.copyOf()
                repeat(12) { pose.update(c, c.seconds / 13); val b = g.bounds(pose); assertTrue("${p.id} ${c.name} ${b.toList()}", b.all { it.isFinite() } && b[1] > -.3f && b[4] < 2.1f && b[3] - b[0] < 2f) }
                val last = GlbPose(g).apply { update(c, c.seconds * .9999f) }.world
                for (i in first.indices) assertEquals("${p.id} ${c.name} loops", first[i], last[i], .04f)
            }
        }
        assertEquals(Category.entries.toSet() - Category.ALL - Category.FACE - Category.MINE, shelves)
    }

    @Test fun badFilesGiveAReadableMessage() {
        for (bad in listOf(ByteArray(0), ByteArray(500), bytes.copyOf(200), bytes.copyOf(bytes.size / 2))) {
            val e = runCatching { Glb.parse(bad) }.exceptionOrNull()
            assertTrue("$e", e is GlbException && e.message!!.endsWith("."))
        }
    }

    @Test fun namesAreMatchedWhenThereIsNoDescription() {
        val j = CharacterPackage.describe("x", "X", "m.glb", listOf("Armature|Idle", "Armature|Walking", "Armature|Running", "Armature|Hip_Hop_Dance"))
        assertEquals("Armature|Idle", j.getString("idle")); assertEquals("Armature|Walking", j.getString("walk")); assertEquals("Armature|Running", j.getString("run"))
        val m = j.getJSONArray("moves"); assertEquals(1, m.length())
        assertEquals("Hip Hop Dance", m.getJSONObject(0).getString("label")); assertEquals("dance", m.getJSONObject(0).getString("sound"))
    }

    @Test fun zipCannotWriteOutsideItsFolder() {
        val zip = ByteArrayOutputStream().also { o -> ZipOutputStream(o).use { z -> for (n in listOf("../../evil.glb", "a/b/model.glb", "run.sh")) { z.putNextEntry(ZipEntry(n)); z.write(1); z.closeEntry() } } }
        val root = createTempDir(); val dir = File(root, "in/side").apply { mkdirs() }
        Catalog.unzip(zip.toByteArray().inputStream(), dir)
        assertEquals(setOf("evil.glb", "model.glb"), dir.list()!!.toSet())
        assertEquals(2, root.walk().count { it.isFile }); root.deleteRecursively()
    }

    @Test fun wavIsResampledToMono() {
        val frames = 2205; val b = ByteBuffer.allocate(44 + frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + frames * 4).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(2).putInt(22050).putInt(88200).putShort(4).putShort(16).put("data".toByteArray()).putInt(frames * 4)
        repeat(frames) { b.putShort(1000).putShort(3000) }
        val out = Sounds.wav(b.array())!!
        assertEquals(4410, out.size); assertEquals(2000, out[100].toInt()); assertNull(Sounds.wav(ByteArray(100)))
    }
}
