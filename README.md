# The Obsessed Knocker — Forge 1.20.1

Port a **Forge 1.20.1 (Java)** del addon de Bedrock *The Obsessed Knocker* (por Poosh; concepto original de m_productions15).


## Compilar sin instalar nada (GitHub Actions)

1. Crea una cuenta gratis en github.com y un repositorio nuevo (puede ser privado).
2. Sube **el contenido** de esta carpeta (que `build.gradle` quede en la raíz del repositorio, incluida la carpeta `.github`).
3. Entra a la pestaña **Actions**, abre el flujo "Build mod" y espera unos minutos hasta que salga la palomita verde.
4. Abre esa ejecución, baja a **Artifacts** y descarga `obsessedknocker-jar`. Dentro está el `.jar`.

## Compilar en tu PC

Requisitos: **JDK 17**.

1. Descarga el **MDK de Forge 1.20.1** (47.x) desde https://files.minecraftforge.net/ y copia de él la carpeta `gradle/` y los archivos `gradlew` / `gradlew.bat` dentro de esta carpeta (este proyecto no incluye el wrapper de Gradle).
   - Alternativa: tener instalado Gradle 8.x y usar `gradle` en lugar de `./gradlew`.
2. Ejecuta:
   ```
   ./gradlew build
   ```
3. El mod queda en `build/libs/obsessedknocker-1.3.0.jar`. Cópialo a la carpeta `mods` de tu Forge 1.20.1.

Para probarlo desde el IDE: `./gradlew runClient`.

Si cambias la versión de Forge, edita `forge_version` en `gradle.properties` (por defecto `47.3.0`; cualquier 47.x sirve).

## Cómo se juega

- **The Whisper** (item): te lo dan al entrar al mundo. Clic derecho para hablar con el Knocker desde cualquier lugar. También puedes hacer clic derecho sobre el Knocker.
- **Aparece sola** a partir del día 2 (48000 ticks) por la noche en el Overworld. Solo existe una a la vez.
- **Huevo de aparición** y pestaña de creativo "The Obsessed Knocker".
- **Vínculo (bond) 0–500** con 4 niveles: Stranger, Watched, Familiar, Obsessed. Subes hablando con ella, y bajas golpeándola.
- **Si la miras, se congela.** Si no la miras, se te acerca por la espalda; a partir de Familiar puede darte un susto.
- De día es invisible e inofensiva. De noche toca puertas cerca de ti.
- **Help** en el menú: la trae a tu lado y la pone en modo berserker 20 s.
- **Combat ON/OFF** (menú → Check bond): si lo apagas, solo te amenaza.
- Comandos: `/bond`, `/bond 300`, `/bond +50`, `/bond -50` (también en el chat como `.bond ...`) y `/knockerromance reset` (solo operadores).

Config: `config/obsessedknocker-common.toml` (`firstAppearanceTicks`, `giveWhisper`).


## Novedades de la 1.3.0

- **Solo ataca mobs hostiles.** En modo berserker (Help), de guardián (Obsessed) o protegiendo a su pareja ya no toca vacas, ovejas, aldeanos, mascotas, golems ni ningún animal pasivo. Los neutrales (endermans, piglins zombificados...) solo cuentan si ya están enojados.
- **Animaciones nuevas** (modelo propio, se sincronizan con el servidor):
  - **Abrazo**: abre los brazos, los cierra alrededor de ti, se queda abrazándote con la cabeza ladeada y te suelta. Con sonidos (campanita, ropa, latido) y corazones.
  - **Saludo** con la mano (*Hello* / *Goodbye* y al amanecer/atardecer), **timidez** (manos atrás, mirada baja), **mano extendida** al caminar contigo o en una cita, **ofrecer regalo** con las dos manos y **cabeza ladeada** cuando algo le da curiosidad.
