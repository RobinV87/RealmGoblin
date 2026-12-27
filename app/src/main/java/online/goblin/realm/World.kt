package online.goblin.realm

import kotlinx.serialization.Serializable
import kotlin.random.Random

@Serializable
enum class Tone { HIGH_FANTASY, DARK_FANTASY, LOW_MAGIC }
@Serializable
data class Genesis(val name:String,val seed:Long,val tone:Tone,val themes:List<String>)
@Serializable
data class Faction(val id:String,val name:String,val cityId:String,val rulerId:String,
    val wealth:Int,val food:Int,val stability:Int,val ambition:Int)
@Serializable
data class Settlement(val id:String,val name:String,val factionId:String,val population:Int,val fertility:Int,val region:String)
@Serializable
data class Person(val id:String,val name:String,val factionId:String,val born:Int,val lifespan:Int,
    val trait:String,val died:Int?=null)
@Serializable
enum class EventKind { FOUNDATION, HARVEST, FAMINE, RECOVERY, SUCCESSION, CONFLICT, TREATY, DISCOVERY }
@Serializable
data class Event(val id:String,val year:Int,val kind:EventKind,val title:String,val detail:String,val entities:List<String>)
@Serializable
data class World(val schema:Int=1,val genesis:Genesis,val year:Int,val factions:List<Faction>,
    val cities:List<Settlement>,val people:List<Person>,val tensions:Map<String,Int>,val events:List<Event>) {
    fun history(id:String?=null)=events.asReversed().filter { id==null || id in it.entities }
    fun person(id:String)=people.firstOrNull { it.id==id }
}

object WorldEngine {
    const val MAX_YEAR=1000
    val themes=listOf("Ancient mysteries","Magical education","Political intrigue","Hidden realms","Lost technology","Frontier exploration")
    private val roots=listOf("Ash","Thorn","Vel","Dusk","Raven","Iron","Morn","Eld","Fen","Briar")
    private val ends=listOf("mere","haven","fall","hold","reach","wick","vale","watch")
    private val firsts=listOf("Elira","Marek","Sera","Corin","Veyra","Tarin","Iona","Neris","Aldan","Rhea")
    private val traits=listOf("pragmatic","ambitious","scholarly","diplomatic","steadfast","curious")
    private val regions=listOf("Northern Highlands","Western Coast","Central Plains","Eastern Forest","Southern Marches")
    private fun Random.pick(a:List<String>)=a[nextInt(a.size)]
    fun pair(a:String,b:String)=listOf(a,b).sorted().joinToString(":")
    private fun score(n:Int)=n.coerceIn(0,100)
    private fun personName(r:Random)=r.pick(firsts)+" "+r.pick(roots)+r.pick(ends)

    fun generate(g:Genesis):World {
        require(g.name.isNotBlank() && g.name.length<=60 && g.themes.all { it in themes })
        val r=Random(g.seed)
        val factions=mutableListOf<Faction>()
        val cities=mutableListOf<Settlement>()
        val people=mutableListOf<Person>()
        val events=mutableListOf<Event>()
        val usedCities=mutableSetOf<String>()
        val usedNames=mutableSetOf<String>()
        repeat(5) { i ->
            val fid="f$i"; val cid="s$i"; val ruler="p$i-0"
            var city=r.pick(roots)+r.pick(ends)
            while(!usedCities.add(city)) city=r.pick(roots)+r.pick(ends)
            val group=listOf("Crown","League","Clans","Council","Order")[i]+" of "+city
            cities+=Settlement(cid,city,fid,r.nextInt(2200,8001),r.nextInt(35,81),regions[i])
            factions+=Faction(fid,group,cid,ruler,r.nextInt(40,81),r.nextInt(40,81),
                if(g.tone==Tone.DARK_FANTASY) r.nextInt(35,66) else r.nextInt(60,86),
                if("Political intrigue" in g.themes) r.nextInt(55,96) else r.nextInt(20,81))
            repeat(10) { j ->
                var name=personName(r)
                while(!usedNames.add(name)) name=personName(r)
                people+=Person("p$i-$j",name,fid,-r.nextInt(if(j==0) 32 else 18,56),r.nextInt(65,91),r.pick(traits))
            }
            events+=Event("0-$i",0,EventKind.FOUNDATION,group,
                city+" became the recorded seat of "+group+". Its ruler was "+people.first{it.id==ruler}.name+".",
                listOf(fid,cid,ruler))
        }
        val tensions=mutableMapOf<String,Int>()
        factions.forEachIndexed { i,a -> factions.drop(i+1).forEach { b -> tensions[pair(a.id,b.id)]=r.nextInt(15,46) } }
        return World(genesis=g,year=0,factions=factions,cities=cities,people=people,tensions=tensions,events=events)
    }

    fun advance(w:World,years:Int):World {
        require(years in 1..100 && w.year+years<=MAX_YEAR)
        var current=w
        repeat(years){current=tick(current)}
        return current
    }

