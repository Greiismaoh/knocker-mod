# The Obsessed Knocker — Forge 1.20.1 (fusion 1.5.0)

Proyecto fusionado a partir de la fuente 1.3.0 y el proyecto de romance/localización. La base conserva las animaciones, el sistema de reacciones al mundo, la página 5 de preguntas y la selección segura de objetivos hostiles de la 1.3.0. Se incorporan los sistemas de ánimo, tonos, regalos, recuerdos, pérdida gradual de afecto y eventos románticos nocturnos.

## Funciones conservadas de 1.3.0
- Animaciones sincronizadas: abrazo, saludo, timidez, mano extendida, regalo y curiosidad.
- Reacciones ambientales con cooldown: amanecer/atardecer, clima, hambre, salud, caídas, fuego, minería, crafteo, muerte y chat.
- Ocho preguntas adicionales en la quinta página de charla.
- Solo persigue mobs hostiles; no ataca animales pasivos, aldeanos ni mascotas domesticadas.

## Funciones añadidas
- Idioma seleccionable en `config/obsessedknocker-common.toml`: `language = "es"` o `"en"`.
- Romance opcional desbloqueado con vínculo 400+, afecto 0–100 y etapas Crush/Dating/Devoted.
- Tonos dulce, bromista y frío; estados de ánimo calmado, feliz, enojado y triste.
- Regalos con valores diferentes, incluyendo objetos que ofenden.
- Recuerdos de la primera mano, abrazo, cita, regalo y noche de estrellas.
- El afecto baja lentamente tras tres días sin contacto, pero no rompe la relación por sí solo.
- Eventos nocturnos, avisos de creepers, preocupación por heridas y reacción a matar animales.

## Idiomas y validación
La interfaz, las preguntas de la página 5 y los grupos de diálogo `R`, `T` y `L` cuentan con traducción al español. Las reacciones ambientales heredadas del grupo `E` de la 1.3.0 se conservan completas, pero por ahora aparecen en inglés cuando el idioma está configurado en español.

## Compilar
Requiere JDK 17 y Gradle 8.x. El flujo de GitHub Actions incluido instala Gradle 8.1.1 y ejecuta `gradle build`; localmente puedes ejecutar `gradle build`. El `.jar` se genera en `build/libs/`.

**Estado de validación:** se revisaron la estructura de la fusión, las referencias cruzadas y la validez de los archivos JSON. No se pudo ejecutar la compilación Forge en este entorno porque no tiene Gradle instalado; por eso el ZIP contiene el código fuente, no un `.jar` compilado.


## 1.5.0 companion behavior update (in progress)

- Removes autonomous nearby-mob target selection.
- The Knocker follows the nearest non-spectator player at a companion distance (about 2.8 blocks), rather than waiting for a high bond tier.
- It may defend its nearby player only after that player has actually been hurt by a hostile mob.
- Defensive targets are restricted to hostile mobs and are cleared after a short window or when they leave the leash around the player.
- Being hit by the player no longer starts a retaliatory rush.

This source package is a test build candidate. Compile with the included GitHub Actions workflow and test in a disposable world before replacing any installed version.


## 1.5.0 companion test additions
- The Knocker assists the exact hostile mob the player hits, if it is nearby.
- The Knocker can defend the player while a hand-holding/date interaction is active.
- Idle breathing, small weight shifts and a more expressive walking arm swing.
- Passive and neutral creatures remain excluded from companion combat.

This is a source candidate. Build with the included GitHub Actions workflow and test in Forge 1.20.1 before using it in a main world.
