package online.goblin.realm

import org.junit.Assert.*
import org.junit.Test

class WorldEngineTest {
    private val g=Genesis("Test Realm",42,Tone.DARK_FANTASY,listOf("Ancient mysteries","Political intrigue"))
    @Test fun generationIsDeterministic() {
        val a=WorldEngine.generate(g)
        assertEquals(a,WorldEngine.generate(g))
        assertNotEquals(a,WorldEngine.generate(g.copy(seed=43)))
        assertEquals(5,a.factions.size)
        assertEquals(5,a.cities.size)
        assertEquals(50,a.people.size)
        assertEquals(10,a.tensions.size)
    }
    @Test fun batchesEqualSingleYears() {
        val start=WorldEngine.generate(g)
        var stepped=start
        repeat(100){stepped=WorldEngine.advance(stepped,1)}
        assertEquals(stepped,WorldEngine.advance(start,100))
        assertEquals(0,start.year)
    }
    @Test fun longHistoryMaintainsReferencesAndRanges() {
        var w=WorldEngine.generate(g)
        repeat(10){w=WorldEngine.advance(w,100)}
        assertEquals(1000,w.year)
        val ids=(w.factions.map{it.id}+w.cities.map{it.id}+w.people.map{it.id}).toSet()
        assertEquals(w.factions.size+w.cities.size+w.people.size,ids.size)
        assertEquals(w.events.size,w.events.map{it.id}.toSet().size)
        assertTrue(w.events.zipWithNext().all{(a,b)->a.year<=b.year})
        assertTrue(w.events.all{it.entities.all{id->id in ids}})
        assertTrue(w.factions.all{f->w.person(f.rulerId)?.let{it.died==null && it.factionId==f.id}==true})
        assertTrue(w.factions.all{it.food in 0..100 && it.stability in 0..100 && it.wealth in 0..100})
        assertTrue(w.cities.all{it.population>=200})
        assertTrue(w.events.any{it.kind==EventKind.SUCCESSION})
        assertTrue(w.history("f0").all{"f0" in it.entities})
        assertEquals(w,WorldCodec.decode(WorldCodec.encode(w)))
    }
    @Test fun reloadContinuesExactly() {
        val a=WorldEngine.advance(WorldEngine.generate(g),50)
        assertEquals(WorldEngine.advance(a,50),WorldEngine.advance(WorldCodec.decode(WorldCodec.encode(a)),50))
    }
    @Test(expected=IllegalArgumentException::class) fun rejectsInvalidAdvance(){WorldEngine.advance(WorldEngine.generate(g),0)}
    @Test(expected=IllegalArgumentException::class) fun rejectsUnknownSchema(){WorldCodec.decode(WorldCodec.encode(WorldEngine.generate(g).copy(schema=2)))}
}
