# Notas de fusión 1.4.0

## Bases
- Base de comportamiento: fuente 1.3.0 (`v1.30.0`).
- Funciones integradas: proyecto TheObsessedKnocker-Forge-1.20.1 (sistemas de romance, ánimo, regalos y localización).

## Conservado de 1.3.0
- `KnockerModel`, `Reactions` y sincronización de animaciones.
- Animaciones de abrazo, saludo, timidez, mano, regalo y cabeza ladeada.
- Página TALK5 con ocho preguntas.
- Filtro de objetivos hostiles y salvaguarda de ataques a mobs pasivos/neutrales.
- Grupo de diálogos ambientales `E`.

## Integrado
- Configuración `language = "es" | "en"`.
- Romance con estados de ánimo, tres tonos, regalos valorados, recuerdos, decaimiento gradual y eventos nocturnos.
- Reacciones por matar animales pasivos y avisos/acciones de pareja.
- Traducciones de interfaz y grupos `R`, `T` y `L`.

## Pendiente de validar
- Compilación completa con Forge 1.20.1. El entorno de trabajo no tiene Gradle instalado; el workflow `.github/workflows/build.yml` está incluido para compilar en GitHub Actions.
- Traducción al español del grupo ambiental `E`; sus frases se conservan sin modificaciones en inglés para no perder contenido.
- Prueba dentro del juego de los eventos de romance y las animaciones combinadas.


## 1.5.0 behavior changes
The companion AI was adjusted in `KnockerEntity.java`: no autonomous nearest-hostile target goal is registered; follow behavior now activates for the nearest non-spectator player and aims to maintain roughly 2.8 blocks; a hostile target is assigned only when the nearby player has a new `getLastHurtByMob()` attacker. The defensive target is cleared after 80 ticks or when it is invalid / too far from the player. Player-caused damage no longer triggers the old rush retaliation.

Local compilation was not available in this environment. GitHub Actions must confirm compilation, and in-game testing is still required.


## 1.8.0 — diálogos en pantalla, reacciones al mundo y charla con contexto

**Subtítulos en pantalla (no en el chat)**
- Todo lo que dice el Knocker sale como subtítulo gris, semitransparente y en cursiva, sobre la barra de objetos (`client/KnockerSubtitles.java`, paquete `SubtitlePacket`).
- Mientras habla aparecen dos barras negras finas arriba y abajo (6 % de alto). Se dibujan *debajo* del HUD: no tapan hotbar, vida ni hambre.
- Config (`obsessedknocker-common.toml`): `subtitles`, `subtitlesAlsoInChat`, `cinematicBars`, `speechSounds`, `environmentReactions`, `chattiness`.

**Reacciones al mundo** (`logic/Reactions.java`, `logic/EnvironmentReactions.java`, `logic/ItemReactions.java`)
- Muerte: reacciona en el momento (`evDeathNow`) y al volver según la causa (caída, fuego, lava, mob, creeper, ahogo, vacío, hambre, otra) o si mueres varias veces seguidas (`evDeathAgain`).
- Regreso tras desconectarte (20 min / 6 h): `evReturn`, `evReturnLong`.
- Clima/hora: lluvia y atardecer (mira alrededor), trueno (se cubre), rayo cercano (se sobresalta y lo mira), cueva oscura.
- Peligro: caída desde lo alto, ahogo, lava, explosión, y mobs hostiles cercanos con reacción distinta (creeper, zombi, esqueleto, araña, enderman, bruja, fantasma, warden).
- Objetos en la mano: comida con hambre, espada/arco/escudo, tótem, TNT, fuego, flor, tesoro, mapa.
- Regalos por objeto (Shift + clic derecho): manzana, carne, dulce, pan, tesoro, luz, libro, "ojo", basura; rechaza armas y tótems (no los consume).

**Charla por chat** (`logic/ChatTalk.java`, `logic/ContextTalk.java`)
- ~35 intenciones nuevas (¿dónde estamos?, ¿qué hacemos?, ayuda, gracias, estoy triste, buenas noches, etc.).
- Variantes por situación (`hello_night`, `hello_rain`, `hello_cave`, `hello_died`...) y muletillas cortas al final (`tag_*`).

