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


## 1.5.0 follow-up additions
- Player attack assist: Forge `LivingHurtEvent` forwards the exact hostile mob hit by a nearby player to the nearby Knocker. The target is still filtered by `isHostileMob`, so passive/neutral mobs are not selected.
- Defense while hand-holding/date: actual hostile damage to the player can interrupt the companion animation and start defense; it no longer skips defense just because `companionTicks` is active.
- Animation polish: added subtle idle breathing/weight shifts and a slightly fuller arm gait layered over the vanilla walk cycle. This is a first pass, not a full Action & Stuff-quality animation overhaul.
- Still requires GitHub Actions compilation and in-game multiplayer/singleplayer testing.

## Animation pass 2 (procedural full-body layer)
- Expanded `KnockerModel.setupAnim` with layered idle breathing, subtle head/shoulder follow-through, slow posture shifts, torso counter-rotation and a fuller arm gait blended over the vanilla walk cycle.
- Hat, jacket and sleeve overlay parts are now synchronized even when no one-shot gesture is playing, so the overlays follow the procedural base motion.
- Existing authored gestures (hug, wave, shy, hand reach, gift offer, head tilt) remain available.
- This is a procedural Java-model pass, not a new skeletal rig or imported Action & Stuff animation set. Visual quality and compatibility still need in-game review.
