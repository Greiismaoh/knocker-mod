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
