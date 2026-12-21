package com.savedex.app.sprites

/*
 * Facts only (file and folder names, palette indices): which picture a game used for a creature's box icon.
 * No image or colour data is stored here. Generated from the pinned pret/msikma trees, see BoxIcons.kt for the pins.
 */
internal object BoxIconTables {
    /** Gen 1 party icon category per national dex number 1..151 (letters: see BoxIcons.G1). */
    const val G1_CATEGORIES = "GGGMMMWWWUUUUUUDDDQQDDSSFFMMMMMMMMFFQQFFMMGGGUUUUMMMMMMMMQQMMMMMMMMMGGGWWMMMQQQMBBDDDWWMMBBMMMSMMWWBBGGMMMMMMMQMFGMWWWWBBMUMMMUQWSWMQQQQMBBBBDMDDDSSSMM"

    /** Gen 2 party icons, "icon file/species folder" per national dex number 1..251. */
    val CRYSTAL: List<String> = """
        bulbasaur/bulbasaur bulbasaur/ivysaur bulbasaur/venusaur charmander/charmander charmander/charmeleon
        bigmon/charizard squirtle/squirtle squirtle/wartortle squirtle/blastoise caterpillar/caterpie
        caterpillar/metapod moth/butterfree caterpillar/weedle caterpillar/kakuna bug/beedrill bird/pidgey
        bird/pidgeotto bird/pidgeot fox/rattata fox/raticate bird/spearow bird/fearow serpent/ekans serpent/arbok
        pikachu/pikachu pikachu/raichu monster/sandshrew monster/sandslash fox/nidoran_f fox/nidorina
        monster/nidoqueen fox/nidoran_m fox/nidorino monster/nidoking clefairy/clefairy clefairy/clefable fox/vulpix
        fox/ninetales jigglypuff/jigglypuff jigglypuff/wigglytuff bat/zubat bat/golbat oddish/oddish oddish/gloom
        oddish/vileplume bug/paras bug/parasect caterpillar/venonat moth/venomoth diglett/diglett diglett/dugtrio
        fox/meowth fox/persian monster/psyduck monster/golduck fighter/mankey fighter/primeape fox/growlithe
        fox/arcanine poliwag/poliwag poliwag/poliwhirl poliwag/poliwrath humanshape/abra humanshape/kadabra
        humanshape/alakazam fighter/machop fighter/machoke fighter/machamp oddish/bellsprout oddish/weepinbell
        oddish/victreebel jellyfish/tentacool jellyfish/tentacruel geodude/geodude geodude/graveler geodude/golem
        equine/ponyta equine/rapidash slowpoke/slowpoke slowpoke/slowbro voltorb/magnemite voltorb/magneton
        bird/farfetch_d bird/doduo bird/dodrio lapras/seel lapras/dewgong blob/grimer blob/muk shell/shellder
        shell/cloyster ghost/gastly ghost/haunter ghost/gengar serpent/onix humanshape/drowzee humanshape/hypno
        shell/krabby shell/kingler voltorb/voltorb voltorb/electrode oddish/exeggcute oddish/exeggutor monster/cubone
        monster/marowak fighter/hitmonlee fighter/hitmonchan monster/lickitung blob/koffing blob/weezing
        equine/rhyhorn monster/rhydon clefairy/chansey oddish/tangela monster/kangaskhan fish/horsea fish/seadra
        fish/goldeen fish/seaking staryu/staryu staryu/starmie humanshape/mr__mime bug/scyther humanshape/jynx
        humanshape/electabuzz humanshape/magmar bug/pinsir equine/tauros fish/magikarp gyarados/gyarados lapras/lapras
        blob/ditto fox/eevee fox/vaporeon fox/jolteon fox/flareon voltorb/porygon shell/omanyte shell/omastar
        shell/kabuto shell/kabutops bird/aerodactyl snorlax/snorlax bird/articuno bird/zapdos bird/moltres
        serpent/dratini serpent/dragonair bigmon/dragonite humanshape/mewtwo humanshape/mew oddish/chikorita
        oddish/bayleef oddish/meganium fox/cyndaquil fox/quilava fox/typhlosion monster/totodile monster/croconaw
        monster/feraligatr fox/sentret fox/furret bird/hoothoot bird/noctowl bug/ledyba bug/ledian bug/spinarak
        bug/ariados bat/crobat fish/chinchou fish/lanturn pikachu/pichu clefairy/cleffa jigglypuff/igglybuff
        clefairy/togepi bird/togetic bird/natu bird/xatu fox/mareep monster/flaaffy monster/ampharos oddish/bellossom
        jigglypuff/marill jigglypuff/azumarill sudowoodo/sudowoodo poliwag/politoed oddish/hoppip oddish/skiploom
        oddish/jumpluff monster/aipom oddish/sunkern oddish/sunflora bug/yanma monster/wooper monster/quagsire
        fox/espeon fox/umbreon bird/murkrow slowpoke/slowking ghost/misdreavus unown/unown ghost/wobbuffet
        equine/girafarig bug/pineco bug/forretress serpent/dunsparce bug/gligar serpent/steelix monster/snubbull
        monster/granbull fish/qwilfish bug/scizor bug/shuckle bug/heracross fox/sneasel monster/teddiursa
        monster/ursaring blob/slugma blob/magcargo equine/swinub equine/piloswine shell/corsola fish/remoraid
        fish/octillery monster/delibird fish/mantine bird/skarmory fox/houndour fox/houndoom bigmon/kingdra
        equine/phanpy equine/donphan voltorb/porygon2 equine/stantler monster/smeargle fighter/tyrogue
        fighter/hitmontop humanshape/smoochum humanshape/elekid humanshape/magby equine/miltank clefairy/blissey
        fox/raikou fox/entei fox/suicune monster/larvitar monster/pupitar monster/tyranitar lugia/lugia ho_oh/ho_oh
        humanshape/celebi
    """.trim().split(Regex("\\s+"))

