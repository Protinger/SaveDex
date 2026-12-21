package com.savedex.app.sprites

/*
 * Ids in the public PokeAPI sprites collection (HOME set) for PKHeX (species, form index) pairs,
 * following FormConverter of PKHeX.Core 26.8.26 (modern games). Ids only, no images.
 */

// species:fileForForm0,fileForForm1,... An empty slot means the species' default file;
// "-x" means "<species>-x", anything else is a PokeAPI id.
private val FORM_TABLE = """
3:,10033
6:,10034,10035
9:,10036
15:,10090
18:,10073
19:,10091
20:,10092,10093
25:,10094,10095,10096,10097,10098,10099,10148,,10160
26:,10100,10304,10305
27:,10101
28:,10102
36:,10278
37:,10103
38:,10104
50:,10105
51:,10106
52:,10107,10161
53:,10108
58:,10229
59:,10230
65:,10037
71:,10279
74:,10109
75:,10110
76:,10111
77:,10162
78:,10163
79:,10164
80:,10071,10165
83:,10166
88:,10112
89:,10113
94:,10038
100:,10231
101:,10232
103:,10114
105:,10115,10149
110:,10167
115:,10039
121:,10280
122:,10168
127:,10040
128:,10250,10251,10252
130:,10041
142:,10042
144:,10169
145:,10170
146:,10171
149:,10281
150:,10043,10044
154:,10282
157:,10233
160:,10283
181:,10045
194:,10253
199:,10172
201:-a,-b,-c,-d,-e,-f,-g,-h,-i,-j,-k,-l,-m,-n,-o,-p,-q,-r,-s,-t,-u,-v,-w,-x,-y,-z,-exclamation,-question
208:,10072
211:,10234
212:,10046
214:,10047
215:,10235
222:,10173
227:,10284
229:,10048
248:,10049
254:,10065
257:,10050
260:,10064
263:,10174
264:,10175
282:,10051
302:,10066
303:,10052
306:,10053
308:,10054
310:,10055
319:,10070
323:,10087
334:,10067
351:,10013,10014,10015
354:,10056
358:,10306
359:,10057,10307
362:,10074
373:,10089
376:,10076
380:,10062
381:,10063
382:,10077
383:,10078
384:,10079
386:,10001,10002,10003
398:,10308
412:-plant,-sandy,-trash
413:,10004,10005
421:-overcast,-sunshine
422:-west,-east
423:-west,-east
428:,10088
445:,10058,10309
448:,10059,10310
460:,10060
475:,10068
478:,10285
479:,10008,10009,10010,10011,10012
483:,10245
484:,10246
485:,10311
487:,10007
491:,10312
492:,10006
493:,-fighting,-flying,-poison,-ground,-rock,-bug,-ghost,-steel,-fire,-water,-grass,-electric,-psychic,-ice,-dragon,-dark,-fairy
500:,10286
503:,10236
530:,10287
531:,10069
545:,10288
549:,10237
550:,10016,10247
554:,10176
555:,10017,10177,10178
560:,10289
562:,10179
570:,10238
571:,10239
585:-spring,-summer,-autumn,-winter
586:-spring,-summer,-autumn,-winter
604:,10290
609:,10291
618:,10180
623:,10313
628:,10240
641:,10019
642:,10020
645:,10021
646:,10023,10022
647:,10024
648:,10018
649:,-douse,-shock,-burn,-chill
652:,10292
655:,10293
658:,10116,10117,10294
666:-icy-snow,-polar,-tundra,-continental,-garden,-elegant,666,-modern,-marine,-archipelago,-high-plains,-sandstorm,-river,-monsoon,-savanna,-sun,-ocean,-jungle,-fancy,-poke-ball
668:,10295
669:-red,-yellow,-orange,-blue,-white
670:-red,-yellow,-orange,-blue,-white,10061,10296
671:-red,-yellow,-orange,-blue,-white
676:-natural,-heart,-star,-diamond,-debutante,-matron,-dandy,-la-reine,-kabuki,-pharaoh
678:,10025,10314,10326
681:,10026
687:,10297
689:,10298
691:,10299
701:,10300
705:,10241
706:,10242
710:,10027,10028,10029
711:,10030,10031,10032
713:,10243
716:,-active
718:,10181,10118,10119,10120,10301
719:,10075
720:,10086
724:,10244
735:,10121
738:,10122
740:,10315
741:,10123,10124,10125
743:,10150
744:,10151
745:,10126,10152
746:,10127
752:,10153
754:,10128
758:,10129
768:,10316
773:,-fighting,-flying,-poison,-ground,-rock,-bug,-ghost,-steel,-fire,-water,-grass,-electric,-psychic,-ice,-dragon,-dark,-fairy
774:,10130,10131,10132,10133,10134,10135,10136,10137,10138,10139,10140,10141,10142
777:,10154
778:,10143,10144,10145
780:,10302
784:,10146
800:,10155,10156,10157
801:,10147,10317,10318
807:,10319
845:,10182,10183
849:,10184
869:-vanilla-cream-strawberry-sweet,-ruby-cream-strawberry-sweet,-matcha-cream-strawberry-sweet,-mint-cream-strawberry-sweet,-lemon-cream-strawberry-sweet,-salted-cream-strawberry-sweet,-ruby-swirl-strawberry-sweet,-caramel-swirl-strawberry-sweet,-rainbow-swirl-strawberry-sweet
870:,10303
875:,10185
876:,10186
877:,10187
888:,10188
889:,10189
890:,10190
892:,10191
893:,10192
898:,10193,10194
901:,10272
902:,10248
905:,10249
916:,10254
925:10257,925
931:,10260,10261,10262
952:,10320
964:,10256
970:,10321
978:,10258,10259,10322,10323,10324
982:,10255
998:,10325
999:,10263
1017:,10273,10274,10275,1017,10273,10274,10275
1024:,10276,10277
"""