- **Reacciona al mundo** (frases con cooldown y por nivel de vínculo, solo si está cerca de ti): atardecer y amanecer, lluvia y tormenta, vida baja, hambre, caída fuerte, fuego, daño de mobs, matar monstruos, minar diamante/esmeralda/escombros antiguos, craftear una cama o una puerta, despertar, estar muy profundo, quedarte quieto un buen rato, volver tras morir y cuando dices *knocker* (o *creepy*, *stalker*, *weirdo*) en el chat.
- **Nuevas interacciones al hacer clic derecho** (agachado): con una flor/dulce o cualquier comida en la mano **se la das** (sube el vínculo; si es tu pareja, el afecto); con la mano vacía **la tocas**. El clic derecho normal sigue abriendo el menú.
- **8 preguntas nuevas** en el menú (página 5 de charla): ¿Estás sola?, ¿Te gusta la noche?, ¿A qué le tienes miedo?, Cuéntame un secreto, ¿Puedo confiar en ti?, ¿Qué piensas de mí?, Cántame algo, Cuéntame un chiste.
- **Muchos más diálogos**: variantes nuevas en los saludos, despedidas, respuestas del menú y en las frases de romance (abrazo, cita, notas, celos, regalos...).
- Todo el texto vive en `src/main/resources/data/obsessedknocker/dialogue.json`: grupo `R` (menú), `T` (amenazas), `L` (romance) y `E` (reacciones y regalos). Agregar frases ahí no requiere tocar Java.

## Romance (opcional, apto para todo público)

Se desbloquea cuando el vínculo llega a **400+ (Obsessed)** y solo si tú lo eliges: en el menú de The Whisper abre **♥ Romance** → *Start the romance*. Se puede apagar cuando quieras (*Turn romance OFF*) o terminar para siempre (*End it for good*, reinicia el afecto).

- **Afecto 0–100** (aparte del vínculo), con 3 etapas: **Crush** (0–39), **Dating** (40–79) y **Devoted** (80–100).
- **Solo un jugador por mundo** puede ser su pareja. Si el slot queda atascado, un operador puede usar `/knockerromance reset`.
- **Cómo sube el afecto:** estar cerca de noche, coquetear, regalar flores o dulces, tomarse de la mano, abrazos, citas nocturnas y decir cosas cariñosas en el menú de charla. **Baja** si lo golpeas (−15) o le dices que se vaya.
- **Interacciones** (menú Romance): *Flirt*, *Give a flower or sweet*, *Hold hands* (te acompaña 1 minuto), *Hug* (Dating+, te da regeneración), *Go on a night date* (Dating+, 30 s a tu lado de noche).
- **Cambios de comportamiento:** en Crush es tímido y se congela si lo miras; desde Dating tu mirada ya no lo congela y no te asusta; en Devoted protege a su pareja de monstruos hasta 24 bloques y suelta frases de celos inofensivas.
- Desde Dating deja **notas y flores** en tu puerta cuando va a golpear.
- Se puede desactivar entero con `enableRomance = false` en la config.

## Qué se portó y qué no

Portado: entidad y modelo (es un modelo de jugador), texturas, sonidos, The Whisper, menú completo de 4 páginas + "The Event" + "Check bond" con todos los diálogos, sistema de vínculo y niveles, congelación al mirarla, acecho/reposicionamiento por nivel, jumpscare con temblor de cámara, ataques de rush, guardián (Obsessed) y berserker (Help), modo pacifista con amenazas, golpes en puertas, regalos, frases al dormir, sonidos/mensajes ambientales, spawn nocturno, invisibilidad de día, singleton, comando `.bond`.

**No portado** (dependía de comandos/componentes exclusivos de Bedrock moderno): robo de objetos de cofres (modo ladrón), modo pirómano (quema madera y cofres), modo "psy", romper cristales/ventanas, jugar con bloques (fogatas, camas, caldero, etc.), uso de arcos/tridentes/hacha, antorcha de luz, y las poses de animación especiales (arrastrarse, agacharse).

## Aviso

Este código se escribió sin poder compilarlo contra Forge en el entorno donde se generó, así que puede haber errores de compilación menores. Si `./gradlew build` falla, pega el error y se corrige.