    /** Gen 3 icon folder per national dex number 1..386 (identical in Ruby/Sapphire, Emerald and FireRed/LeafGreen). */
    val GEN3_FOLDERS: List<String> = """
        bulbasaur ivysaur venusaur charmander charmeleon charizard squirtle wartortle blastoise caterpie metapod
        butterfree weedle kakuna beedrill pidgey pidgeotto pidgeot rattata raticate spearow fearow ekans arbok pikachu
        raichu sandshrew sandslash nidoran_f nidorina nidoqueen nidoran_m nidorino nidoking clefairy clefable vulpix
        ninetales jigglypuff wigglytuff zubat golbat oddish gloom vileplume paras parasect venonat venomoth diglett
        dugtrio meowth persian psyduck golduck mankey primeape growlithe arcanine poliwag poliwhirl poliwrath abra
        kadabra alakazam machop machoke machamp bellsprout weepinbell victreebel tentacool tentacruel geodude graveler
        golem ponyta rapidash slowpoke slowbro magnemite magneton farfetchd doduo dodrio seel dewgong grimer muk
        shellder cloyster gastly haunter gengar onix drowzee hypno krabby kingler voltorb electrode exeggcute
        exeggutor cubone marowak hitmonlee hitmonchan lickitung koffing weezing rhyhorn rhydon chansey tangela
        kangaskhan horsea seadra goldeen seaking staryu starmie mr_mime scyther jynx electabuzz magmar pinsir tauros
        magikarp gyarados lapras ditto eevee vaporeon jolteon flareon porygon omanyte omastar kabuto kabutops
        aerodactyl snorlax articuno zapdos moltres dratini dragonair dragonite mewtwo mew chikorita bayleef meganium
        cyndaquil quilava typhlosion totodile croconaw feraligatr sentret furret hoothoot noctowl ledyba ledian
        spinarak ariados crobat chinchou lanturn pichu cleffa igglybuff togepi togetic natu xatu mareep flaaffy
        ampharos bellossom marill azumarill sudowoodo politoed hoppip skiploom jumpluff aipom sunkern sunflora yanma
        wooper quagsire espeon umbreon murkrow slowking misdreavus unown wobbuffet girafarig pineco forretress
        dunsparce gligar steelix snubbull granbull qwilfish scizor shuckle heracross sneasel teddiursa ursaring slugma
        magcargo swinub piloswine corsola remoraid octillery delibird mantine skarmory houndour houndoom kingdra
        phanpy donphan porygon2 stantler smeargle tyrogue hitmontop smoochum elekid magby miltank blissey raikou entei
        suicune larvitar pupitar tyranitar lugia ho_oh celebi treecko grovyle sceptile torchic combusken blaziken
        mudkip marshtomp swampert poochyena mightyena zigzagoon linoone wurmple silcoon beautifly cascoon dustox lotad
        lombre ludicolo seedot nuzleaf shiftry taillow swellow wingull pelipper ralts kirlia gardevoir surskit
        masquerain shroomish breloom slakoth vigoroth slaking nincada ninjask shedinja whismur loudred exploud
        makuhita hariyama azurill nosepass skitty delcatty sableye mawile aron lairon aggron meditite medicham
        electrike manectric plusle minun volbeat illumise roselia gulpin swalot carvanha sharpedo wailmer wailord
        numel camerupt torkoal spoink grumpig spinda trapinch vibrava flygon cacnea cacturne swablu altaria zangoose
        seviper lunatone solrock barboach whiscash corphish crawdaunt baltoy claydol lileep cradily anorith armaldo
        feebas milotic castform kecleon shuppet banette duskull dusclops tropius chimecho absol wynaut snorunt glalie
        spheal sealeo walrein clamperl huntail gorebyss relicanth luvdisc bagon shelgon salamence beldum metang
        metagross regirock regice registeel latias latios kyogre groudon rayquaza jirachi deoxys
    """.trim().split(Regex("\\s+"))