// Files with a separate female rendering.
private val FEMALE_IDS = """
3 12 19 20 25 26 41 42 44 45 64 65 84 85 97 111 112 118 119 123 129 130 133 154 165 166 178 185
186 190 194 195 198 202 203 207 208 212 214 215 217 221 224 229 232 255 256 257 267 269 272 274
275 307 308 315 316 317 322 323 332 350 369 396 397 398 399 400 401 402 403 404 405 407 415 417
418 419 424 443 444 445 449 450 453 454 456 457 459 460 461 464 465 473 521 592 593 668 678 876
902 916 10235
"""

internal object SpriteForms {
    const val SPECIES_COUNT = 1025

    private val forms: Map<Int, List<String>> = FORM_TABLE.trim().lines().associate { line ->
        val (species, files) = line.split(':', limit = 2)
        species.toInt() to files.split(',')
    }

    private val femaleIds: Set<String> = FEMALE_IDS.trim().split(Regex("\\s+")).toSet()

    /** True when the HOME set has a separate female picture for this file id (a superset of older games). */
    fun hasFemaleFile(file: String): Boolean = file in femaleIds

    /** File id of a form that has its own image, or null. */
    fun formFile(species: Int, form: Int): String? {
        val entry = forms[species]?.getOrNull(form)?.takeIf { it.isNotEmpty() } ?: return null
        return if (entry.startsWith('-')) "$species$entry" else entry
    }

    /** Paths to try in order: exact, without the female variant, then the base form. */
    fun candidates(key: SpriteKey): List<String> {
        if (key.species !in 1..SPECIES_COUNT) return emptyList()
        val shiny = if (key.shiny) "shiny/" else ""
        val base = key.species.toString()
        return listOfNotNull(formFile(key.species, key.form), base)
            .distinct()
            .flatMap { file ->
                listOfNotNull(
                    "${shiny}female/$file.png".takeIf { key.female && file in femaleIds },
                    "$shiny$file.png",
                )
            }
            .distinct()
    }

    /** What "download everything" fetches: every species' default image and every mapped form. */
    fun downloadPaths(): List<String> {
        val defaults = (1..SPECIES_COUNT).map { "$it.png" }
        val mapped = forms.flatMap { (species, files) ->
            files.indices.mapNotNull { formFile(species, it) }.map { "$it.png" }
        }
        return (defaults + mapped).distinct()
    }
}
