package online.goblin.realm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity:ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        val store=WorldStore(applicationContext)
        setContent { MaterialTheme(colorScheme=darkColorScheme(primary=Color(0xFFD8B57C),onPrimary=Color(0xFF322309),
            secondary=Color(0xFFA8CBBB),background=Color(0xFF101719),surface=Color(0xFF192326),
            surfaceVariant=Color(0xFF293638),onSurface=Color(0xFFE9E9DE))) { RealmApp(store) } }
    }
}
private enum class Page(val label:String){ REALM("Realm"), CODEX("Codex"), HISTORY("Chronicle") }
private enum class Kind(val label:String){ FACTIONS("Factions"), PLACES("Places"), PEOPLE("People") }
private fun Enum<*>.label()=name.lowercase().replace('_',' ').replaceFirstChar{it.uppercase()}

@Composable
private fun RealmApp(store:WorldStore) {
    var world by remember { mutableStateOf<World?>(null) }
    var ready by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var replace by rememberSaveable { mutableStateOf(false) }
    var forge by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf(Page.REALM) }
    var kind by rememberSaveable { mutableStateOf(Kind.FACTIONS) }
    var entity by rememberSaveable { mutableStateOf<String?>(null) }
    val scope=rememberCoroutineScope()
    LaunchedEffect(store) {
        try {world=withContext(Dispatchers.IO){store.load()}}
        catch(e:Exception){error="Could not open save. Forging a new realm replaces it."}
        finally {ready=true}
    }
    fun commit(build:()->World,after:()->Unit={}) {
        if(busy) return
        busy=true
        scope.launch {
            try {
                val next=withContext(Dispatchers.Default){build()}
                withContext(Dispatchers.IO){store.save(next)}
                world=next;error=null;after()
            } catch(e:Exception){error="Save failed: "+(e.message ?: "unknown error")}
            finally {busy=false}
        }
    }
    val w=world
    Scaffold(bottomBar={
        if(w!=null && !forge && ready) NavigationBar {
            Page.entries.forEach{p->NavigationBarItem(selected=page==p,onClick={page=p;entity=null},
                icon={Text(when(p){Page.REALM->"◆";Page.CODEX->"▤";Page.HISTORY->"◷"})},label={Text(p.label)})}
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                Text("REALMGOBLIN",style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
                Text(if(w==null || forge) "World Forge" else w.genesis.name,style=MaterialTheme.typography.headlineMedium)
                Text(if(w==null || forge) "Every realm begins with a seed." else "Year "+w.year+" • "+w.genesis.tone.label(),
                    color=MaterialTheme.colorScheme.secondary)
                if(busy || !ready) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top=8.dp))
                error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
            }
            if(ready) {
                if(w==null || forge) Forge(busy,w!=null,{forge=false}){g->
                    commit({WorldEngine.generate(g)}){forge=false;page=Page.REALM;entity=null}
                } else when(page) {
                    Page.REALM->Overview(w,busy,{n->commit({WorldEngine.advance(w,n)})},{replace=true},{id->entity=id;page=Page.CODEX})
                    Page.CODEX->Codex(w,kind,{kind=it;entity=null},entity,{entity=it})
                    Page.HISTORY->Chronicle(w){id->entity=id;page=Page.CODEX}
                }
            }
        }
    }
    if(replace) AlertDialog(onDismissRequest={replace=false},title={Text("Forge another realm?")},
        text={Text("This prototype has one save slot. A successful new generation replaces your current realm.")},
        confirmButton={TextButton(onClick={replace=false;forge=true}){Text("Continue")}},
        dismissButton={TextButton(onClick={replace=false}){Text("Cancel")}})
}