    /** Gen 3 icon palette index (0..2) per national dex number 1..386, one digit each. */
    const val GEN3_PALETTES = "11100002211012200021002220222222220021002210000022211121200000222020111221110000001222222222222212200011122122110010000220121022002220000002201000002201111112222222001022000122002001221111221110022200001022200200120020022000020000000212211111020101011101000000222202021111110220011120112211110222120022222200100002012002010102111111000210000010200020010000100020220000102200002220220100"

    /** Platinum icon folder per national dex number 1..493 (res/pokemon/<folder>/icon.png). */
    val PLATINUM_FOLDERS: List<String> = """
        bulbasaur ivysaur venusaur charmander charmeleon charizard squirtle wartortle blastoise caterpie metapod
        butterfree weedle kakuna beedrill pidgey pidgeotto pidgeot rattata raticate spearow fearow ekans arbok pikachu
        raichu sandshrew sandslash nidoran_f nidorina nidoqueen nidoran_m nidorino nidoking clefairy clefable vulpix
        ninetales jigglypuff wigglytuff zubat golbat oddish gloom vileplume paras parasect venonat venomoth diglett
        dugtrio meowth persian psyduck golduck mankey primeape growlithe arcanine poliwag poliwhirl poliwrath abra
        kadabra alakazam machop machoke machamp bellsprout weepinbell victreebel tentacool tentacruel geodude graveler
        golem ponyta rapidash slowpoke slowbro magnemite magneton farfetchd doduo dodrio seel dewgong grimer muk
        shellder cloyster gastly haunter gengar onix drowzee hypno krabby kingler voltorb electrode exeggcute
        exeggutor cubone marowak hitmonlee hitmonchan lickitung koffing weezing rhyhorn rhydon chansey tangela
        kangaskhan horsea seadra goldeen seaking staryu starmie mr_mime scyther jynx electabuzz magmar pinsir tauros
        magikarp gyarados lapras ditto eevee vaporeon jolteon flareon porygon omanyte omastar kabuto kabutops
        aerodactyl snorlax articuno zapdos moltres dratini dragonair dragonite mewtwo mew chikorita bayleef meganium
        cyndaquil quilava typhlosion totodile croconaw feraligatr sentret furret hoothoot noctowl ledyba ledian
        spinarak ariados crobat chinchou lanturn pichu cleffa igglybuff togepi togetic natu xatu mareep flaaffy
        ampharos bellossom marill azumarill sudowoodo politoed hoppip skiploom jumpluff aipom sunkern sunflora yanma
        wooper quagsire espeon umbreon murkrow slowking misdreavus unown wobbuffet girafarig pineco forretress
        dunsparce gligar steelix snubbull granbull qwilfish scizor shuckle heracross sneasel teddiursa ursaring slugma
        magcargo swinub piloswine corsola remoraid octillery delibird mantine skarmory houndour houndoom kingdra
        phanpy donphan porygon2 stantler smeargle tyrogue hitmontop smoochum elekid magby miltank blissey raikou entei
        suicune larvitar pupitar tyranitar lugia ho_oh celebi treecko grovyle sceptile torchic combusken blaziken
        mudkip marshtomp swampert poochyena mightyena zigzagoon linoone wurmple silcoon beautifly cascoon dustox lotad
        lombre ludicolo seedot nuzleaf shiftry taillow swellow wingull pelipper ralts kirlia gardevoir surskit
        masquerain shroomish breloom slakoth vigoroth slaking nincada ninjask shedinja whismur loudred exploud
        makuhita hariyama azurill nosepass skitty delcatty sableye mawile aron lairon aggron meditite medicham
        electrike manectric plusle minun volbeat illumise roselia gulpin swalot carvanha sharpedo wailmer wailord
        numel camerupt torkoal spoink grumpig spinda trapinch vibrava flygon cacnea cacturne swablu altaria zangoose
        seviper lunatone solrock barboach whiscash corphish crawdaunt baltoy claydol lileep cradily anorith armaldo
        feebas milotic castform kecleon shuppet banette duskull dusclops tropius chimecho absol wynaut snorunt glalie
        spheal sealeo walrein clamperl huntail gorebyss relicanth luvdisc bagon shelgon salamence beldum metang
        metagross regirock regice registeel latias latios kyogre groudon rayquaza jirachi deoxys turtwig grotle
        torterra chimchar monferno infernape piplup prinplup empoleon starly staravia staraptor bidoof bibarel
        kricketot kricketune shinx luxio luxray budew roserade cranidos rampardos shieldon bastiodon burmy wormadam
        mothim combee vespiquen pachirisu buizel floatzel cherubi cherrim shellos gastrodon ambipom drifloon drifblim
        buneary lopunny mismagius honchkrow glameow purugly chingling stunky skuntank bronzor bronzong bonsly mime_jr
        happiny chatot spiritomb gible gabite garchomp munchlax riolu lucario hippopotas hippowdon skorupi drapion
        croagunk toxicroak carnivine finneon lumineon mantyke snover abomasnow weavile magnezone lickilicky rhyperior
        tangrowth electivire magmortar togekiss yanmega leafeon glaceon gliscor mamoswine porygon_z gallade probopass
        dusknoir froslass rotom uxie mesprit azelf dialga palkia heatran regigigas giratina cresselia phione manaphy
        darkrai shaymin arceus
    """.trim().split(Regex("\\s+"))

