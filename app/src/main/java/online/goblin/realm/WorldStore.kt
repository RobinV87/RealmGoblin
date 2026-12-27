package online.goblin.realm

import android.content.Context
import android.util.AtomicFile
import java.io.File
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

object WorldCodec {
    private val json=Json { encodeDefaults=true }
    fun encode(w:World)=json.encodeToString(w)
    fun decode(text:String):World=json.decodeFromString<World>(text).also { w ->
        require(w.schema==1 && w.year in 0..WorldEngine.MAX_YEAR)
        require(w.factions.size==5 && w.cities.size==5)
        val ids=(w.factions.map{it.id}+w.cities.map{it.id}+w.people.map{it.id})
        require(ids.size==ids.toSet().size)
        val idSet=ids.toSet()
        require(w.events.all{it.year in 0..w.year && it.entities.isNotEmpty() && it.entities.all{id->id in idSet}})
        require(w.factions.all{f->w.people.any{it.id==f.rulerId && it.died==null && it.factionId==f.id} &&
            w.cities.any{it.id==f.cityId && it.factionId==f.id}})
        require(w.factions.indices.all{i->(i+1 until w.factions.size).all{j->
            (w.tensions[WorldEngine.pair(w.factions[i].id,w.factions[j].id)] ?: -1) in 0..100}})
    }
}
class WorldStore(context:Context) {
    private val file=AtomicFile(File(context.filesDir,"realm-v1.json"))
    fun load():World?=try { WorldCodec.decode(file.readFully().toString(Charsets.UTF_8)) }
        catch(e:java.io.FileNotFoundException){if(file.baseFile.exists()) throw e else null}
    fun save(w:World) {
        val bytes=WorldCodec.encode(w).toByteArray(Charsets.UTF_8)
        val stream=file.startWrite()
        try {stream.write(bytes);file.finishWrite(stream)}
        catch(e:Exception){file.failWrite(stream);throw e}
    }
}
