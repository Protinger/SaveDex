package com.savedex.app.tutorial

import com.savedex.core.domain.msg
import com.savedex.core.domain.tr

/** Something the user did that a tutorial step may be waiting for. */
enum class TutorialEvent {
    GAME_OPENED, MOVED, CREATOR_OPENED, CREATED, DEPOSITED, BANK_OPENED, WITHDRAWN, TRANSFERRED,
    SLOTS_OPENED, PLAY_OPENED, POKEDEX_OPENED,
}

/** Controls a step can point at with a glowing ring. */
enum class TutorialTarget { Card, Badges, Play, Create, Bank, Tabs, Pokedex }

/** What a step says on a device without physical buttons. [body] is null when the usual one already works. */
class Touch(val action: String, val body: String? = null)

/**
 * The guided tour, in order. A step with [waitsFor] advances by itself when that happens; the others wait for
 * "Siguiente". [action] is the short order next to the controls and [body] the explanation.
 */
enum class TutorialStep(
    private val titleText: String,
    private val bodyText: String,
    private val actionText: String,
    val waitsFor: TutorialEvent? = null,
    val target: TutorialTarget? = null,
    private val touch: Touch? = null,
) {
    LIBRARY(
        msg("Tu biblioteca"),
        msg("Cada tarjeta es un juego: dónde guardaste, tu personaje, tus medallas y tu equipo. Estas dos son de ejemplo, " +
            "así que toca lo que quieras."),
        msg("Muévete entre las dos tarjetas."),
        touch = Touch(msg("Echa un vistazo y toca Siguiente.")),
    ),
    BADGES(
        msg("Medallas"),
        msg("La ficha con el número abre todas las medallas del juego. Las que te faltan salen en silueta."),
        msg("Pulsa Select o toca la ficha de medallas."),
        target = TutorialTarget.Badges,
        touch = Touch(msg("Toca la ficha de medallas.")),
    ),
    OPEN_GAME(
        msg("Entra en una partida"),
        msg("Dentro verás las cajas, el equipo y las copias guardadas de ese juego."),
        msg("Elige Platino y pulsa A, o tócalo."),
        waitsFor = TutorialEvent.GAME_OPENED,
        target = TutorialTarget.Card,
        touch = Touch(msg("Toca la tarjeta de Platino.")),
    ),
    MOVE(
        msg("Mueve un Pokémon"),
        msg("X coge al Pokémon y X otra vez lo suelta; si hay otro, se cambian el sitio. L y R pasan de caja. " +
            "Con el dedo, mantén pulsado y arrastra."),
        msg("Coge un Pokémon con X y suéltalo en otro hueco."),
        waitsFor = TutorialEvent.MOVED,
        touch = Touch(
            msg("Mantén pulsado un Pokémon y arrástralo a otro hueco."),
            msg("Mantén pulsado y arrastra; si en el hueco hay otro, se cambian el sitio. Con las flechas, o deslizando el dedo, pasas de caja."),
        ),
    ),
    OPEN_CREATOR(
        msg("Crea un Pokémon"),
        msg("Puedes fabricar uno desde cero: especie, nivel, movimientos, naturaleza… SaveDex te dice si es legal."),
        msg("Toca el botón +, o ponte en un hueco vacío, pulsa Y y elige «Crear Pokémon aquí»."),
        waitsFor = TutorialEvent.CREATOR_OPENED,
        target = TutorialTarget.Create,
        touch = Touch(msg("Toca el botón +, o toca dos veces un hueco vacío y elige «Crear Pokémon aquí».")),
    ),
    CREATE(
        msg("Dale forma"),
        msg("Empieza por la especie. «Legalizar» ajusta lo que no podría existir en el juego. Al guardar aparece en la caja."),
        msg("Elige una especie, pulsa Legalizar (X) y después Guardar (Y)."),
        waitsFor = TutorialEvent.CREATED,
        touch = Touch(msg("Elige una especie, toca Legalizar y después Guardar.")),
    ),
    DEPOSIT(
        msg("Mándalo al banco"),
        msg("El banco es de SaveDex, no de un juego: guarda Pokémon de todas tus partidas en un mismo sitio."),
        msg("Pulsa A sobre un Pokémon y elige «Enviar al banco»."),
        waitsFor = TutorialEvent.DEPOSITED,
        touch = Touch(msg("Toca dos veces un Pokémon y elige «Enviar al banco».")),
    ),
    OPEN_BANK(
        msg("Abre el banco"),
        msg("Con B vuelves atrás en cualquier pantalla."),
        msg("Vuelve a la biblioteca con B y entra en Banco."),
        waitsFor = TutorialEvent.BANK_OPENED,
        target = TutorialTarget.Bank,
        touch = Touch(
            msg("Vuelve a la biblioteca y entra en Banco."),
            msg("Con la flecha de arriba a la izquierda vuelves atrás en cualquier pantalla."),
        ),
    ),
    WITHDRAW(
        msg("Del banco a otra partida"),
        msg("Lo que está en el banco puede ir a cualquier juego que lo admita. SaveDex lo adapta al formato de cada uno."),
        msg("Pulsa A sobre el Pokémon, «Enviar a una partida» y elige HeartGold."),
        waitsFor = TutorialEvent.WITHDRAWN,
        touch = Touch(msg("Toca dos veces el Pokémon, «Enviar a una partida» y elige HeartGold.")),
    ),
    TRANSFER(
        msg("De partida a partida"),
        msg("También puedes saltarte el banco. «Copiar a otra partida» hace lo mismo, pero dejando el original en su sitio."),
        msg("Vuelve con B, entra en un juego y, con A sobre un Pokémon, elige «Transferir a otra partida»."),
        waitsFor = TutorialEvent.TRANSFERRED,
        touch = Touch(
            msg("Vuelve atrás, entra en un juego, toca dos veces un Pokémon y elige «Transferir a otra partida»."),
        ),
    ),
    SLOTS(
        msg("Varias partidas de un juego"),
        msg("Un mismo juego puede tener varias partidas: la principal, un reto, la de otra persona… El emulador usa la activa."),
        msg("Dentro de un juego, abre la pestaña Partidas."),
        waitsFor = TutorialEvent.SLOTS_OPENED,
        target = TutorialTarget.Tabs,
    ),
    BACKUPS(
        msg("Copias de seguridad"),
        msg("Antes de cada cambio SaveDex guarda una copia, y también lo hace solo cada cierto tiempo. En «Historial» puedes " +
            "volver a cualquiera de ellas."),
        msg("Mira el historial si quieres y sigue."),
    ),
    PLAY(
        msg("A jugar"),
        msg("Desde aquí se abre el emulador directamente en tu partida."),
        msg("Pulsa X en la biblioteca, o toca el botón de jugar."),
        waitsFor = TutorialEvent.PLAY_OPENED,
        target = TutorialTarget.Play,
        touch = Touch(msg("En la biblioteca, toca el botón de jugar.")),
    ),
    WHO_PLAYS(
        msg("¿Quién juega?"),
        msg("Elige un perfil y SaveDex prepara esa partida antes de abrir el juego. «Nueva partida» empieza de cero sin perder " +
            "ninguna de las que tienes."),
        msg("Ahora es solo una demostración: no se abre nada."),
    ),
    POKEDEX(
        msg("Tu Pokédex"),
        msg("Junta lo que has visto y capturado en todas tus partidas, o te enseña la de un juego concreto."),
        msg("Vuelve a la biblioteca y entra en Pokédex."),
        waitsFor = TutorialEvent.POKEDEX_OPENED,
        target = TutorialTarget.Pokedex,
    ),
    GOODBYE(
        msg("Ahora, las tuyas"),
        msg("Eso es todo. Al seguir se borran las partidas de ejemplo y te enseño a añadir las de tus emuladores."),
        msg("Pulsa Siguiente para terminar con el ejemplo."),
    ),
    ADD_OWN(
        msg("Añade tus partidas"),
        msg("Da permiso para leer los archivos (o elige solo una carpeta), marca las partidas que encuentre y pulsa Añadir. " +
            "Tiene que haber al menos un guardado hecho dentro del juego. Para crear o editar Pokémon en ellas, activa el " +
            "Modo avanzado en Ajustes."),
        msg("Da permiso, marca tus partidas y pulsa Añadir."),
    ),
    ;

    val title: String get() = tr(titleText)

    fun body(gamepad: Boolean): String = tr(touch?.body?.takeIf { !gamepad } ?: bodyText)

    fun action(gamepad: Boolean): String = tr(touch?.action?.takeIf { !gamepad } ?: actionText)


    val next: TutorialStep? get() = entries.getOrNull(ordinal + 1)

    /** The step after this one once [event] happened, or this same step when it was not waiting for it. */
    fun after(event: TutorialEvent): TutorialStep = if (waitsFor == event) next ?: this else this
}

/** Non-null in the state while the tour runs. */
data class TutorialUiState(val step: TutorialStep = TutorialStep.LIBRARY) {
    /** From the last step on, the user is already working with their own library. */
    val usesExamples: Boolean get() = step != TutorialStep.ADD_OWN
}