    private fun tick(w:World):World {
        val year=w.year+1
        val r=Random(w.genesis.seed xor (year.toLong()*6364136223846793005L))
        val history=mutableListOf<Event>()
        fun record(kind:EventKind,title:String,detail:String,vararg ids:String) {
            history+=Event("$year-"+history.size,year,kind,title,detail,ids.distinct())
        }
        val people=w.people.map{p -> if(p.died==null && year-p.born>=p.lifespan) p.copy(died=year) else p}.toMutableList()
        val cities=w.cities.associateBy{it.id}.toMutableMap()
        val tensions=w.tensions.toMutableMap()
        val factions=w.factions.map{old ->
            var city=cities.getValue(old.cityId)
            val weather=r.nextInt(-19,20)-(if(w.genesis.tone==Tone.DARK_FANTASY) 3 else 0)
            val food=score(old.food+weather+(city.fertility-50)/5-(city.population-4000)/2000)
            val growth=when {food<20 -> -r.nextInt(2,7); food>65 -> r.nextInt(1,4); else -> r.nextInt(-1,2)}
            val pop=(city.population.toLong()+city.population.toLong()*growth/100).coerceIn(200L,200000L).toInt()
            city=city.copy(population=pop); cities[city.id]=city
            var f=old.copy(food=food,wealth=score(old.wealth+(food-50)/9+r.nextInt(-4,5)),
                stability=score(old.stability+(food-40)/8+r.nextInt(-5,5)))
            if(food<20 && old.food>=20) record(EventKind.FAMINE,"Empty granaries in "+city.name,
                "Failed harvests caused shortages and the population declined to $pop.",f.id,city.id)
            if(food>=40 && old.food<40) record(EventKind.RECOVERY,city.name+" recovers","Food supplies improved.",f.id,city.id)
            if(food>=80 && old.food<80) record(EventKind.HARVEST,"A season of abundance",city.name+" enjoyed an exceptional harvest.",f.id,city.id)
            val ruler=people.first{it.id==f.rulerId}
            if(ruler.died!=null) {
                val next=people.filter{it.factionId==f.id && it.died==null && year-it.born>=18}.maxByOrNull{it.born}
                    ?: Person("heir-"+f.id+"-$year",personName(r),f.id,year-r.nextInt(20,36),r.nextInt(65,91),r.pick(traits)).also{people+=it}
                f=f.copy(rulerId=next.id,stability=score(f.stability-8))
                record(EventKind.SUCCESSION,"A new ruler in "+city.name,ruler.name+" died; "+next.name+" assumed leadership.",
                    f.id,city.id,ruler.id,next.id)
            }
            if(year%12==0) people+=Person("new-"+f.id+"-$year",personName(r),f.id,year,r.nextInt(65,91),r.pick(traits))
            if(r.nextInt(100)<(3+if("Ancient mysteries" in w.genesis.themes) 3 else 0)) {
                val options=mutableListOf(if(w.genesis.tone==Tone.LOW_MAGIC) "an ancient inscription" else "a buried relic")
                if("Lost technology" in w.genesis.themes) options+="an abandoned mechanism"
                if("Hidden realms" in w.genesis.themes) options+="a passage into an uncharted cavern"
                if("Magical education" in w.genesis.themes) options+="a forgotten school of arcane study"
                if("Frontier exploration" in w.genesis.themes) options+="a route beyond the known frontier"
                record(EventKind.DISCOVERY,"Discovery near "+city.name,"Explorers uncovered "+r.pick(options)+". Its significance remains uncertain.",f.id,city.id)
            }
            f
        }.toMutableList()
        for(i in factions.indices) for(j in i+1 until factions.size) {
            val a=factions[i]; val b=factions[j]; val key=pair(a.id,b.id)
            val prev=tensions.getValue(key)
            val pressure=(a.ambition+b.ambition-100)/15+(if(a.food<25 || b.food<25) 5 else -2)
            val next=score(prev+pressure+r.nextInt(-9,10)); tensions[key]=next
            if(next>=80) {
                val winner=if(a.wealth+a.stability+r.nextInt(40)>=b.wealth+b.stability+r.nextInt(40)) a else b
                val loser=if(winner.id==a.id) b else a
                factions[i]=a.copy(wealth=score(a.wealth-(if(winner.id==a.id) 8 else 16)),stability=score(a.stability-7))
                factions[j]=b.copy(wealth=score(b.wealth-(if(winner.id==b.id) 8 else 16)),stability=score(b.stability-7))
                val city=cities.getValue(loser.cityId)
                cities[city.id]=city.copy(population=(city.population*96/100).coerceAtLeast(200))
                tensions[key]=35
                record(EventKind.CONFLICT,"Border clash",winner.name+" prevailed against "+loser.name+". Both lost wealth; "+city.name+" lost population.",
                    a.id,b.id,a.cityId,b.cityId,a.rulerId,b.rulerId)
            } else if(prev>25 && next<=25) {
                record(EventKind.TREATY,"A diplomatic thaw",a.name+" and "+b.name+" negotiated reduced tensions.",a.id,b.id)
            }
        }
        return w.copy(year=year,factions=factions,cities=w.cities.map{cities.getValue(it.id)},people=people,tensions=tensions,events=w.events+history)
    }
}