**Vida visual y sonora**
- 5 poses nuevas en `KnockerModel`: cubrirse, mirar alrededor, sobresalto, tristeza, alerta. El abrazo no se tocó.
- Mira al jugador con más frecuencia y gira la cabeza hacia lo que pasa (`glanceAt`).
- Sonido corto al hablar (tono según vínculo y forma de la frase) y sonidos de apertura por tipo de evento (`logic/KnockerSounds.java`).

**Diálogos**: `dialogue_extra_es.json` (137 grupos, ~2200 entradas). Incluye la traducción al español del grupo `E` que estaba pendiente.

**Pendiente / sin validar**
- No se pudo compilar con Forge en este entorno (sin acceso a los repositorios de Maven); solo se verificó sintaxis y JSON. Compilar con el workflow de GitHub Actions.
- Los diálogos nuevos están solo en español; con `language = "en"` los grupos nuevos simplemente no se disparan.


## 1.8.0 (parte 2) — habla más natural, subtítulos y mecánicas nuevas

**Habla y pantalla**
- Quitadas las barras negras al hablar (`cinematicBars` ya no existe; `SubtitlePacket` ya no lleva ese booleano). Las barras del abrazo (`ScreenTint`) no se tocaron.
- Subtítulos más pequeños y más abajo: `subtitleScale` (0.8) y `subtitleLift` (62 px) en el .toml; máximo 2 frases apiladas.
- Menos frecuencia (`Reactions.fire`): hueco largo y aleatorio entre comentarios normales (`minGapSeconds` = 45, ×1.6 Stranger … ×0.85 Obsessed) y cada comentario tiene probabilidad de decirse (45–85 % según vínculo). Peligro, muerte y momentos personales (sueño, celos, recuerdos…) siempre se dicen, con hueco corto. Objeto en mano y mobs: una sola oportunidad por cambio / por mob. Pausa entre frases de una misma entrada según su largo. Muletillas del chat 35 % → 20 %.

**Mecánicas (cada una con interruptor en el .toml)**
- `Emotions` (nuevo): intensidad 0-100 por jugador (baja 1 punto/3 s). La emoción (tensión, molestia, tristeza, celos, posesividad) sale de intensidad + vínculo y se refleja en el ánimo viejo (ANGRY/SAD), así el abrazo/menú se enteran. Regalos la calman.
- `SleepLife` (`sleepMechanics`): cama libre cerca (radio 5) → se acuesta; si no, vigila de pie; cama de aldeano (reclamada) o a +48 bloques de tu base (3 noches seguidas = nueva base) → reacciona. Al despertar: pool por escenario o por emoción; con vínculo ≥ 2 puede dejar regalo junto a la cama (a veces un recuerdo).
- `Jealousy` (`jealousy`): tradear, dormir en cama de aldeano, mascotas/animales/domar. Línea + postura (mirar fijo → quedarse pegado / apartarse) + línea de seguimiento 11 s después.
- `ShadowGuard` (`shadowGuardian`, `shadowCooldownSeconds`): mob hostil que te persigue por la espalda o con poca luz y aún no peleas → sale de las sombras, empuja/golpea y se repliega. No actúa si peleas o te acaban de herir.
- `Memories` (`memories`): recoge 1 unidad de lo que tiras (flores, comida, discos, libros, luces, tesoros) o deja tirado con inventario lleno; lo menciona, a veces lo devuelve o se lo queda. Se guarda en los datos del jugador.
- `Ambience` + `KnockerEntity` (`nightWatch`): mirar por ventanas de noche (si lo miras se cubre la cara), refugiarse de la lluvia, acercarse si estás AFK, copiar tu sneak, sonidos suaves tras paredes, partículas según ánimo, reacción a Nether / cuevas muy hondas y a Name Tag (en mano y al nombrarlo).
- `KnockerModel`: 2 líneas (agacharse y estar acostado). Diálogos nuevos: `dialogue_mech_es.json` (grupo "M", 64 pools) cargado desde `Dialogue`.

**No incluido:** reaccionar a "la misma pieza de armadura que él" — el Knocker no dibuja armadura, no hay nada que comparar.
**Sin validar en juego:** tumbarse en la cama (`startSleeping`), ventanas, sneak. Compilar con GitHub Actions; solo se comprobó sintaxis y JSON.