@Composable
private fun Forge(busy:Boolean,canCancel:Boolean,cancel:()->Unit,generate:(Genesis)->Unit) {
    var name by rememberSaveable{mutableStateOf("The Shattered Marches")}
    var seed by rememberSaveable{mutableStateOf("")}
    var tone by rememberSaveable{mutableStateOf(Tone.DARK_FANTASY)}
    var themes by rememberSaveable{mutableStateOf(arrayListOf("Ancient mysteries","Political intrigue"))}
    val valid=seed.isBlank() || seed.toLongOrNull()!=null
    LazyColumn(contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item { OutlinedTextField(name,{name=it.take(60)},label={Text("Realm name")},singleLine=true,modifier=Modifier.fillMaxWidth(),enabled=!busy) }
        item { OutlinedTextField(seed,{seed=it.take(20)},label={Text("Seed (optional integer)")},singleLine=true,isError=!valid,modifier=Modifier.fillMaxWidth(),enabled=!busy) }
        item { Section("World tone") }
        items(Tone.entries.toList()){t->Row {RadioButton(t==tone,{tone=t},enabled=!busy);Text(t.label(),Modifier.padding(top=13.dp))}}
        item {Section("Creative DNA");Text("Select broad themes. BookGoblin import is planned.")}
        items(WorldEngine.themes.chunked(2)){group->
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){group.forEach{t->
                FilterChip(t in themes,{themes=ArrayList(if(t in themes) themes-t else themes+t)},label={Text(t)},enabled=!busy,modifier=Modifier.weight(1f))
            }}
        }
        item {
            Button(onClick={generate(Genesis(name.trim(),seed.toLongOrNull() ?: kotlin.random.Random.nextLong(),tone,themes.sorted()))},
                enabled=!busy && name.isNotBlank() && valid,modifier=Modifier.fillMaxWidth()){Text("Forge realm")}
            if(canCancel) OutlinedButton(cancel,enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Return to current realm")}
        }
        item {Text("Offline prototype • No AI account required • One active save",style=MaterialTheme.typography.labelMedium)}
    }
}