    /** Platinum icon palette (row of pl_poke_icon.pal, hex digit) per national dex number 1..493. */
    const val PLATINUM_PALETTES = "1110000221101220002100222022222222002100221000002221112120000022202011122111000000122222222222221220001112212211001000022012102200222000000220100000220111111222222200102200012200200122111122111002220000102220020012002002200002000000021221111102010101110100000022220202111111022001112011221111022212002222220010000201200201010211111100021000001020002001000010002022000010220000220022010011110022000022000001000111100000010002222201020220010000000222110200100011001021021102201022000022000000010"

    /** pokesprite English slug per national dex number 1..898. */
    val SWSH_SLUGS: List<String> = """
        bulbasaur ivysaur venusaur charmander charmeleon charizard squirtle wartortle blastoise caterpie metapod
        butterfree weedle kakuna beedrill pidgey pidgeotto pidgeot rattata raticate spearow fearow ekans arbok pikachu
        raichu sandshrew sandslash nidoran-f nidorina nidoqueen nidoran-m nidorino nidoking clefairy clefable vulpix
        ninetales jigglypuff wigglytuff zubat golbat oddish gloom vileplume paras parasect venonat venomoth diglett
        dugtrio meowth persian psyduck golduck mankey primeape growlithe arcanine poliwag poliwhirl poliwrath abra
        kadabra alakazam machop machoke machamp bellsprout weepinbell victreebel tentacool tentacruel geodude graveler
        golem ponyta rapidash slowpoke slowbro magnemite magneton farfetchd doduo dodrio seel dewgong grimer muk
        shellder cloyster gastly haunter gengar onix drowzee hypno krabby kingler voltorb electrode exeggcute
        exeggutor cubone marowak hitmonlee hitmonchan lickitung koffing weezing rhyhorn rhydon chansey tangela
        kangaskhan horsea seadra goldeen seaking staryu starmie mr-mime scyther jynx electabuzz magmar pinsir tauros
        magikarp gyarados lapras ditto eevee vaporeon jolteon flareon porygon omanyte omastar kabuto kabutops
        aerodactyl snorlax articuno zapdos moltres dratini dragonair dragonite mewtwo mew chikorita bayleef meganium
        cyndaquil quilava typhlosion totodile croconaw feraligatr sentret furret hoothoot noctowl ledyba ledian
        spinarak ariados crobat chinchou lanturn pichu cleffa igglybuff togepi togetic natu xatu mareep flaaffy
        ampharos bellossom marill azumarill sudowoodo politoed hoppip skiploom jumpluff aipom sunkern sunflora yanma
        wooper quagsire espeon umbreon murkrow slowking misdreavus unown wobbuffet girafarig pineco forretress
        dunsparce gligar steelix snubbull granbull qwilfish scizor shuckle heracross sneasel teddiursa ursaring slugma
        magcargo swinub piloswine corsola remoraid octillery delibird mantine skarmory houndour houndoom kingdra
        phanpy donphan porygon2 stantler smeargle tyrogue hitmontop smoochum elekid magby miltank blissey raikou entei
        suicune larvitar pupitar tyranitar lugia ho-oh celebi treecko grovyle sceptile torchic combusken blaziken
        mudkip marshtomp swampert poochyena mightyena zigzagoon linoone wurmple silcoon beautifly cascoon dustox lotad
        lombre ludicolo seedot nuzleaf shiftry taillow swellow wingull pelipper ralts kirlia gardevoir surskit
        masquerain shroomish breloom slakoth vigoroth slaking nincada ninjask shedinja whismur loudred exploud
        makuhita hariyama azurill nosepass skitty delcatty sableye mawile aron lairon aggron meditite medicham
        electrike manectric plusle minun volbeat illumise roselia gulpin swalot carvanha sharpedo wailmer wailord
        numel camerupt torkoal spoink grumpig spinda trapinch vibrava flygon cacnea cacturne swablu altaria zangoose
        seviper lunatone solrock barboach whiscash corphish crawdaunt baltoy claydol lileep cradily anorith armaldo
        feebas milotic castform kecleon shuppet banette duskull dusclops tropius chimecho absol wynaut snorunt glalie
        spheal sealeo walrein clamperl huntail gorebyss relicanth luvdisc bagon shelgon salamence beldum metang
        metagross regirock regice registeel latias latios kyogre groudon rayquaza jirachi deoxys turtwig grotle
        torterra chimchar monferno infernape piplup prinplup empoleon starly staravia staraptor bidoof bibarel
        kricketot kricketune shinx luxio luxray budew roserade cranidos rampardos shieldon bastiodon burmy wormadam
        mothim combee vespiquen pachirisu buizel floatzel cherubi cherrim shellos gastrodon ambipom drifloon drifblim
        buneary lopunny mismagius honchkrow glameow purugly chingling stunky skuntank bronzor bronzong bonsly mime-jr
        happiny chatot spiritomb gible gabite garchomp munchlax riolu lucario hippopotas hippowdon skorupi drapion
        croagunk toxicroak carnivine finneon lumineon mantyke snover abomasnow weavile magnezone lickilicky rhyperior
        tangrowth electivire magmortar togekiss yanmega leafeon glaceon gliscor mamoswine porygon-z gallade probopass
        dusknoir froslass rotom uxie mesprit azelf dialga palkia heatran regigigas giratina cresselia phione manaphy
        darkrai shaymin arceus victini snivy servine serperior tepig pignite emboar oshawott dewott samurott patrat
        watchog lillipup herdier stoutland purrloin liepard pansage simisage pansear simisear panpour simipour munna
        musharna pidove tranquill unfezant blitzle zebstrika roggenrola boldore gigalith woobat swoobat drilbur
        excadrill audino timburr gurdurr conkeldurr tympole palpitoad seismitoad throh sawk sewaddle swadloon leavanny
        venipede whirlipede scolipede cottonee whimsicott petilil lilligant basculin sandile krokorok krookodile
        darumaka darmanitan maractus dwebble crustle scraggy scrafty sigilyph yamask cofagrigus tirtouga carracosta
        archen archeops trubbish garbodor zorua zoroark minccino cinccino gothita gothorita gothitelle solosis duosion
        reuniclus ducklett swanna vanillite vanillish vanilluxe deerling sawsbuck emolga karrablast escavalier foongus
        amoonguss frillish jellicent alomomola joltik galvantula ferroseed ferrothorn klink klang klinklang tynamo
        eelektrik eelektross elgyem beheeyem litwick lampent chandelure axew fraxure haxorus cubchoo beartic cryogonal
        shelmet accelgor stunfisk mienfoo mienshao druddigon golett golurk pawniard bisharp bouffalant rufflet
        braviary vullaby mandibuzz heatmor durant deino zweilous hydreigon larvesta volcarona cobalion terrakion
        virizion tornadus thundurus reshiram zekrom landorus kyurem keldeo meloetta genesect chespin quilladin
        chesnaught fennekin braixen delphox froakie frogadier greninja bunnelby diggersby fletchling fletchinder
        talonflame scatterbug spewpa vivillon litleo pyroar flabebe floette florges skiddo gogoat pancham pangoro
        furfrou espurr meowstic honedge doublade aegislash spritzee aromatisse swirlix slurpuff inkay malamar binacle
        barbaracle skrelp dragalge clauncher clawitzer helioptile heliolisk tyrunt tyrantrum amaura aurorus sylveon
        hawlucha dedenne carbink goomy sliggoo goodra klefki phantump trevenant pumpkaboo gourgeist bergmite avalugg
        noibat noivern xerneas yveltal zygarde diancie hoopa volcanion rowlet dartrix decidueye litten torracat
        incineroar popplio brionne primarina pikipek trumbeak toucannon yungoos gumshoos grubbin charjabug vikavolt
        crabrawler crabominable oricorio cutiefly ribombee rockruff lycanroc wishiwashi mareanie toxapex mudbray
        mudsdale dewpider araquanid fomantis lurantis morelull shiinotic salandit salazzle stufful bewear bounsweet
        steenee tsareena comfey oranguru passimian wimpod golisopod sandygast palossand pyukumuku type-null silvally
        minior komala turtonator togedemaru mimikyu bruxish drampa dhelmise jangmo-o hakamo-o kommo-o tapu-koko
        tapu-lele tapu-bulu tapu-fini cosmog cosmoem solgaleo lunala nihilego buzzwole pheromosa xurkitree celesteela
        kartana guzzlord necrozma magearna marshadow poipole naganadel stakataka blacephalon zeraora meltan melmetal
        grookey thwackey rillaboom scorbunny raboot cinderace sobble drizzile inteleon skwovet greedent rookidee
        corvisquire corviknight blipbug dottler orbeetle nickit thievul gossifleur eldegoss wooloo dubwool chewtle
        drednaw yamper boltund rolycoly carkol coalossal applin flapple appletun silicobra sandaconda cramorant
        arrokuda barraskewda toxel toxtricity sizzlipede centiskorch clobbopus grapploct sinistea polteageist hatenna
        hattrem hatterene impidimp morgrem grimmsnarl obstagoon perrserker cursola sirfetchd mr-rime runerigus milcery
        alcremie falinks pincurchin snom frosmoth stonjourner eiscue indeedee morpeko cufant copperajah dracozolt
        arctozolt dracovish arctovish duraludon dreepy drakloak dragapult zacian zamazenta eternatus kubfu urshifu
        zarude regieleki regidrago glastrier spectrier calyrex
    """.trim().split(Regex("\\s+"))

    /** Slugs that have a separate female picture in pokesprite's gen 8 set. */
    val SWSH_FEMALE: Set<String> = """
        basculegion frillish hippopotas hippowdon indeedee jellicent meowstic pikachu pikachu-alola-cap
        pikachu-hoenn-cap pikachu-kalos-cap pikachu-original-cap pikachu-partner-cap pikachu-sinnoh-cap
        pikachu-starter pikachu-unova-cap pikachu-world-cap pyroar unfezant wobbuffet
    """.trim().split(Regex("\\s+")).toSet()
}