@Composable
private fun Section(s:String){Text(s,style=MaterialTheme.typography.titleLarge,color=MaterialTheme.colorScheme.primary)}
@Composable
private fun Panel(title:String,detail:String,open:(()->Unit)?=null) {
    Card(Modifier.fillMaxWidth()){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text(title,style=MaterialTheme.typography.titleMedium)
            Text(detail,style=MaterialTheme.typography.bodyMedium)
            if(open!=null) TextButton(open){Text("Open codex")}
        }
    }
}
@Composable
private fun Overview(w:World,busy:Boolean,advance:(Int)->Unit,newRealm:()->Unit,open:(String)->Unit) {
    LazyColumn(contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item {Section("The world at a glance")}
        item {Panel("Year "+w.year,w.factions.size.toString()+" factions • "+w.cities.size+" settlements\n"+
            w.cities.sumOf{it.population}+" inhabitants • "+w.people.count{it.died==null}+" living recorded characters\n"+
            w.events.size+" historical events\nSeed: "+w.genesis.seed)}
        item {Section("Advance history")
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                listOf(1,10,100).forEach{n->OutlinedButton({advance(n)},enabled=!busy && w.year+n<=WorldEngine.MAX_YEAR,
                    modifier=Modifier.weight(1f),contentPadding=PaddingValues(4.dp)){Text("+$n yr")}}
            }
            if(w.year==WorldEngine.MAX_YEAR) Text("Prototype limit: 1,000 years.")
        }
        item {Section("Powers of the realm")}
        items(w.factions,key={it.id}){f->Panel(f.name,"Ruler: "+w.person(f.rulerId)?.name.orEmpty()+
            "\nWealth "+f.wealth+" • Food "+f.food+" • Stability "+f.stability,{open(f.id)})}
        item {Section("Latest developments")}
        items(w.history().take(4),key={it.id}){EventPanel(it)}
        item {OutlinedButton(newRealm,enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Forge another realm")}}
    }
}
@Composable
private fun Codex(w:World,kind:Kind,setKind:(Kind)->Unit,id:String?,select:(String?)->Unit) {
    var search by rememberSaveable{mutableStateOf("")}
    val f=w.factions.firstOrNull{it.id==id}
    val c=w.cities.firstOrNull{it.id==id}
    val p=w.people.firstOrNull{it.id==id}
    if(id!=null && (f!=null || c!=null || p!=null)) {
        LazyColumn(contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            item {TextButton({select(null)}){Text("← All entries")}}
            if(f!=null) {
                item {Section(f.name);Panel("Current state","Wealth "+f.wealth+" • Food "+f.food+" • Stability "+f.stability)}
                item {Panel("Ruler",w.person(f.rulerId)?.name.orEmpty(),{select(f.rulerId)})}
                item {Panel("Seat",w.cities.first{it.id==f.cityId}.name,{select(f.cityId)})}
                item {Section("Diplomatic tensions")}
                items(w.factions.filter{it.id!=f.id},key={it.id}){other->Panel(other.name,
                    "Tension "+w.tensions[WorldEngine.pair(f.id,other.id)]+"/100",{select(other.id)})}
            }
            if(c!=null) {
                item {Section(c.name);Panel(c.region,"Population "+c.population+" • Fertility "+c.fertility+"/100")}
                item {Panel("Faction",w.factions.first{it.id==c.factionId}.name,{select(c.factionId)})}
            }
            if(p!=null) {
                item {Section(p.name);Panel(p.trait,"Born: year "+p.born+"\nAge: "+((p.died ?: w.year)-p.born)+
                    "\n"+(p.died?.let{"Died in year $it"} ?: "Alive"))}
                item {Panel("Faction",w.factions.first{it.id==p.factionId}.name,{select(p.factionId)})}
            }
            item {Section("Recorded history")}
            val events=w.history(id)
            if(events.isEmpty()) item{Text("No major events recorded yet.")}
            items(events,key={it.id}){EventPanel(it)}
        }
        return
    }
    LazyColumn(contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        item {Section("Living Codex");Text("Automatically generated from the world and its history.")}
        item {Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){Kind.entries.forEach{k->FilterChip(k==kind,{setKind(k)},label={Text(k.label)})}}}
        item {OutlinedTextField(search,{search=it},label={Text("Search "+kind.label.lowercase())},singleLine=true,modifier=Modifier.fillMaxWidth())}
        when(kind) {
            Kind.FACTIONS->items(w.factions.filter{it.name.contains(search,true)},key={it.id}){a->Panel(a.name,"Stability "+a.stability+"/100",{select(a.id)})}
            Kind.PLACES->items(w.cities.filter{it.name.contains(search,true)},key={it.id}){a->Panel(a.name,a.region+" • Population "+a.population,{select(a.id)})}
            Kind.PEOPLE->items(w.people.filter{it.name.contains(search,true)}.sortedWith(compareBy<Person>{it.died!=null}.thenBy{it.name}),key={it.id}){a->
                Panel(a.name,a.trait+" • "+(if(a.died==null) "Alive" else "Deceased"),{select(a.id)})}
        }
    }
}
@Composable
private fun Chronicle(w:World,open:(String)->Unit) {
    var filter by rememberSaveable{mutableStateOf<EventKind?>(null)}
    var expanded by remember{mutableStateOf(false)}
    val history=w.history().filter{filter==null || it.kind==filter}
    LazyColumn(contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        item {Section("World Chronicle");Text(history.size.toString()+" events • newest first")
            Box {OutlinedButton({expanded=true}){Text(filter?.label() ?: "All events")}
                DropdownMenu(expanded,{expanded=false}){
                    DropdownMenuItem(text={Text("All events")},onClick={filter=null;expanded=false})
                    EventKind.entries.forEach{k->DropdownMenuItem(text={Text(k.label())},onClick={filter=k;expanded=false})}
                }
            }
        }
        if(history.isEmpty()) item{Text("No events of this type recorded yet.")}
        items(history,key={it.id}){e->EventPanel(e,{open(e.entities.first())})}
    }
}
@Composable
private fun EventPanel(e:Event,open:(()->Unit)?=null) {
    Card(Modifier.fillMaxWidth()){
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
            Text("YEAR "+e.year+" • "+e.kind.label().uppercase(),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
            Text(e.title,style=MaterialTheme.typography.titleMedium)
            Text(e.detail)
            if(open!=null) TextButton(open){Text("Explore related lore")}
        }
    }
}
